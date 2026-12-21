package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.multipdf.Splitter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** PDF operations with no UI dependencies; used by both the CLI and the GUI. */
public final class PdfOps {

    private PdfOps() {}

    // ---- merge ---------------------------------------------------------------------------

    /** Merges {@code inputs} in order into {@code output}. */
    public static void merge(List<Path> inputs, Path output) throws IOException {
        merge(inputs, output, false);
    }

    /**
     * Merges {@code inputs} in order into {@code output}. With {@code bookmarks}, each input gets
     * a top-level bookmark named after the file, with that file's own bookmarks nested under it.
     */
    public static void merge(List<Path> inputs, Path output, boolean bookmarks) throws IOException {
        if (inputs.size() < 2) throw new IllegalArgumentException("Need at least two input PDFs");
        List<PDDocument> sources = new ArrayList<>();
        try (PDDocument dest = new PDDocument()) {
            PDFMergerUtility merger = new PDFMergerUtility();
            List<Integer> starts = new ArrayList<>();
            List<List<COSDictionary>> ownBookmarks = new ArrayList<>();
            float version = dest.getVersion();
            for (Path p : inputs) {
                PDDocument src = Loader.loadPDF(p.toFile());
                sources.add(src);
                if (sources.size() == 1) dest.setDocumentInformation(src.getDocumentInformation());
                version = Math.max(version, src.getVersion());
                starts.add(dest.getNumberOfPages());
                Set<COSDictionary> before = PageReorder.identitySet();
                before.addAll(rootBookmarks(dest));
                merger.appendDocument(dest, src);
                List<COSDictionary> added = new ArrayList<>(rootBookmarks(dest));
                added.removeIf(before::contains);
                ownBookmarks.add(added);
            }
            dest.setVersion(version);
            if (bookmarks) {
                PDDocumentOutline outline = dest.getDocumentCatalog().getDocumentOutline();
                if (outline == null) {
                    outline = new PDDocumentOutline();
                    dest.getDocumentCatalog().setDocumentOutline(outline);
                }
                List<COSDictionary> fileItems = new ArrayList<>();
                for (int i = 0; i < inputs.size(); i++) {
                    if (starts.get(i) >= dest.getNumberOfPages()) continue; // empty input
                    PDPageFitDestination target = new PDPageFitDestination();
                    target.setPage(dest.getPage(starts.get(i)));
                    PDOutlineItem item = new PDOutlineItem();
                    item.setTitle(stripPdfExtension(inputs.get(i).getFileName().toString()));
                    item.setDestination(target);
                    Outlines.setChildren(item.getCOSObject(), ownBookmarks.get(i)); // nested, collapsed
                    fileItems.add(item.getCOSObject());
                }
                Outlines.setChildren(outline.getCOSObject(), fileItems);
                Outlines.fixCounts(outline.getCOSObject(), true);
            }
            save(dest, output);
        } finally {
            for (PDDocument d : sources) d.close();
        }
    }

    private static List<COSDictionary> rootBookmarks(PDDocument doc) {
        PDDocumentOutline o = doc.getDocumentCatalog().getDocumentOutline();
        return o == null ? List.of() : Outlines.children(o.getCOSObject());
    }

    // ---- split ---------------------------------------------------------------------------

    /**
     * Splits {@code input} into chunks of {@code pagesPerFile} pages, written to {@code outDir}
     * as {@code <basename>-<n>.pdf}. Returns the written files in order.
     *
     * @throws FileAlreadyExistsException before anything is written, if a target exists and
     *         {@code overwrite} is false
     */
    public static List<Path> split(Path input, Path outDir, int pagesPerFile, boolean overwrite) throws IOException {
        if (pagesPerFile < 1) throw new IllegalArgumentException("pagesPerFile must be >= 1");
        Files.createDirectories(outDir);
        String base = stripPdfExtension(input.getFileName().toString());
        List<Path> written = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            Splitter splitter = new Splitter();
            splitter.setSplitAtPage(pagesPerFile);
            List<PDDocument> parts = splitter.split(doc);
            try {
                int width = String.valueOf(parts.size()).length();
                for (int i = 0; i < parts.size(); i++) {
                    Path out = outDir.resolve(base + "-" + String.format("%0" + width + "d", i + 1) + ".pdf");
                    if (!overwrite && Files.exists(out)) throw new FileAlreadyExistsException(out.toString());
                    written.add(out);
                }
                for (int i = 0; i < parts.size(); i++) save(parts.get(i), written.get(i));
            } finally {
                for (PDDocument part : parts) part.close();
            }
        }
        return written;
    }

    // ---- page selection ------------------------------------------------------------------

    /**
     * Writes the pages selected by {@code ranges} (see {@link PageRanges}), in that order.
     * Bookmarks, links and form fields of kept pages are preserved.
     */
    public static void selectPages(Path input, String ranges, Path output) throws IOException {
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            PageReorder.apply(doc, PageRanges.parse(ranges, doc.getNumberOfPages()));
            save(doc, output);
        }
    }

    /** Writes every page except those in {@code ranges}. */
    public static void deletePages(Path input, String ranges, Path output) throws IOException {
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            List<Integer> keep = PageRanges.complement(ranges, doc.getNumberOfPages());
            if (keep.isEmpty()) throw new IllegalArgumentException("Refusing to delete every page");
            PageReorder.apply(doc, keep);
            save(doc, output);
        }
    }

    /** Writes all pages in reverse order. */
    public static void reverse(Path input, Path output) throws IOException {
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            List<Integer> order = new ArrayList<>();
            for (int i = doc.getNumberOfPages() - 1; i >= 0; i--) order.add(i);
            PageReorder.apply(doc, order);
            save(doc, output);
        }
    }

    /**
     * Rotates pages clockwise by {@code degrees} (a multiple of 90, may be negative).
     * {@code ranges} null or blank means all pages.
     */
    public static void rotate(Path input, int degrees, String ranges, Path output) throws IOException {
        if (degrees % 90 != 0) throw new IllegalArgumentException("Rotation must be a multiple of 90");
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            int n = doc.getNumberOfPages();
            List<Integer> pages = ranges == null || ranges.isBlank()
                    ? PageRanges.parse("1-z", n) : PageRanges.parse(ranges, n);
            for (int i : new java.util.LinkedHashSet<>(pages)) {
                PDPage p = doc.getPage(i);
                p.setRotation(Math.floorMod(p.getRotation() + degrees, 360));
            }
            save(doc, output);
        }
    }

    /** One page of an edited document: a 0-based source page and extra clockwise rotation. */
    public record PageEdit(int page, int rotate) {
        public PageEdit {
            if (rotate % 90 != 0) throw new IllegalArgumentException("Rotation must be a multiple of 90");
        }
    }

    /**
     * Rebuilds the document from {@code edits} in one pass: pages in that order (repeats and
     * omissions allowed), each rotated by its extra angle. Bookmarks, links and form fields of
     * kept pages are preserved, as with {@link #selectPages}.
     */
    public static void editPages(Path input, List<PageEdit> edits, Path output) throws IOException {
        if (edits.isEmpty()) throw new IllegalArgumentException("A document needs at least one page");
        try (PDDocument doc = Loader.loadPDF(input.toFile())) {
            int n = doc.getNumberOfPages();
            List<Integer> order = new ArrayList<>();
            for (PageEdit e : edits) {
                if (e.page() < 0 || e.page() >= n) {
                    throw new IllegalArgumentException("Page " + (e.page() + 1) + " out of range 1-" + n);
                }
                order.add(e.page());
            }
            PageReorder.apply(doc, order);
            for (int i = 0; i < edits.size(); i++) {
                int extra = edits.get(i).rotate();
                if (extra == 0) continue;
                PDPage p = doc.getPage(i);
                p.setRotation(Math.floorMod(p.getRotation() + extra, 360));
            }
            save(doc, output);
        }
    }

    /**
     * Interleaves two single-sided scans: f1, b1, f2, b2, ... With {@code reverseBacks} the backs
     * file is read last-to-first (the usual result of flipping the stack). Leftover pages of the
     * longer file are appended.
     */
    public static void interleave(Path fronts, Path backs, boolean reverseBacks, Path output) throws IOException {
        try (PDDocument f = Loader.loadPDF(fronts.toFile());
             PDDocument b = Loader.loadPDF(backs.toFile())) {
            int nf = f.getNumberOfPages();
            int nb = b.getNumberOfPages();
            float version = Math.max(f.getVersion(), b.getVersion());
            new PDFMergerUtility().appendDocument(f, b); // backs now at nf..nf+nb-1
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < Math.max(nf, nb); i++) {
                if (i < nf) order.add(i);
                if (i < nb) order.add(nf + (reverseBacks ? nb - 1 - i : i));
            }
            PageReorder.apply(f, order);
            f.setVersion(version);
            save(f, output); // b must stay open until saved
        }
    }

    // ---- info ----------------------------------------------------------------------------

    /** Basic document metadata. */
    public record Info(int pages, String title, String author, String producer, boolean encrypted, float version) {}

    public static Info info(Path input) throws IOException {
        return info(input, "");
    }

    public static Info info(Path input, String password) throws IOException {
        try (PDDocument doc = Loader.loadPDF(input.toFile(), password == null ? "" : password)) {
            PDDocumentInformation di = doc.getDocumentInformation();
            return new Info(doc.getNumberOfPages(), di.getTitle(), di.getAuthor(), di.getProducer(),
                    doc.isEncrypted(), doc.getVersion());
        }
    }

    // ---- helpers -------------------------------------------------------------------------

    /**
     * Saves via a temp file in the target directory, then moves it into place, so writing over
     * the input file (or a crash mid-write) never leaves a truncated output.
     */
    static void save(PDDocument doc, Path output) throws IOException {
        Path abs = output.toAbsolutePath();
        Path dir = abs.getParent();
        Files.createDirectories(dir);
        // Not Files.createTempFile: that makes the file owner-only (0600), and the move would
        // carry that onto the output. A plain create honours the umask like any other tool.
        Path tmp = dir.resolve(".pdft-" + Long.toUnsignedString(RANDOM.nextLong(), 36) + ".pdf.tmp");
        try {
            try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(tmp, StandardOpenOption.CREATE_NEW))) {
                doc.save(os);
            }
            if (Files.exists(abs)) copyPermissions(abs, tmp); // overwriting: keep the file's mode
            Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private static void copyPermissions(Path from, Path to) {
        try {
            Files.setPosixFilePermissions(to, Files.getPosixFilePermissions(from));
        } catch (UnsupportedOperationException | IOException ignored) {
            // non-POSIX file system: defaults are fine
        }
    }

    static String stripPdfExtension(String name) {
        return name.toLowerCase().endsWith(".pdf") ? name.substring(0, name.length() - 4) : name;
    }
}
