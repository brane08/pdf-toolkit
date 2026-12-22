package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOverlay;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "overlay", mixinStandardHelpOptions = true,
        description = {"Put a page of another PDF behind (default) or over each page,",
                "e.g. a letterhead or form template."},
        footer = {"", "Examples:",
                "  pdft overlay letter.pdf letterhead.pdf -o out.pdf",
                "  pdft overlay letter.pdf continuation.pdf --first letterhead.pdf -o out.pdf"})
class OverlayCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Parameters(index = "1", paramLabel = "OVERLAY", description = "PDF whose first page is overlaid.")
    Path overlay;

    @Option(names = "--first", paramLabel = "PDF", description = "Use this PDF's first page on page 1 instead.")
    Path first;

    @Option(names = "--on-top", description = "Draw over the page content instead of behind it.")
    boolean onTop;

    @Option(names = {"-p", "--pages"}, paramLabel = "RANGES", description = "Pages to overlay; default all.")
    String pages;

    @Option(names = "--cycle", description = "Use overlay page i on page i, repeating the overlay's pages.")
    boolean cycle;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        PdfOverlay.Options o = new PdfOverlay.Options();
        o.overlay = overlay;
        o.firstPage = first;
        o.onTop = onTop;
        o.pages = pages;
        o.cycle = cycle;
        Path target = out.checked();
        o.password = pw.resolve(input, overlay, first);
        PdfOverlay.overlay(input, target, o);
        out.done();
        pw.note();
        return 0;
    }
}
