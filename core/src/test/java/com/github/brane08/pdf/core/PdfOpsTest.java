package com.github.brane08.pdf.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfOpsTest {

    @TempDir Path tmp;

    /** Page i of a file gets width {@code base + i}, so page identity survives reordering. */
    private Path pdf(String name, int pages, int base) throws IOException {
        Path p = tmp.resolve(name);
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < pages; i++) d.addPage(new PDPage(new PDRectangle(base + i, 500)));
            d.save(p.toFile());
        }
        return p;
    }

    private Path pdf(String name, int pages) throws IOException {
        return pdf(name, pages, 100);
    }

    private static List<Integer> widths(Path p) throws IOException {
        try (PDDocument d = Loader.loadPDF(p.toFile())) {
            List<Integer> w = new ArrayList<>();
            for (PDPage page : d.getPages()) w.add((int) page.getMediaBox().getWidth());
            return w;
        }
    }

    @Test
    void splitRefusesToOverwriteBeforeWritingAnything() throws IOException {
        Path in = pdf("doc.pdf", 4);
        Path dir = Files.createDirectories(tmp.resolve("parts"));
        Path existing = Files.writeString(dir.resolve("doc-2.pdf"), "keep me");
        assertThrows(FileAlreadyExistsException.class, () -> PdfOps.split(in, dir, 2, false));
        assertEquals("keep me", Files.readString(existing));
        assertFalse(Files.exists(dir.resolve("doc-1.pdf")));

        assertEquals(2, PdfOps.split(in, dir, 2, true).size());
        try (PDDocument d = Loader.loadPDF(existing.toFile())) {
            assertEquals(2, d.getNumberOfPages());
        }
    }

    @Test
    void mergeConcatenatesPages() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.merge(List.of(pdf("a.pdf", 2, 100), pdf("b.pdf", 3, 200)), out);
        assertEquals(List.of(100, 101, 200, 201, 202), widths(out));
    }

    @Test
    void mergeRejectsSingleInput() throws IOException {
        Path a = pdf("a.pdf", 1);
        assertThrows(IllegalArgumentException.class, () -> PdfOps.merge(List.of(a), tmp.resolve("o.pdf")));
    }

    @Test
    void mergeWithBookmarksAddsOnePerFile() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.merge(List.of(pdf("first.pdf", 2, 100), pdf("second.pdf", 3, 200)), out, true);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            List<String> titles = new ArrayList<>();
            List<Integer> targets = new ArrayList<>();
            for (PDOutlineItem item : d.getDocumentCatalog().getDocumentOutline().children()) {
                titles.add(item.getTitle());
                targets.add(d.getPages().indexOf(item.findDestinationPage(d)));
            }
            assertEquals(List.of("first", "second"), titles);
            assertEquals(List.of(0, 2), targets);
        }
    }

    @Test
    void splitByChunkSize() throws IOException {
        List<Path> parts = PdfOps.split(pdf("doc.pdf", 5), tmp.resolve("parts"), 2, false);
        assertEquals(3, parts.size());
        assertEquals("doc-1.pdf", parts.get(0).getFileName().toString());
        assertEquals(2, PdfOps.info(parts.get(0)).pages());
        assertEquals(1, PdfOps.info(parts.get(2)).pages());
    }

    @Test
    void selectPagesKeepsRequestedOrder() throws IOException {
        Path out = tmp.resolve("sel.pdf");
        PdfOps.selectPages(pdf("d.pdf", 5), "z,1-2,2", out);
        assertEquals(List.of(104, 100, 101, 101), widths(out));
    }

    @Test
    void selectPagesKeepsInheritedResources() throws IOException {
        Path src = tmp.resolve("inh.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.addPage(new PDPage());
            PDResources shared = new PDResources();
            shared.getCOSObject().setString("Marker", "x");
            d.getPages().getCOSObject().setItem(org.apache.pdfbox.cos.COSName.RESOURCES, shared);
            d.save(src.toFile());
        }
        Path out = tmp.resolve("inh-out.pdf");
        PdfOps.selectPages(src, "2,1", out); // forces the page tree to be rebuilt
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            for (PDPage page : d.getPages()) {
                assertNotNull(page.getResources());
                assertEquals("x", page.getResources().getCOSObject().getString("Marker"));
            }
        }
    }

    @Test
    void deletePages() throws IOException {
        Path out = tmp.resolve("del.pdf");
        PdfOps.deletePages(pdf("d.pdf", 5), "2,4", out);
        assertEquals(List.of(100, 102, 104), widths(out));
        assertThrows(IllegalArgumentException.class, () -> PdfOps.deletePages(out, "1-z", tmp.resolve("x.pdf")));
    }

    @Test
    void reverse() throws IOException {
        Path out = tmp.resolve("rev.pdf");
        PdfOps.reverse(pdf("d.pdf", 3), out);
        assertEquals(List.of(102, 101, 100), widths(out));
    }

    @Test
    void rotateSelectedPagesInPlace() throws IOException {
        Path f = pdf("d.pdf", 3);
        PdfOps.rotate(f, 90, "1,3", f);
        PdfOps.rotate(f, -180, "3", f);
        try (PDDocument d = Loader.loadPDF(f.toFile())) {
            assertEquals(90, d.getPage(0).getRotation());
            assertEquals(0, d.getPage(1).getRotation());
            assertEquals(270, d.getPage(2).getRotation());
        }
        assertThrows(IllegalArgumentException.class, () -> PdfOps.rotate(f, 45, null, f));
    }

    @Test
    void interleaveReversesBacksAndAppendsLeftovers() throws IOException {
        Path out = tmp.resolve("dup.pdf");
        // fronts 100,101,102 ; backs scanned last-first: 202,201,200 ; plus no leftovers
        PdfOps.interleave(pdf("f.pdf", 3, 100), pdf("b.pdf", 3, 200), true, out);
        assertEquals(List.of(100, 202, 101, 201, 102, 200), widths(out));

        PdfOps.interleave(pdf("f2.pdf", 3, 100), pdf("b2.pdf", 1, 200), false, out);
        assertEquals(List.of(100, 200, 101, 102), widths(out));
    }

    @Test
    void outputPermissionsFollowUmaskAndOverwriteKeepsMode() throws IOException {
        Path in = pdf("d.pdf", 2);
        Path out = tmp.resolve("rev.pdf");
        PdfOps.reverse(in, out);
        var created = java.nio.file.Files.getPosixFilePermissions(out);
        assertTrue(created.contains(java.nio.file.attribute.PosixFilePermission.OWNER_READ));
        assertEquals(java.nio.file.Files.getPosixFilePermissions(in), created, "same mode as any new file");

        var custom = java.nio.file.attribute.PosixFilePermissions.fromString("rw-rw----");
        java.nio.file.Files.setPosixFilePermissions(out, custom);
        PdfOps.reverse(in, out);
        assertEquals(custom, java.nio.file.Files.getPosixFilePermissions(out));
        try (var files = java.nio.file.Files.list(tmp)) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().startsWith(".pdft-")), "no temp files left");
        }
    }
}
