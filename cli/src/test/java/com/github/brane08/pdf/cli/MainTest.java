package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Argument parsing and exit codes; the operations themselves are tested in core. */
class MainTest {

    @TempDir Path tmp;

    private String pdf(String name, int pages) throws IOException {
        Path p = tmp.resolve(name);
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < pages; i++) d.addPage(new PDPage());
            d.save(p.toFile());
        }
        return p.toString();
    }

    private String out(String name) {
        return tmp.resolve(name).toString();
    }

    private int pages(String file) throws IOException {
        return PdfOps.info(Path.of(file)).pages();
    }

    @Test
    void rangeStartingWithDashIsPositional() throws IOException {
        String in = pdf("in.pdf", 5);
        assertEquals(0, Main.run("pages", in, "-3", "-o", out("o.pdf")));
        assertEquals(3, pages(out("o.pdf")));
        assertEquals(0, Main.run("pages", in, "-2,z", "-o", out("o2.pdf")));
        assertEquals(3, pages(out("o2.pdf")));
        assertEquals(0, Main.run("rotate", in, "-p", "-2", "-a", "-90", "-o", out("r.pdf")));
        assertEquals(0, Main.run("rotate", in, "-p", "-2,z", "-o", out("r2.pdf")));
    }

    @Test
    void refusesToOverwriteWithoutForce() throws IOException {
        String in = pdf("in.pdf", 3);
        assertEquals(1, Main.run("reverse", in, "-o", in));
        assertEquals(0, Main.run("reverse", in, "-o", in, "-f"));
    }

    @Test
    void encryptThenDecrypt() throws IOException {
        String in = pdf("in.pdf", 2);
        assertEquals(0, Main.run("encrypt", in, "-O", "own", "-U", "usr", "--no-copy", "-o", out("e.pdf")));
        assertEquals(1, Main.run("info", out("e.pdf")));
        assertEquals(0, Main.run("info", "-P", "usr", out("e.pdf")));
        assertEquals(1, Main.run("decrypt", out("e.pdf"), "-P", "usr", "-o", out("d.pdf")));
        assertEquals(0, Main.run("decrypt", out("e.pdf"), "-P", "own", "-o", out("d.pdf")));
        assertFalse(PdfOps.info(Path.of(out("d.pdf"))).encrypted());
        assertTrue(PdfOps.info(Path.of(out("e.pdf")), "usr").encrypted());
    }

    @Test
    void restrictedInputNeedsOwnerPassword() throws IOException {
        String in = pdf("in.pdf", 2);
        assertEquals(0, Main.run("encrypt", in, "-O", "own", "--no-modify", "-o", out("e.pdf")));
        assertEquals(1, Main.run("reverse", out("e.pdf"), "-o", out("r.pdf")));
        assertEquals(1, Main.run("merge", in, out("e.pdf"), "-o", out("m.pdf")));
        assertEquals(0, Main.run("merge", in, out("e.pdf"), "-P", "own", "-o", out("m.pdf")));
        assertEquals(4, pages(out("m.pdf")));
        assertFalse(PdfOps.info(Path.of(out("m.pdf"))).encrypted());
    }

    @Test
    void mistypedOptionIsNotTakenForAFile() throws IOException {
        String in = pdf("in.pdf", 1);
        assertEquals(2, Main.run("merge", in, in, "--bokmarks", "-o", out("m.pdf")));
        assertEquals(2, Main.run("img2pdf", "--margn", "3", "-o", out("m.pdf")));
    }

    @Test
    void splitModesAreExclusive() throws IOException {
        String in = pdf("in.pdf", 5);
        assertEquals(0, Main.run("split", in, "--at", "-2,3-", "-d", out("at")));
        assertEquals(2, pages(out("at/in-1.pdf")));
        assertEquals(2, Main.run("split", in, "--at", "1", "-n", "2", "-d", out("x")));
    }

    @Test
    void textGoesToAFileAndVersionComesFromThePom() throws IOException {
        String in = pdf("in.pdf", 1);
        assertEquals(0, Main.run("text", in, "-o", out("t.txt")));
        assertEquals(1, Main.run("text", in, "-o", out("t.txt")));
        var version = Main.commandLine().getSubcommands().get("merge").getParent().getCommandSpec().version();
        assertTrue(version[0].matches("pdft \\d+\\.\\d+.*"), version[0]);
    }

    @Test
    void usageErrorsExitWith2() throws IOException {
        String in = pdf("in.pdf", 1);
        assertEquals(2, Main.run("merge", in, "-o", out("m.pdf")));   // needs 2 inputs
        assertEquals(2, Main.run("encrypt", in, "-o", out("e.pdf"))); // owner password required
        assertEquals(1, Main.run("pages", in, "4", "-o", out("p.pdf")));
        assertEquals(2, Main.run("reverse", in, "--bogus", "-o", out("r.pdf"))); // still rejected
    }

    @Test
    void interleaveAndBookmarkedMerge() throws IOException {
        String f = pdf("f.pdf", 2);
        String b = pdf("b.pdf", 2);
        assertEquals(0, Main.run("interleave", f, b, "-o", out("i.pdf")));
        assertEquals(4, pages(out("i.pdf")));
        assertEquals(0, Main.run("merge", "-b", f, b, "-o", out("m.pdf")));
    }

    @Test
    void metaShowEditStrip() throws IOException {
        String in = pdf("in.pdf", 1);
        assertEquals(0, Main.run("meta", in));
        assertEquals(2, Main.run("meta", in, "-o", out("m.pdf")));            // -o without edits
        assertEquals(2, Main.run("meta", in, "--title", "T"));                // edits without -o
        assertEquals(0, Main.run("meta", in, "--title", "T", "--set", "Project=x", "-o", out("m.pdf")));
        var info = com.github.brane08.pdf.core.PdfMeta.read(Path.of(out("m.pdf")), "").info();
        assertEquals("T", info.get("Title"));
        assertEquals("x", info.get("Project"));
        assertEquals(0, Main.run("meta", out("m.pdf"), "--strip", "-o", out("m.pdf"), "-f"));
        assertTrue(com.github.brane08.pdf.core.PdfMeta.read(Path.of(out("m.pdf")), "").info().isEmpty());
    }

    @Test
    void stampAndOverlay() throws IOException {
        String in = pdf("in.pdf", 3);
        assertEquals(0, Main.run("stamp", in, "-o", out("s.pdf")));
        assertEquals(0, Main.run("stamp", in, "-t", "CONFIDENTIAL", "--diagonal", "-o", out("w.pdf")));
        assertEquals(0, Main.run("stamp", in, "-t", "Page {n} of {total}", "-p", "2-", "--position", "top-right",
                "--color", "#c00000", "-o", out("n.pdf")));
        assertEquals(1, Main.run("stamp", in, "--position", "middle", "-o", out("x.pdf")));
        assertEquals(1, Main.run("stamp", in, "--color", "red", "-o", out("x.pdf")));
        assertEquals(0, Main.run("overlay", in, out("w.pdf"), "--first", out("n.pdf"), "-o", out("o.pdf")));
        assertEquals(1, Main.run("overlay", in, out("w.pdf"), "--cycle", "-p", "1", "-o", out("x.pdf")));
        assertEquals(3, pages(out("o.pdf")));
    }
}
