package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PdfStampTest {

    @TempDir Path tmp;

    private Path pdf(int pages, int rotation) throws IOException {
        Path p = tmp.resolve("in-" + pages + "-" + rotation + ".pdf");
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                PDPage page = new PDPage(new PDRectangle(300, 500));
                page.setRotation(rotation);
                d.addPage(page);
            }
            d.save(p.toFile());
        }
        return p;
    }

    private static PdfStamp.Options opts(String text, PdfStamp.Position pos) {
        PdfStamp.Options o = new PdfStamp.Options();
        o.text = text;
        o.position = pos;
        o.fontSize = 20;
        return o;
    }

    /** Bottom-centre must be bottom-centre of the page as displayed, whatever its /Rotate. */
    @ParameterizedTest
    @ValueSource(ints = {0, 90, 180, 270})
    void bottomCenterFollowsDisplayedOrientation(int rotation) throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfStamp.stamp(pdf(1, rotation), out, opts("WWWWWW", PdfStamp.Position.BOTTOM));
        BufferedImage img = Render.page(out, 0);
        Rectangle ink = Render.ink(img);
        assertNotNull(ink);
        assertTrue(ink.width > ink.height, "text should read horizontally: " + ink);
        assertEquals(img.getWidth() / 2.0, ink.getCenterX(), img.getWidth() * 0.05, "centred: " + ink);
        assertTrue(ink.getMaxY() > img.getHeight() - 40 && ink.getMaxY() < img.getHeight() - 15, "near bottom: " + ink);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 90})
    void topRightCorner(int rotation) throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfStamp.stamp(pdf(1, rotation), out, opts("DRAFT", PdfStamp.Position.TOP_RIGHT));
        BufferedImage img = Render.page(out, 0);
        Rectangle ink = Render.ink(img);
        assertTrue(ink.getMaxX() > img.getWidth() - 40 && ink.getMaxX() < img.getWidth() - 15, ink.toString());
        assertTrue(ink.getMinY() < 40 && ink.getMinY() > 15, ink.toString());
    }

    @Test
    void pageNumbersWithRangeAndFirstNumber() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfStamp.Options o = opts("Page {n} of {total}", PdfStamp.Position.BOTTOM);
        o.pages = "2-";
        PdfStamp.stamp(pdf(4, 0), out, o);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            PDFTextStripper t = new PDFTextStripper();
            String[] expected = {"", "Page 1 of 3", "Page 2 of 3", "Page 3 of 3"};
            for (int i = 0; i < 4; i++) {
                t.setStartPage(i + 1);
                t.setEndPage(i + 1);
                assertEquals(expected[i], t.getText(d).strip());
            }
        }
    }

    @Test
    void diagonalWatermarkSpansThePage() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfStamp.Options o = new PdfStamp.Options();
        o.text = "CONFIDENTIAL";
        o.diagonal = true;
        o.opacity = 1;
        o.color = new float[]{0, 0, 0};
        PdfStamp.stamp(pdf(1, 0), out, o);
        BufferedImage img = Render.page(out, 0);
        Rectangle ink = Render.ink(img);
        assertTrue(ink.width > img.getWidth() * 0.6 && ink.height > img.getHeight() * 0.6, ink.toString());
    }

    @Test
    void underIsHiddenByOpaqueContent() throws IOException {
        Path in = tmp.resolve("opaque.pdf");
        try (PDDocument d = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(300, 500));
            d.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(d, page)) {
                cs.setNonStrokingColor(1f, 1f, 1f);
                cs.addRect(0, 0, 300, 500);
                cs.fill();
            }
            d.save(in.toFile());
        }
        Path out = tmp.resolve("out.pdf");
        PdfStamp.Options o = opts("HIDDEN", PdfStamp.Position.CENTER);
        o.under = true;
        PdfStamp.stamp(in, out, o);
        assertNull(Render.ink(Render.page(out, 0)));
        o.under = false;
        PdfStamp.stamp(in, out, o);
        assertNotNull(Render.ink(Render.page(out, 0)));
    }

    @Test
    void nonLatinTextNeedsAFontFile() throws IOException {
        Path in = pdf(1, 0);
        Path out = tmp.resolve("out.pdf");
        var ex = assertThrows(IllegalArgumentException.class,
                () -> PdfStamp.stamp(in, out, opts("Ωmega ☺", PdfStamp.Position.CENTER)));
        assertTrue(ex.getMessage().contains("font file"), ex.getMessage());

        Path ttf = Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");
        assumeTrue(Files.exists(ttf), "DejaVuSans not installed");
        PdfStamp.Options o = opts("Ωmega ☺", PdfStamp.Position.CENTER);
        o.fontFile = ttf;
        PdfStamp.stamp(in, out, o);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals("Ωmega ☺", new PDFTextStripper().getText(d).strip());
        }
    }

    @Test
    void parsing() {
        assertEquals(PdfStamp.Position.BOTTOM_RIGHT, PdfStamp.Position.parse("bottom-right"));
        assertThrows(IllegalArgumentException.class, () -> PdfStamp.Position.parse("middle"));
        assertEquals(PdfStamp.BaseFont.TIMES_BOLD, PdfStamp.BaseFont.parse("Times-Bold"));
        float[] c = PdfStamp.parseColor("#ff8000");
        assertEquals(1f, c[0]);
        assertEquals(128 / 255f, c[1], 1e-6);
        assertThrows(IllegalArgumentException.class, () -> PdfStamp.parseColor("red"));
    }
}
