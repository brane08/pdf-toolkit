package com.github.brane08.pdf.core;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Path;
import java.util.List;

/** Plain-text extraction. Scanned pages have no text to extract (that would need OCR). */
public final class PdfText {

    private PdfText() {}

    /**
     * Writes the text of the pages in {@code ranges} (all if null or blank), in the order given.
     * A file that forbids copying needs its owner password.
     */
    public static void extract(Path input, String ranges, String password, Writer out) throws IOException {
        try (PDDocument doc = PdfFiles.open(input, password)) {
            if (doc.isEncrypted() && !doc.getCurrentAccessPermission().isOwnerPermission()
                    && !doc.getCurrentAccessPermission().canExtractContent()) {
                throw new PdfFiles.PasswordException(input + " forbids copying text; its owner password is required", null);
            }
            int n = doc.getNumberOfPages();
            List<Integer> pages = ranges == null || ranges.isBlank()
                    ? PageRanges.parse("1-z", n) : PageRanges.parse(ranges, n);
            PDFTextStripper stripper = new PDFTextStripper();
            for (int i : pages) {
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                stripper.writeText(doc, out);
            }
        }
    }
}
