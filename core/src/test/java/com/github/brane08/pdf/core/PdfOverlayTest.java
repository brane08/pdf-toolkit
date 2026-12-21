package com.github.brane08.pdf.core;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfOverlayTest {

    @TempDir Path tmp;

    /** Pages of 300x500; each draws a filled box at (x, y) if x >= 0, or a white page-sized box if opaque. */
    private Path pdf(String name, int pages, int boxX, int boxY, boolean opaque) throws IOException {
        Path p = tmp.resolve(name);
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                PDPage page = new PDPage(new PDRectangle(300, 500));
                d.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(d, page)) {
                    if (opaque) {
                        cs.setNonStrokingColor(1f, 1f, 1f);
                        cs.addRect(0, 0, 300, 500);
                        cs.fill();
                    }
                    if (boxX >= 0) {
                        cs.setNonStrokingColor(0f, 0f, 0f);
                        cs.addRect(boxX + i * 50, boxY, 40, 40); // shifts per page, to tell pages apart
                        cs.fill();
                    }
                }
            }
            d.save(p.toFile());
        }
        return p;
    }

    private PdfOverlay.Options opts(Path overlay) {
        PdfOverlay.Options o = new PdfOverlay.Options();
        o.overlay = overlay;
        return o;
    }

    @Test
    void letterheadOnEveryPage() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOverlay.overlay(pdf("in.pdf", 3, -1, 0, false), out, opts(pdf("lh.pdf", 1, 10, 450, false)));
        for (int i = 0; i < 3; i++) {
            Rectangle ink = Render.ink(Render.page(out, i));
            assertNotNull(ink);
            assertTrue(ink.x < 20 && ink.y < 20, "top-left box on page " + i + ": " + ink);
        }
    }

    @Test
    void backgroundIsHiddenByOpaquePageButForegroundIsNot() throws IOException {
        Path in = pdf("in.pdf", 1, -1, 0, true);
        Path lh = pdf("lh.pdf", 1, 10, 450, false);
        Path out = tmp.resolve("out.pdf");
        PdfOverlay.overlay(in, out, opts(lh));
        assertNull(Render.ink(Render.page(out, 0)));
        PdfOverlay.Options o = opts(lh);
        o.onTop = true;
        PdfOverlay.overlay(in, out, o);
        assertNotNull(Render.ink(Render.page(out, 0)));
    }

    @Test
    void rangesAndFirstPage() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOverlay.Options o = opts(pdf("lh.pdf", 1, 10, 450, false));
        o.firstPage = pdf("first.pdf", 1, 200, 10, false); // bottom-right box
        o.pages = "3";
        PdfOverlay.overlay(pdf("in.pdf", 3, -1, 0, false), out, o);
        assertTrue(Render.ink(Render.page(out, 0)).x > 150);          // first-page overlay
        assertNull(Render.ink(Render.page(out, 1)));                  // not in range
        assertTrue(Render.ink(Render.page(out, 2)).x < 20);           // default overlay
    }

    @Test
    void cycleUsesMatchingOverlayPages() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOverlay.Options o = opts(pdf("lh.pdf", 2, 10, 450, false)); // box x = 10, 60
        o.cycle = true;
        PdfOverlay.overlay(pdf("in.pdf", 3, -1, 0, false), out, o);
        assertTrue(Render.ink(Render.page(out, 0)).x < 20);
        assertTrue(Render.ink(Render.page(out, 1)).x > 50);
        assertTrue(Render.ink(Render.page(out, 2)).x < 20);           // wraps around
        o.pages = "1";
        assertThrows(IllegalArgumentException.class, () -> PdfOverlay.overlay(out, tmp.resolve("x.pdf"), o));
    }
}
