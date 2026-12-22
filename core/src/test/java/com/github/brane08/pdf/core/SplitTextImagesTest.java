package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SplitTextImagesTest {

    @TempDir Path tmp;

    /** 5 pages reading "page N"; bookmarks at pages 2 and 4; a form field on page 4. */
    private Path book() throws IOException {
        Path file = tmp.resolve("book.pdf");
        try (PDDocument d = new PDDocument()) {
            for (int i = 1; i <= 5; i++) {
                PDPage page = new PDPage();
                d.addPage(page);
                try (var content = new PDPageContentStream(d, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(72, 700);
                    content.showText("page " + i);
                    content.endText();
                }
            }
            PDDocumentOutline outline = new PDDocumentOutline();
            d.getDocumentCatalog().setDocumentOutline(outline);
            for (var mark : List.of(new Object[]{"Intro: a/b", 1}, new Object[]{"Body", 3})) {
                PDOutlineItem item = new PDOutlineItem();
                item.setTitle((String) mark[0]);
                PDPageFitDestination dest = new PDPageFitDestination();
                dest.setPage(d.getPage((int) mark[1]));
                item.setDestination(dest);
                outline.addLast(item);
            }
            PDAcroForm form = new PDAcroForm(d);
            d.getDocumentCatalog().setAcroForm(form);
            PDTextField field = new PDTextField(form);
            field.setPartialName("onPage4");
            var widget = field.getWidgets().getFirst();
            widget.setPage(d.getPage(3));
            widget.setRectangle(new org.apache.pdfbox.pdmodel.common.PDRectangle(10, 10, 50, 20));
            d.getPage(3).getAnnotations().add(widget);
            d.getPage(3).setAnnotations(List.of(widget));
            form.getFields().add(field);
            form.setFields(List.of(field));
            d.save(file.toFile());
        }
        return file;
    }

    private static List<String> names(List<Path> files) {
        return files.stream().map(p -> p.getFileName().toString()).toList();
    }

    @Test
    void splitByBookmarkNamesPartsAndKeepsWhatBelongsToThem() throws IOException {
        List<Path> parts = PdfOps.splitByBookmarks(book(), tmp.resolve("by"), false, "");
        assertEquals(List.of("book-1-front.pdf", "book-2-Intro_ a_b.pdf", "book-3-Body.pdf"), names(parts));
        try (PDDocument body = Loader.loadPDF(parts.get(2).toFile())) {
            assertEquals(2, body.getNumberOfPages());
            var bookmark = body.getDocumentCatalog().getDocumentOutline().getFirstChild();
            assertEquals("Body", bookmark.getTitle());
            assertEquals(0, body.getPages().indexOf(bookmark.findDestinationPage(body)));
            assertNotNull(body.getDocumentCatalog().getAcroForm(null).getField("onPage4"));
        }
    }

    @Test
    void splitAtRangesAndFixedSize() throws IOException {
        Path in = book();
        List<Path> at = PdfOps.splitAt(in, tmp.resolve("at"), "1-2,z,3-", false, "");
        assertEquals(List.of("book-1.pdf", "book-2.pdf", "book-3.pdf"), names(at));
        assertEquals(1, PdfOps.info(at.get(1)).pages());
        assertEquals(3, PdfOps.info(at.get(2)).pages());
        assertEquals(3, PdfOps.split(in, tmp.resolve("n"), 2, false).size());
    }

    @Test
    void splitByBookmarkWithoutBookmarksSaysSo() throws IOException {
        Path plain = tmp.resolve("plain.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.save(plain.toFile());
        }
        assertThrows(IllegalArgumentException.class, () -> PdfOps.splitByBookmarks(plain, tmp, false, ""));
    }

    @Test
    void extractsTextInTheOrderAsked() throws IOException {
        StringWriter out = new StringWriter();
        PdfText.extract(book(), "3,1", "", out);
        assertEquals(List.of("page 3", "page 1"), out.toString().lines().toList());
    }

    /** 40x20, left half red, right half blue. */
    private BufferedImage picture() {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 20, 20);
        g.setColor(Color.BLUE);
        g.fillRect(20, 0, 20, 20);
        g.dispose();
        return image;
    }

    private Path image(String name, String format) throws IOException {
        Path p = tmp.resolve(name);
        assertTrue(ImageIO.write(picture(), format, p.toFile()));
        return p;
    }

    @Test
    void everyImageFormatBecomesAPage() throws IOException {
        List<Path> images = List.of(image("a.jpg", "jpg"), image("b.png", "png"), image("c.tif", "tiff"),
                image("d.bmp", "bmp"), image("e.gif", "gif"));
        Path out = tmp.resolve("images.pdf");
        PdfImages.Options options = new PdfImages.Options();
        options.dpi = 72;
        PdfImages.toPdf(images, out, options);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(5, d.getNumberOfPages());
            assertEquals(40, d.getPage(0).getMediaBox().getWidth());
            assertEquals(20, d.getPage(0).getMediaBox().getHeight());
        }
    }

    @Test
    void a4FollowsTheImageOrientationAndExifRotates() throws IOException {
        // the same JPEG with an EXIF block saying "rotate 90 clockwise to display"
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        ImageIO.write(picture(), "jpg", plain);
        byte[] jpeg = plain.toByteArray();
        byte[] exif = {(byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1,
                0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0};
        ByteArrayOutputStream rotated = new ByteArrayOutputStream();
        rotated.write(jpeg, 0, 2);
        rotated.write(exif);
        rotated.write(jpeg, 2, jpeg.length - 2);
        assertEquals(6, PdfImages.orientation(rotated.toByteArray()));
        Path portrait = Files.write(tmp.resolve("p.jpg"), rotated.toByteArray());

        Path out = tmp.resolve("a4.pdf");
        PdfImages.Options options = new PdfImages.Options();
        options.pageSize = PdfImages.PageSize.A4;
        PdfImages.toPdf(List.of(image("l.png", "png"), portrait), out, options);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertTrue(d.getPage(0).getMediaBox().getWidth() > d.getPage(0).getMediaBox().getHeight());
            assertTrue(d.getPage(1).getMediaBox().getWidth() < d.getPage(1).getMediaBox().getHeight());
            // rotated clockwise: the red (left) half ends up on top
            BufferedImage page = new PDFRenderer(d).renderImage(1);
            Color top = new Color(page.getRGB(page.getWidth() / 2, page.getHeight() / 4));
            Color bottom = new Color(page.getRGB(page.getWidth() / 2, page.getHeight() * 3 / 4));
            assertTrue(top.getRed() > 200 && top.getBlue() < 60, "top " + top);
            assertTrue(bottom.getBlue() > 200 && bottom.getRed() < 60, "bottom " + bottom);
        }
    }

    @Test
    void refusesWhatIsNotAnImage() throws IOException {
        Path junk = Files.writeString(tmp.resolve("junk.png"), "nope");
        assertThrows(IllegalArgumentException.class,
                () -> PdfImages.toPdf(List.of(junk), tmp.resolve("o.pdf"), new PdfImages.Options()));
    }
}
