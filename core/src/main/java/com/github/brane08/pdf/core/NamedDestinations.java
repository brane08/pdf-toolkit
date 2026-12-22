package com.github.brane08.pdf.core;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Carries named destinations across a merge. PDFBox concatenates the name trees as they are, so
 * two documents that both define e.g. {@code section.1} (usual for LaTeX output) end up with
 * links into the wrong file. Instead: {@link #detach} takes the names out of each source before
 * it is appended, renaming clashes and the references to them, and {@link #attach} writes one
 * sorted tree into the result.
 */
final class NamedDestinations {

    private static final COSName DEST = COSName.DEST;
    private static final COSName D = COSName.D;

    /** A destination: the page's index in the merged document plus the original view array. */
    private record Target(COSString key, int page, COSArray view) {}

    private final Map<String, Target> combined = new LinkedHashMap<>();

    /**
     * Removes the named destinations of {@code src}, whose pages will start at {@code offset}
     * in the merged document.
     */
    void detach(PDDocument src, int offset) {
        COSDictionary catalog = src.getDocumentCatalog().getCOSObject();
        COSDictionary names = catalog.getCOSDictionary(COSName.NAMES);

        Map<String, COSString> keys = new LinkedHashMap<>();
        Map<String, COSBase> values = new LinkedHashMap<>();
        Set<String> legacy = new java.util.HashSet<>();
        COSDictionary old = catalog.getCOSDictionary(COSName.DESTS); // PDF 1.1 style
        if (old != null) {
            for (COSName k : old.keySet()) {
                keys.put(k.getName(), new COSString(k.getName()));
                values.put(k.getName(), old.getDictionaryObject(k));
                legacy.add(k.getName());
            }
        }
        if (names != null) readTree(names.getCOSDictionary(COSName.DESTS), keys, values, legacy);
        if (values.isEmpty()) return;

        Map<COSDictionary, Integer> pageIndex = new IdentityHashMap<>();
        int i = 0;
        for (PDPage p : src.getPages()) pageIndex.put(p.getCOSObject(), i++);

        // references to rewrite: renamed names, and name objects (they only work with /Dests)
        Map<String, COSString> rewrite = new HashMap<>();
        for (var e : values.entrySet()) {
            String name = e.getKey();
            COSBase value = e.getValue() instanceof COSDictionary d ? d.getDictionaryObject(D) : e.getValue();
            if (!(value instanceof COSArray view) || view.size() == 0
                    || !(view.getObject(0) instanceof COSDictionary page) || !pageIndex.containsKey(page)) {
                continue; // dangling
            }
            String unique = name;
            for (int n = 2; combined.containsKey(unique) || (!unique.equals(name) && values.containsKey(unique)); n++) {
                unique = name + "~" + n;
            }
            COSString key = unique.equals(name) ? keys.get(name) : new COSString(unique);
            if (!unique.equals(name) || legacy.contains(name)) rewrite.put(name, key);
            combined.put(unique, new Target(key, offset + pageIndex.get(page), view));
        }

        catalog.removeItem(COSName.DESTS);
        if (names != null) names.removeItem(COSName.DESTS);
        if (!rewrite.isEmpty()) rewriteReferences(src.getDocument().getTrailer(), rewrite);
    }

    /** Writes the collected destinations into {@code doc}, replacing any it has. */
    void attach(PDDocument doc) {
        if (combined.isEmpty()) return;
        List<Target> sorted = new ArrayList<>(combined.values());
        sorted.sort((a, b) -> Arrays.compareUnsigned(a.key().getBytes(), b.key().getBytes()));
        COSArray pairs = new COSArray();
        for (Target t : sorted) {
            COSArray view = new COSArray();
            for (int i = 0; i < t.view().size(); i++) view.add(t.view().get(i));
            view.set(0, doc.getPage(t.page()).getCOSObject());
            pairs.add(t.key());
            pairs.add(view);
        }
        COSDictionary tree = new COSDictionary();
        tree.setItem(COSName.NAMES, pairs);
        COSDictionary catalog = doc.getDocumentCatalog().getCOSObject();
        COSDictionary names = catalog.getCOSDictionary(COSName.NAMES);
        if (names == null) {
            names = new COSDictionary();
            catalog.setItem(COSName.NAMES, names);
        }
        names.setItem(COSName.DESTS, tree);
    }

    private static void readTree(COSDictionary root, Map<String, COSString> keys, Map<String, COSBase> values,
                                 Set<String> legacy) {
        if (root == null) return;
        Deque<COSDictionary> todo = new ArrayDeque<>(List.of(root));
        Set<COSDictionary> seen = PageReorder.identitySet();
        while (!todo.isEmpty()) {
            COSDictionary node = todo.pop();
            if (!seen.add(node)) continue;
            COSArray pairs = node.getCOSArray(COSName.NAMES);
            if (pairs != null) {
                for (int i = 0; i + 1 < pairs.size(); i += 2) {
                    if (pairs.getObject(i) instanceof COSString key) {
                        keys.put(key.getString(), key);
                        values.put(key.getString(), pairs.getObject(i + 1));
                        legacy.remove(key.getString());
                    }
                }
            }
            COSArray kids = node.getCOSArray(COSName.KIDS);
            if (kids != null) {
                for (int i = 0; i < kids.size(); i++) {
                    if (kids.getObject(i) instanceof COSDictionary kid) todo.add(kid);
                }
            }
        }
    }

    /** Updates every /Dest entry and GoTo action reachable from {@code root}. */
    private static void rewriteReferences(COSDictionary root, Map<String, COSString> rewrite) {
        Set<COSBase> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSBase> todo = new ArrayDeque<>();
        todo.push(root);
        while (!todo.isEmpty()) {
            COSBase node = todo.pop();
            if (!seen.add(node)) continue;
            if (node instanceof COSDictionary dict) {
                replace(dict, DEST, rewrite);
                if (COSName.getPDFName("GoTo").equals(dict.getDictionaryObject(COSName.S))) {
                    replace(dict, D, rewrite);
                }
                for (COSName key : dict.keySet()) {
                    COSBase value = dict.getDictionaryObject(key);
                    if (value != null) todo.push(value);
                }
            } else if (node instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) {
                    COSBase value = array.getObject(i);
                    if (value != null) todo.push(value);
                }
            }
        }
    }

    private static void replace(COSDictionary dict, COSName key, Map<String, COSString> rewrite) {
        COSBase value = dict.getDictionaryObject(key);
        String name = value instanceof COSString s ? s.getString()
                : value instanceof COSName n ? n.getName() : null;
        if (name != null && rewrite.containsKey(name)) dict.setItem(key, rewrite.get(name));
    }
}
