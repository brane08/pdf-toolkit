package com.github.brane08.pdf.core;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNull;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.PDDocumentNameDestinationDictionary;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDDestinationOrAction;
import org.apache.pdfbox.pdmodel.common.PDNameTreeNode;
import org.apache.pdfbox.pdmodel.interactive.action.PDAction;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionFactory;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rearranges a document's pages in place, so bookmarks, links, form fields and named
 * destinations that point at kept pages stay valid. References to dropped pages are pruned
 * (otherwise the writer would still serialize those pages as orphan objects).
 */
final class PageReorder {

    private PageReorder() {}

    /** Makes the document's pages {@code order} (0-based, duplicates allowed). */
    static void apply(PDDocument doc, List<Integer> order) throws IOException {
        NamedDestinations.resolvePageNumbers(doc);
        reorder(doc, order);
    }

    /** As {@link #apply}, for a document that has no destinations giving pages by number. */
    static void reorder(PDDocument doc, List<Integer> order) throws IOException {
        PDPageTree tree = doc.getPages();
        List<PDPage> pages = new ArrayList<>();
        tree.forEach(pages::add);
        if (isIdentity(order, pages.size())) return;

        // only pages that survive need their inherited attributes; skipping the rest matters when
        // splitting, which drops nearly every page, once per part
        for (int i : new java.util.LinkedHashSet<>(order)) materializeInherited(pages.get(i));

        Set<COSDictionary> kept = identitySet();
        List<PDPage> newPages = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (int i : order) {
            PDPage p = pages.get(i);
            if (seen.add(i)) {
                newPages.add(p);
                kept.add(p.getCOSObject());
            } else {
                newPages.add(duplicate(p));
            }
        }
        Set<COSDictionary> deleted = identitySet();
        for (PDPage p : pages) if (!kept.contains(p.getCOSObject())) deleted.add(p.getCOSObject());

        // Rebuild a flat page tree; old intermediate nodes become unreachable.
        COSDictionary root = tree.getCOSObject();
        root.setItem(COSName.KIDS, new COSArray());
        root.setInt(COSName.COUNT, 0);
        for (PDPage p : newPages) {
            p.getCOSObject().removeItem(COSName.PARENT);
            tree.add(p);
        }

        PDDocumentCatalog catalog = doc.getDocumentCatalog();
        catalog.setPageLabels(null); // labels are indexed by position; no longer meaningful
        if (!deleted.isEmpty()) pruneReferences(doc, newPages, deleted);
    }

    private static boolean isIdentity(List<Integer> order, int n) {
        if (order.size() != n) return false;
        for (int i = 0; i < n; i++) if (order.get(i) != i) return false;
        return true;
    }

    /** Copies attributes inherited from page-tree nodes onto the page itself. */
    private static void materializeInherited(PDPage p) {
        PDResources res = p.getResources();
        if (res != null) p.setResources(res);
        p.setMediaBox(p.getMediaBox());
        p.setCropBox(p.getCropBox());
        p.setRotation(p.getRotation());
    }

    /**
     * Second occurrence of a page: shallow copy sharing content and resources. Annotations are
     * cloned (one page per annotation); form widgets stay on the first occurrence only.
     */
    private static PDPage duplicate(PDPage page) {
        COSDictionary src = page.getCOSObject();
        COSDictionary dict = new COSDictionary(src);
        dict.removeItem(COSName.B);
        dict.removeItem(COSName.STRUCT_PARENTS);
        COSArray annots = src.getCOSArray(COSName.ANNOTS);
        if (annots != null) {
            Map<COSDictionary, COSDictionary> clones = new IdentityHashMap<>();
            COSArray copy = new COSArray();
            for (int i = 0; i < annots.size(); i++) {
                if (!(annots.getObject(i) instanceof COSDictionary a)) continue;
                if (COSName.WIDGET.equals(a.getCOSName(COSName.SUBTYPE))) continue;
                COSDictionary c = new COSDictionary(a);
                c.setItem(COSName.P, dict);
                c.removeItem(COSName.STRUCT_PARENT);
                clones.put(a, c);
                copy.add(c);
            }
            // keep popup/parent/in-reply-to links pointing at the cloned siblings
            for (COSDictionary c : clones.values()) {
                for (COSName key : List.of(COSName.POPUP, COSName.PARENT, COSName.IRT)) {
                    if (c.getDictionaryObject(key) instanceof COSDictionary ref) {
                        COSDictionary mapped = clones.get(ref);
                        if (mapped != null) c.setItem(key, mapped);
                        else c.removeItem(key);
                    }
                }
            }
            dict.setItem(COSName.ANNOTS, copy);
        }
        return new PDPage(dict);
    }

    // ---- pruning ---------------------------------------------------------------------------

    private static void pruneReferences(PDDocument doc, List<PDPage> pages, Set<COSDictionary> deleted)
            throws IOException {
        PDDocumentCatalog catalog = doc.getDocumentCatalog();

        // Resolve everything against the still-intact named destinations first.
        PDDocumentOutline outline = catalog.getDocumentOutline();
        if (outline != null) {
            pruneOutline(outline.getCOSObject(), catalog, deleted);
            Outlines.fixCounts(outline.getCOSObject(), true);
        }

        Set<COSDictionary> keptWidgets = identitySet();
        for (PDPage p : pages) {
            COSArray annots = p.getCOSObject().getCOSArray(COSName.ANNOTS);
            if (annots == null) continue;
            COSArray filtered = new COSArray();
            for (PDAnnotation a : p.getAnnotations()) {
                if (a instanceof PDAnnotationLink link && targetsDeleted(link.getDestination(), link.getAction(), catalog, deleted)) {
                    continue;
                }
                // buttons and other annotations stay, minus a jump to a page that is gone
                COSDictionary action = a.getCOSObject().getCOSDictionary(COSName.A);
                if (action != null && targetsDeleted(null, PDActionFactory.createAction(action), catalog, deleted)) {
                    a.getCOSObject().removeItem(COSName.A);
                }
                if (COSName.WIDGET.equals(a.getCOSObject().getCOSName(COSName.SUBTYPE))) keptWidgets.add(a.getCOSObject());
                filtered.add(a.getCOSObject());
            }
            p.getCOSObject().setItem(COSName.ANNOTS, filtered);
        }

        PDDestinationOrAction open = catalog.getOpenAction();
        if ((open instanceof PDDestination d && targetsDeleted(d, null, catalog, deleted))
                || (open instanceof PDAction a && targetsDeleted(null, a, catalog, deleted))) {
            catalog.getCOSObject().removeItem(COSName.OPEN_ACTION);
        }

        pruneNamedDestinations(catalog, deleted);

        PDAcroForm form = catalog.getAcroForm(null);
        if (form != null) {
            COSArray fields = form.getCOSObject().getCOSArray(COSName.FIELDS);
            if (fields != null) form.getCOSObject().setItem(COSName.FIELDS, keepFieldKids(fields, keptWidgets));
            // the calculation order would otherwise keep removed fields (and their values) alive
            COSArray order = form.getCOSObject().getCOSArray(COSName.CO);
            if (order != null) form.getCOSObject().setItem(COSName.CO, keptOnly(order, form));
        }

        // Structure tree and article threads reference pages throughout; drop rather than
        // rewrite (removing pages from a tagged PDF breaks its tags anyway).
        catalog.setStructureTreeRoot(null);
        catalog.getCOSObject().removeItem(COSName.MARK_INFO);
        catalog.getCOSObject().removeItem(COSName.THREADS);
        for (PDPage p : pages) {
            p.getCOSObject().removeItem(COSName.STRUCT_PARENTS);
            p.getCOSObject().removeItem(COSName.B);
        }

        sever(doc.getDocument().getTrailer(), deleted);
    }

    /** Entries of {@code order} that are still part of the field tree. */
    private static COSArray keptOnly(COSArray order, PDAcroForm form) {
        Set<COSDictionary> live = identitySet();
        form.getFieldTree().forEach(f -> live.add(f.getCOSObject()));
        COSArray out = new COSArray();
        for (int i = 0; i < order.size(); i++) {
            if (order.getObject(i) instanceof COSDictionary d && live.contains(d)) out.add(order.get(i));
        }
        return out;
    }

    /**
     * Last line of defence: nulls every remaining reference to a deleted page, wherever it
     * hides (additional actions, chained actions, popups, ...). One surviving reference is
     * enough for the writer to include the whole page in the output.
     */
    private static void sever(COSDictionary trailer, Set<COSDictionary> deleted) {
        Set<COSBase> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSBase> todo = new ArrayDeque<>();
        todo.push(trailer);
        while (!todo.isEmpty()) {
            COSBase node = todo.pop();
            if (!seen.add(node)) continue;
            if (node instanceof COSDictionary dict) {
                for (COSName key : new ArrayList<>(dict.keySet())) {
                    COSBase value = dict.getDictionaryObject(key);
                    if (value instanceof COSDictionary d && deleted.contains(d)) dict.setItem(key, COSNull.NULL);
                    else if (value != null) todo.push(value);
                }
            } else if (node instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) {
                    COSBase value = array.getObject(i);
                    if (value instanceof COSDictionary d && deleted.contains(d)) array.set(i, COSNull.NULL);
                    else if (value != null) todo.push(value);
                }
            }
        }
    }

    /** Drops outline items pointing at deleted pages; keeps such items' children. */
    private static void pruneOutline(COSDictionary node, PDDocumentCatalog catalog, Set<COSDictionary> deleted)
            throws IOException {
        List<COSDictionary> keep = new ArrayList<>();
        for (COSDictionary child : Outlines.children(node)) {
            pruneOutline(child, catalog, deleted);
            PDOutlineItem item = new PDOutlineItem(child);
            if (targetsDeleted(item.getDestination(), item.getAction(), catalog, deleted)) {
                if (Outlines.children(child).isEmpty()) continue;
                child.removeItem(COSName.DEST);
                child.removeItem(COSName.A);
            }
            keep.add(child);
        }
        Outlines.setChildren(node, keep);
    }

    private static boolean targetsDeleted(PDDestination dest, PDAction action, PDDocumentCatalog catalog,
                                          Set<COSDictionary> deleted) throws IOException {
        if (dest == null && action instanceof PDActionGoTo goTo) dest = goTo.getDestination();
        if (dest instanceof PDNamedDestination named) dest = catalog.findNamedDestinationPage(named);
        return dest instanceof PDPageDestination pd && pd.getPage() != null
                && deleted.contains(pd.getPage().getCOSObject());
    }

    private static void pruneNamedDestinations(PDDocumentCatalog catalog, Set<COSDictionary> deleted) throws IOException {
        PDDocumentNameDictionary names = catalog.getNames();
        if (names != null && names.getDests() != null) {
            Map<String, PDPageDestination> all = new java.util.LinkedHashMap<>();
            collectDests(names.getDests(), all);
            all.values().removeIf(d -> d.getPage() != null && deleted.contains(d.getPage().getCOSObject()));
            var fresh = new org.apache.pdfbox.pdmodel.PDDestinationNameTreeNode();
            fresh.setNames(all);
            names.setDests(fresh);
        }
        PDDocumentNameDestinationDictionary legacy = catalog.getDests();
        if (legacy != null) {
            COSDictionary d = legacy.getCOSObject();
            for (COSName key : new ArrayList<>(d.keySet())) {
                PDDestination dest = legacy.getDestination(key.getName());
                if (dest instanceof PDPageDestination pd && pd.getPage() != null
                        && deleted.contains(pd.getPage().getCOSObject())) {
                    d.removeItem(key);
                }
            }
        }
    }

    private static void collectDests(PDNameTreeNode<PDPageDestination> node,
                                     Map<String, PDPageDestination> out) throws IOException {
        Map<String, PDPageDestination> leaf = node.getNames();
        if (leaf != null) out.putAll(leaf);
        List<PDNameTreeNode<PDPageDestination>> kids = node.getKids();
        if (kids != null) for (var k : kids) collectDests(k, out);
    }

    /** Keeps field-tree nodes that still lead to a widget on a kept page. */
    private static COSArray keepFieldKids(COSArray kids, Set<COSDictionary> keptWidgets) {
        COSArray out = new COSArray();
        for (int i = 0; i < kids.size(); i++) {
            COSBase raw = kids.get(i);
            if (!(kids.getObject(i) instanceof COSDictionary node)) continue;
            COSArray sub = node.getCOSArray(COSName.KIDS);
            boolean keep;
            if (sub != null) {
                COSArray filtered = keepFieldKids(sub, keptWidgets);
                node.setItem(COSName.KIDS, filtered);
                keep = filtered.size() > 0;
            } else if (COSName.WIDGET.equals(node.getCOSName(COSName.SUBTYPE))) {
                keep = keptWidgets.contains(node);
            } else {
                keep = true;
            }
            if (keep) out.add(raw instanceof COSObject ? raw : node);
        }
        return out;
    }

    static Set<COSDictionary> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}
