package com.github.brane08.pdf.core;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Copies a document for one part of a split, so that the source is parsed only once however many
 * parts there are. The copy has all pages, but those not wanted are empty stubs: just enough for
 * {@link PageReorder} to tell which bookmarks, links and fields point at them. File attachments
 * are left out, or every part would carry (and disclose) all of them.
 */
final class PartCopy {

    private static final Set<COSName> ATTACHMENTS =
            Set.of(COSName.getPDFName("AF"), COSName.getPDFName("Collection"));
    /** Dropped by PageReorder whenever pages are removed; large, so not worth copying. */
    private static final Set<COSName> STRUCTURE = Set.of(COSName.STRUCT_TREE_ROOT, COSName.THREADS);

    private final PDDocument target = new PDDocument();
    private final Map<COSBase, COSBase> copies = new IdentityHashMap<>();
    private final Deque<COSBase> unfilled = new ArrayDeque<>();
    private final Set<COSDictionary> unwanted = PageReorder.identitySet();
    private final COSDictionary catalog;
    private final COSDictionary names;

    private PartCopy(PDDocument source, List<PDPage> pages, Collection<Integer> wanted) {
        for (PDPage p : pages) unwanted.add(p.getCOSObject());
        for (int i : wanted) unwanted.remove(pages.get(i).getCOSObject());
        catalog = source.getDocumentCatalog().getCOSObject();
        names = catalog.getCOSDictionary(COSName.NAMES);
    }

    /** {@code pages} are all pages of {@code source}. The source must stay open until the copy is saved. */
    static PDDocument of(PDDocument source, List<PDPage> pages, Collection<Integer> wanted) throws IOException {
        PartCopy copy = new PartCopy(source, pages, wanted);
        try {
            copy.target.getDocument().getTrailer().setItem(COSName.ROOT, copy.copy(copy.catalog));
            copy.target.setDocumentInformation(new PDDocumentInformation(
                    (COSDictionary) copy.copy(source.getDocumentInformation().getCOSObject())));
            copy.fill();
            copy.target.setVersion(source.getVersion());
            return copy.target;
        } catch (IOException | RuntimeException e) {
            copy.target.close();
            throw e;
        }
    }

    static boolean hasAttachments(PDDocument doc) {
        COSDictionary catalog = doc.getDocumentCatalog().getCOSObject();
        COSDictionary names = catalog.getCOSDictionary(COSName.NAMES);
        return names != null && names.containsKey(COSName.EMBEDDED_FILES)
                || ATTACHMENTS.stream().anyMatch(catalog::containsKey);
    }

    /** The (possibly still empty) copy of a value; containers are filled in later, without recursion. */
    private COSBase copy(COSBase value) {
        COSBase v = value instanceof COSObject ref ? ref.getObject() : value;
        if (!(v instanceof COSDictionary) && !(v instanceof COSArray)) return v; // immutable
        COSBase known = copies.get(v);
        if (known != null) return known;
        COSBase created = v instanceof COSStream ? target.getDocument().createCOSStream()
                : v instanceof COSDictionary ? new COSDictionary() : new COSArray();
        copies.put(v, created);
        unfilled.push(v);
        return created;
    }

    private void fill() throws IOException {
        while (!unfilled.isEmpty()) {
            COSBase from = unfilled.pop();
            COSBase to = copies.get(from);
            if (from instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) ((COSArray) to).add(copy(array.get(i)));
                continue;
            }
            COSDictionary dict = (COSDictionary) from;
            COSDictionary out = (COSDictionary) to;
            if (unwanted.contains(dict)) {
                out.setItem(COSName.TYPE, COSName.PAGE);
                continue;
            }
            if (from instanceof COSStream stream && stream.hasData()) {
                try (InputStream in = stream.createRawInputStream();
                     OutputStream raw = ((COSStream) to).createRawOutputStream()) {
                    in.transferTo(raw);
                }
            }
            for (COSName key : dict.keySet()) {
                if (skip(dict, key)) continue;
                COSBase value = copy(dict.getItem(key));
                if (value != null) out.setItem(key, value);
            }
        }
    }

    private boolean skip(COSDictionary dict, COSName key) {
        if (dict == names) return COSName.EMBEDDED_FILES.equals(key);
        if (dict == catalog) return ATTACHMENTS.contains(key) || !unwanted.isEmpty() && STRUCTURE.contains(key);
        return dict instanceof COSStream && COSName.LENGTH.equals(key); // set when the data is written
    }
}
