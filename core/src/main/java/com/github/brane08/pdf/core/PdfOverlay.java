package com.github.brane08.pdf.core;

import org.apache.pdfbox.multipdf.Overlay;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Places pages of another PDF (letterhead, template, stamp) behind or over each page. */
public final class PdfOverlay {

    private PdfOverlay() {}

    public static final class Options {
        /** Overlay PDF; its first page is used unless {@link #cycle}. */
        public Path overlay;
        /** Different overlay for page 1 (e.g. full letterhead vs. continuation sheet); optional. */
        public Path firstPage;
        /** Draw on top of the content instead of behind it. */
        public boolean onTop;
        /** Pages to overlay; null/blank = all. Not combinable with {@link #cycle}. */
        public String pages;
        /** Use overlay page i for input page i, repeating the overlay as needed. */
        public boolean cycle;
        /** Owner password, for encrypted inputs. */
        public String password = "";
    }

    public static void overlay(Path input, Path output, Options o) throws IOException {
        if (o.overlay == null) throw new IllegalArgumentException("Overlay PDF is required");
        boolean ranged = o.pages != null && !o.pages.isBlank();
        if (ranged && o.cycle) throw new IllegalArgumentException("Page ranges can't be combined with cycling overlay pages");
        try (PDDocument doc = PdfFiles.openForChange(input, o.password);
             PDDocument over = PdfFiles.openForChange(o.overlay, o.password);
             PDDocument first = o.firstPage == null ? null : PdfFiles.openForChange(o.firstPage, o.password);
             Overlay ov = new Overlay()) {
            if (over.getNumberOfPages() == 0) throw new IllegalArgumentException(o.overlay + " has no pages");
            ov.setInputPDF(doc);
            ov.setOverlayPosition(o.onTop ? Overlay.Position.FOREGROUND : Overlay.Position.BACKGROUND);
            Map<Integer, PDDocument> specific = new HashMap<>();
            if (ranged) {
                for (int i : PageRanges.parse(o.pages, doc.getNumberOfPages())) specific.put(i + 1, over);
            } else if (o.cycle) {
                ov.setAllPagesOverlayPDF(over);
            } else {
                ov.setDefaultOverlayPDF(over);
            }
            if (first != null) {
                if (ranged) specific.put(1, first);
                else ov.setFirstPageOverlayPDF(first);
            }
            ov.overlayDocuments(specific);
            PdfOps.save(doc, output);
        }
    }
}
