package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Two documents that both call a destination "section.1" must keep their own links. */
class NamedDestinationMergeTest {

    @TempDir Path tmp;

    enum Style { FLAT, KIDS, LEGACY }

    /** Page widths base, base+1; page 1 links (annotation /Dest and GoTo action) to page 2 by name. */
    private Path doc(String file, int base, Style style) throws IOException {
        Path path = tmp.resolve(file);
        try (PDDocument d = new PDDocument()) {
            PDPage first = new PDPage(new PDRectangle(base, 500));
            PDPage second = new PDPage(new PDRectangle(base + 1, 500));
            d.addPage(first);
            d.addPage(second);

            COSArray view = new COSArray();
            view.add(second.getCOSObject());
            view.add(COSName.getPDFName("Fit"));
            COSDictionary catalog = d.getDocumentCatalog().getCOSObject();
            if (style == Style.LEGACY) {
                COSDictionary dests = new COSDictionary();
                dests.setItem(COSName.getPDFName("section.1"), view);
                catalog.setItem(COSName.DESTS, dests);
            } else {
                COSArray pairs = new COSArray();
                pairs.add(new COSString("section.1"));
                pairs.add(view);
                COSDictionary tree = new COSDictionary();
                tree.setItem(COSName.NAMES, pairs);
                if (style == Style.KIDS) {
                    COSArray kids = new COSArray();
                    kids.add(tree);
                    tree = new COSDictionary();
                    tree.setItem(COSName.KIDS, kids);
                }
                COSDictionary names = new COSDictionary();
                names.setItem(COSName.DESTS, tree);
                catalog.setItem(COSName.NAMES, names);
            }

            PDAnnotationLink direct = new PDAnnotationLink();
            direct.setRectangle(new PDRectangle(10, 10, 20, 20));
            PDAnnotationLink action = new PDAnnotationLink();
            action.setRectangle(new PDRectangle(40, 10, 20, 20));
            PDActionGoTo goTo = new PDActionGoTo();
            if (style == Style.LEGACY) {
                direct.getCOSObject().setItem(COSName.DEST, COSName.getPDFName("section.1"));
                goTo.getCOSObject().setItem(COSName.D, COSName.getPDFName("section.1"));
            } else {
                direct.setDestination(new PDNamedDestination("section.1"));
                goTo.setDestination(new PDNamedDestination("section.1"));
            }
            action.setAction(goTo);
            first.getAnnotations().add(direct);
            first.setAnnotations(java.util.List.of(direct, action));
            d.save(path.toFile());
        }
        return path;
    }

    /** Width of the page each link on {@code page} leads to. */
    private static void assertLinks(PDDocument d, int page, int expectedWidth) throws IOException {
        for (var a : d.getPage(page).getAnnotations()) {
            PDAnnotationLink link = (PDAnnotationLink) a;
            PDDestination dest = link.getDestination() != null ? link.getDestination()
                    : ((PDActionGoTo) link.getAction()).getDestination();
            PDPageDestination target = d.getDocumentCatalog().findNamedDestinationPage((PDNamedDestination) dest);
            assertEquals(expectedWidth, (int) target.getPage().getMediaBox().getWidth(), "link on page " + (page + 1));
        }
    }

    @ParameterizedTest
    @CsvSource({"FLAT,FLAT", "KIDS,FLAT", "FLAT,KIDS", "LEGACY,LEGACY", "LEGACY,FLAT", "KIDS,LEGACY"})
    void mergeKeepsEachFilesLinks(Style a, Style b) throws IOException {
        Path out = tmp.resolve("m.pdf");
        PdfOps.merge(java.util.List.of(doc("a.pdf", 100, a), doc("b.pdf", 200, b)), out, true);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertLinks(d, 0, 101);
            assertLinks(d, 2, 201);
        }
    }

    @ParameterizedTest
    @CsvSource({"FLAT,FLAT", "LEGACY,KIDS"})
    void interleaveKeepsEachFilesLinks(Style a, Style b) throws IOException {
        Path out = tmp.resolve("il.pdf");
        PdfOps.interleave(doc("a.pdf", 100, a), doc("b.pdf", 200, b), false, out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertLinks(d, 0, 101); // a1
            assertLinks(d, 1, 201); // b1
        }
    }
}
