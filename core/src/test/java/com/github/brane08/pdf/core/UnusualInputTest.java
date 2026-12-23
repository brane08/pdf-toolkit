package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.metadata.IIOMetadataNode;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Odd but real inputs: destinations by page number, attachments, palettes, fax resolutions. */
class UnusualInputTest {

    @TempDir Path tmp;

    private static COSArray byNumber(int page) {
        COSArray view = new COSArray();
        view.add(COSInteger.get(page));
        view.add(COSName.getPDFName("Fit"));
        return view;
    }

    private static COSDictionary nameTree(String name, org.apache.pdfbox.cos.COSBase value) {
        COSArray pairs = new COSArray();
        pairs.add(new COSString(name));
        pairs.add(value);
        COSDictionary tree = new COSDictionary();
        tree.setItem(COSName.NAMES, pairs);
        return tree;
    }

    /** Widths base..base+3; page 1 links to page 3 by name and directly, both by page number; 200 kB attached. */
    private Path doc(String file, int base) throws IOException {
        Path path = tmp.resolve(file);
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < 4; i++) d.addPage(new PDPage(new PDRectangle(base + i, 500)));
            byte[] data = new byte[200_000];
            new Random(1).nextBytes(data);
            PDComplexFileSpecification spec = new PDComplexFileSpecification();
            spec.setFile("data.bin");
            spec.setEmbeddedFile(new PDEmbeddedFile(d, new ByteArrayInputStream(data)));
            COSDictionary names = new COSDictionary();
            names.setItem(COSName.DESTS, nameTree("ch", byNumber(2)));
            names.setItem(COSName.EMBEDDED_FILES, nameTree("data", spec.getCOSObject()));
            d.getDocumentCatalog().getCOSObject().setItem(COSName.NAMES, names);
            PDAnnotationLink named = new PDAnnotationLink();
            named.setRectangle(new PDRectangle(1, 1, 9, 9));
            named.setDestination(new PDNamedDestination("ch"));
            PDAnnotationLink direct = new PDAnnotationLink();
            direct.setRectangle(new PDRectangle(20, 1, 9, 9));
            direct.getCOSObject().setItem(COSName.DEST, byNumber(2));
            d.getPage(0).setAnnotations(List.of(named, direct));
            d.save(path.toFile());
        }
        return path;
    }

    private static void assertLinks(PDDocument d, int page, int expectedWidth) throws IOException {
        var links = d.getPage(page).getAnnotations();
        assertEquals(2, links.size());
        for (var a : links) {
            var dest = ((PDAnnotationLink) a).getDestination();
            PDPageDestination target = dest instanceof PDNamedDestination n
                    ? d.getDocumentCatalog().findNamedDestinationPage(n) : (PDPageDestination) dest;
            assertEquals(expectedWidth, (int) target.getPage().getMediaBox().getWidth());
        }
    }

    @Test
    void destinationsByPageNumberSurviveMergeAndReorder() throws IOException {
        Path a = doc("a.pdf", 100);
        Path b = doc("b.pdf", 200);
        Path out = tmp.resolve("m.pdf");
        PdfOps.merge(List.of(a, b), out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertLinks(d, 0, 102);
            assertLinks(d, 4, 202);
        }
        PdfOps.reverse(a, out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertLinks(d, 3, 102);
        }
    }

    @Test
    void splitLeavesAttachmentsOutAndKeepsLinks() throws IOException {
        Path in = doc("a.pdf", 100);
        assertTrue(PdfFiles.hasAttachments(in, ""));
        // through encryption as well: stream data has to arrive decrypted
        Path locked = tmp.resolve("locked.pdf");
        PdfSecurity.encrypt(in, locked, "owner", "", new PdfSecurity.Permissions(true, true, false, false));
        List<Path> parts = PdfOps.splitAt(locked, tmp.resolve("parts"), "1-3,4", false, "owner");
        for (Path part : parts) {
            assertTrue(Files.size(part) < 20_000, part + " is " + Files.size(part));
            assertFalse(PdfFiles.hasAttachments(part, ""));
        }
        try (PDDocument d = Loader.loadPDF(parts.get(0).toFile())) {
            assertEquals(3, d.getNumberOfPages());
            assertLinks(d, 0, 102);
        }
    }

    @Test
    void twoColourImageKeepsItsColours() throws IOException {
        byte zero = 0;
        byte full = (byte) 255;
        IndexColorModel blackOnYellow = new IndexColorModel(1, 2,
                new byte[]{zero, full}, new byte[]{zero, full}, new byte[]{zero, zero});
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_BYTE_BINARY, blackOnYellow);
        var g = image.createGraphics();
        g.setColor(Color.YELLOW);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        Path png = tmp.resolve("y.png");
        ImageIO.write(image, "png", png.toFile());
        Path out = tmp.resolve("y.pdf");
        PdfImages.toPdf(List.of(png), out, new PdfImages.Options());
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            Color c = new Color(new PDFRenderer(d).renderImage(0).getRGB(10, 10));
            assertEquals(Color.YELLOW, c);
        }
    }

    @Test
    void faxResolutionKeepsThePageShape() throws IOException {
        BufferedImage image = new BufferedImage(1728, 1078, BufferedImage.TYPE_BYTE_GRAY); // 204 x 98 dpi
        var writer = ImageIO.getImageWritersByFormatName("png").next();
        var meta = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image), null);
        IIOMetadataNode root = new IIOMetadataNode("javax_imageio_png_1.0");
        IIOMetadataNode phys = new IIOMetadataNode("pHYs");
        phys.setAttribute("pixelsPerUnitXAxis", "8031");
        phys.setAttribute("pixelsPerUnitYAxis", "3858");
        phys.setAttribute("unitSpecifier", "meter");
        root.appendChild(phys);
        meta.mergeTree("javax_imageio_png_1.0", root);
        Path png = tmp.resolve("fax.png");
        try (var out = ImageIO.createImageOutputStream(png.toFile())) {
            writer.setOutput(out);
            writer.write(new IIOImage(image, null, meta));
        }
        Path pdf = tmp.resolve("fax.pdf");
        PdfImages.toPdf(List.of(png), pdf, new PdfImages.Options());
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            assertEquals(8.5, d.getPage(0).getMediaBox().getWidth() / 72, 0.1);
            assertEquals(11, d.getPage(0).getMediaBox().getHeight() / 72, 0.1);
        }
    }
}
