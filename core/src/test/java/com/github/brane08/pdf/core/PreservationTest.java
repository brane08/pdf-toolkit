package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDDestinationNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Bookmarks, links, named destinations and form fields across page operations. */
class PreservationTest {

    @TempDir Path tmp;

    /**
     * 4 pages, widths 100..103 (p1..p4).
     * Outline: P1->p1, P3->p3 { P4->p4 }, Group { P2->p2 }.
     * p1 links: ->p3 (explicit), ->p2 (explicit). p4 link: named "n2" (->p2).
     * Named dests: n2->p2, n4->p4. Fields: f2 on p2, f4 on p4.
     */
    private Path fixture(String name) throws IOException {
        Path file = tmp.resolve(name);
        try (PDDocument d = new PDDocument()) {
            List<PDPage> p = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                PDPage page = new PDPage(new PDRectangle(100 + i, 500));
                page.setResources(new PDResources());
                d.addPage(page);
                p.add(page);
            }
            PDDocumentOutline outline = new PDDocumentOutline();
            d.getDocumentCatalog().setDocumentOutline(outline);
            outline.addLast(item("P1", p.get(0)));
            PDOutlineItem p3 = item("P3", p.get(2));
            outline.addLast(p3);
            p3.addLast(item("P4", p.get(3)));
            PDOutlineItem group = new PDOutlineItem();
            group.setTitle("Group");
            outline.addLast(group);
            group.addLast(item("P2", p.get(1)));

            p.get(0).getAnnotations().add(link(dest(p.get(2))));
            p.get(0).getAnnotations().add(link(dest(p.get(1))));
            PDAnnotationLink named = new PDAnnotationLink();
            named.setRectangle(new PDRectangle(10, 10, 20, 20));
            named.setDestination(new PDNamedDestination("n2"));
            p.get(3).getAnnotations().add(named);

            PDDestinationNameTreeNode dests = new PDDestinationNameTreeNode();
            dests.setNames(Map.of("n2", dest(p.get(1)), "n4", dest(p.get(3))));
            PDDocumentNameDictionary names = new PDDocumentNameDictionary(d.getDocumentCatalog());
            names.setDests(dests);
            d.getDocumentCatalog().setNames(names);

            PDAcroForm form = new PDAcroForm(d);
            d.getDocumentCatalog().setAcroForm(form);
            for (int i : new int[]{1, 3}) {
                PDTextField f = new PDTextField(form);
                f.setPartialName("f" + (i + 1));
                PDAnnotationWidget w = f.getWidgets().get(0);
                w.setRectangle(new PDRectangle(50, 50, 100, 20));
                w.setPage(p.get(i));
                p.get(i).getAnnotations().add(w);
                form.getFields().add(f);
            }
            d.save(file.toFile());
        }
        return file;
    }

    private static PDOutlineItem item(String title, PDPage page) {
        PDOutlineItem it = new PDOutlineItem();
        it.setTitle(title);
        it.setDestination(dest(page));
        return it;
    }

    private static PDPageDestination dest(PDPage page) {
        PDPageFitDestination d = new PDPageFitDestination();
        d.setPage(page);
        return d;
    }

    private static PDAnnotationLink link(PDPageDestination d) {
        PDAnnotationLink l = new PDAnnotationLink();
        l.setRectangle(new PDRectangle(10, 10, 20, 20));
        l.setDestination(d);
        return l;
    }

    /** Outline as "Title@pageWidth{children}" strings; @- for no destination. */
    private static List<String> outline(PDDocument d, PDOutlineNode node) throws IOException {
        List<String> out = new ArrayList<>();
        for (PDOutlineItem it : node.children()) {
            PDPage target = it.findDestinationPage(d);
            String s = it.getTitle() + "@" + (target == null ? "-" : (int) target.getMediaBox().getWidth());
            List<String> kids = outline(d, it);
            out.add(kids.isEmpty() ? s : s + kids);
        }
        return out;
    }

    private static List<Integer> widths(PDDocument d) {
        List<Integer> w = new ArrayList<>();
        for (PDPage p : d.getPages()) w.add((int) p.getMediaBox().getWidth());
        return w;
    }

    /** Page objects actually present in the file (catches orphans kept alive by references). */
    private static int pageObjects(PDDocument d) {
        return d.getDocument().getObjectsByType(COSName.PAGE).size();
    }

    private static List<Integer> linkTargets(PDDocument d, PDPage page) throws IOException {
        List<Integer> out = new ArrayList<>();
        for (PDAnnotation a : page.getAnnotations()) {
            if (a instanceof PDAnnotationLink l) {
                var dest = l.getDestination();
                if (dest instanceof PDNamedDestination n) dest = d.getDocumentCatalog().findNamedDestinationPage(n);
                out.add((int) ((PDPageDestination) dest).getPage().getMediaBox().getWidth());
            }
        }
        return out;
    }

    @Test
    void deletePagePrunesEverythingPointingAtIt() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.deletePages(fixture("in.pdf"), "2", out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(List.of(100, 102, 103), widths(d));
            assertEquals(3, pageObjects(d));
            assertEquals(List.of("P1@100", "P3@102[P4@103]", "Group@-"),
                    outline(d, d.getDocumentCatalog().getDocumentOutline()));
            assertEquals(List.of(102), linkTargets(d, d.getPage(0)));
            assertEquals(List.of(), linkTargets(d, d.getPage(2)));       // named link to p2 dropped
            assertEquals(List.of("n4"), new ArrayList<>(
                    d.getDocumentCatalog().getNames().getDests().getNames().keySet()));
            PDAcroForm form = d.getDocumentCatalog().getAcroForm(null);
            assertEquals(List.of("f4"), form.getFields().stream().map(f -> f.getPartialName()).toList());
        }
    }

    @Test
    void reorderKeepsLinksAndBookmarks() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.selectPages(fixture("in.pdf"), "4,1", out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(List.of(103, 100), widths(d));
            assertEquals(2, pageObjects(d));
            assertEquals(List.of("P1@100", "P3@-[P4@103]", "Group@-"),
                    outline(d, d.getDocumentCatalog().getDocumentOutline()));
            assertEquals(List.of(), linkTargets(d, d.getPage(1)));       // both targets deleted
        }
    }

    @Test
    void reverseKeepsEverything() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.reverse(fixture("in.pdf"), out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(List.of(103, 102, 101, 100), widths(d));
            assertEquals(List.of("P1@100", "P3@102[P4@103]", "Group@-[P2@101]"),
                    outline(d, d.getDocumentCatalog().getDocumentOutline()));
            assertEquals(List.of(102, 101), linkTargets(d, d.getPage(3)));
            assertEquals(List.of(101), linkTargets(d, d.getPage(0)));     // named link still resolves
            assertEquals(2, d.getDocumentCatalog().getAcroForm(null).getFields().size());
        }
    }

    @Test
    void duplicatedPageGetsItsOwnAnnotations() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.selectPages(fixture("in.pdf"), "1,1", out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(2, pageObjects(d));
            PDPage second = d.getPage(1);
            assertEquals(d.getPage(0).getAnnotations().size(), second.getAnnotations().size());
            for (PDAnnotation a : second.getAnnotations()) {
                assertSame(second.getCOSObject(), a.getCOSObject().getCOSDictionary(COSName.P));
            }
        }
    }

    @Test
    void interleaveKeepsBookmarksOfBothFiles() throws IOException {
        Path out = tmp.resolve("out.pdf");
        Path f = fixture("f.pdf");
        PdfOps.interleave(f, f, true, out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(List.of(100, 103, 101, 102, 102, 101, 103, 100), widths(d));
            assertEquals(8, pageObjects(d));
            assertEquals(6, outline(d, d.getDocumentCatalog().getDocumentOutline()).size());
        }
    }

    @Test
    void mergeBookmarksNestFileOutlines() throws IOException {
        Path out = tmp.resolve("out.pdf");
        Path plain = tmp.resolve("plain.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage(new PDRectangle(300, 500)));
            d.save(plain.toFile());
        }
        PdfOps.merge(List.of(fixture("first.pdf"), plain), out, true);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            PDDocumentOutline o = d.getDocumentCatalog().getDocumentOutline();
            assertEquals(List.of("first@100[P1@100, P3@102[P4@103], Group@-[P2@101]]", "plain@300"), outline(d, o));
            PDOutlineItem first = o.getFirstChild();
            assertEquals(false, first.isNodeOpen());                     // file items start collapsed
            assertEquals(2, o.getOpenCount());
        }
    }

    @Test
    void mergeWithoutBookmarksKeepsSourceOutlines() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.merge(List.of(fixture("a.pdf"), fixture("b.pdf")), out, false);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(6, outline(d, d.getDocumentCatalog().getDocumentOutline()).size());
            assertNull(d.getDocumentCatalog().getDocumentOutline().getFirstChild().getCOSObject()
                    .getDictionaryObject(COSName.PREV));
        }
    }

    @Test
    void editPagesReordersRotatesAndDuplicatesInOnePass() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.editPages(fixture("in.pdf"), List.of(
                new PdfOps.PageEdit(3, 90), new PdfOps.PageEdit(0, 0), new PdfOps.PageEdit(0, -90)), out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(List.of(103, 100, 100), widths(d));
            List<Integer> rotations = new ArrayList<>();
            for (PDPage p : d.getPages()) rotations.add(p.getRotation());
            assertEquals(List.of(90, 0, 270), rotations);
            assertEquals(3, pageObjects(d));
            assertEquals(List.of("P1@100", "P3@-[P4@103]", "Group@-"),
                    outline(d, d.getDocumentCatalog().getDocumentOutline()));
        }
        assertThrows(IllegalArgumentException.class,
                () -> PdfOps.editPages(out, List.of(new PdfOps.PageEdit(9, 0)), tmp.resolve("x.pdf")));
        assertThrows(IllegalArgumentException.class, () -> new PdfOps.PageEdit(0, 45));
        assertThrows(IllegalArgumentException.class, () -> PdfOps.editPages(out, List.of(), tmp.resolve("x.pdf")));
    }

    @Test
    void deletedPagesLeaveNoOrphanObjects() throws IOException {
        Path in = tmp.resolve("actions.pdf");
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < 3; i++) d.addPage(new PDPage());
            PDPage first = d.getPage(0);
            PDActionGoTo jump = new PDActionGoTo();
            jump.setDestination(dest(d.getPage(2)));
            PDAnnotationWidget button = new PDAnnotationWidget();
            button.setRectangle(new PDRectangle(10, 10, 20, 20));
            button.setAction(jump);
            first.setAnnotations(List.of(button));
            // references nothing prunes by name: page and catalog additional actions
            COSDictionary aa = new COSDictionary();
            aa.setItem(COSName.getPDFName("O"), jump);
            first.getCOSObject().setItem(COSName.AA, aa);
            d.getDocumentCatalog().getCOSObject().setItem(COSName.AA, aa);
            d.save(in.toFile());
        }
        Path out = tmp.resolve("trimmed.pdf");
        PdfOps.deletePages(in, "3", out);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            COSDocument cos = d.getDocument();
            long pageObjects = cos.getXrefTable().keySet().stream()
                    .map(k -> cos.getObjectFromPool(k).getObject())
                    .filter(o -> o instanceof COSDictionary x && COSName.PAGE.equals(x.getCOSName(COSName.TYPE)))
                    .count();
            assertEquals(2, pageObjects);
            assertNull(d.getPage(0).getAnnotations().getFirst().getCOSObject().getDictionaryObject(COSName.A));
        }
    }
}
