package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfStamp;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.Callable;

@Command(name = "stamp", mixinStandardHelpOptions = true,
        description = {"Add page numbers, a label or a watermark to pages.",
                "Placement follows the page as displayed, including rotated pages."},
        footer = {"", "Examples:",
                "  pdft stamp in.pdf -o out.pdf                     # page numbers",
                "  pdft stamp in.pdf -t 'Page {n} of {total}' -p 2- -o out.pdf",
                "  pdft stamp in.pdf -t CONFIDENTIAL --diagonal -o out.pdf",
                "  pdft stamp in.pdf -t DRAFT --position top-right --color '#c00000' -o out.pdf"})
class StampCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-t", "--text"}, defaultValue = "{n}", paramLabel = "TEXT",
            description = "Text; {n} = page number, {total} = last number (default: ${DEFAULT-VALUE}).")
    String text;

    @Option(names = "--position", defaultValue = "bottom", paramLabel = "POS", completionCandidates = Positions.class,
            description = "One of: ${COMPLETION-CANDIDATES} (default: ${DEFAULT-VALUE}).")
    String position;

    @Option(names = {"-s", "--size"}, paramLabel = "PT", description = "Font size (default 10; watermark: fit page).")
    Float size;

    @Option(names = "--opacity", paramLabel = "0-1", description = "Default 1; watermark 0.25.")
    Float opacity;

    @Option(names = "--color", paramLabel = "#RRGGBB", description = "Default black; watermark grey.")
    String color;

    @Option(names = "--angle", paramLabel = "DEG", defaultValue = "0", description = "Counter-clockwise rotation.")
    float angle;

    @Option(names = "--diagonal", description = "Watermark: large, centred, along the page diagonal.")
    boolean diagonal;

    @Option(names = "--margin", paramLabel = "PT", defaultValue = "24", description = "Distance from the edge (default: ${DEFAULT-VALUE}).")
    float margin;

    @Option(names = {"-p", "--pages"}, paramLabel = "RANGES", description = "Pages to stamp; default all.")
    String pages;

    @Option(names = "--first-number", paramLabel = "N", defaultValue = "1", description = "{n} on the first stamped page (default: ${DEFAULT-VALUE}).")
    int firstNumber;

    @Option(names = "--under", description = "Draw beneath the page content.")
    boolean under;

    @Option(names = "--font", defaultValue = "helvetica", paramLabel = "NAME",
            description = "helvetica, helvetica-bold, times, times-bold, courier, courier-bold (default: ${DEFAULT-VALUE}).")
    String font;

    @Option(names = "--font-file", paramLabel = "TTF",
            description = "Embed this TrueType font, for non-Latin text (CFF-based .otf won't work).")
    Path fontFile;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        PdfStamp.Options o = new PdfStamp.Options();
        o.text = text;
        o.position = PdfStamp.Position.parse(position);
        if (size != null) o.fontSize = size;
        if (opacity != null) o.opacity = opacity;
        if (color != null) o.color = PdfStamp.parseColor(color);
        o.angle = angle;
        o.diagonal = diagonal;
        o.margin = margin;
        o.pages = pages;
        o.firstNumber = firstNumber;
        o.under = under;
        o.font = PdfStamp.BaseFont.parse(font);
        o.fontFile = fontFile;
        Path target = out.checked();
        o.password = pw.resolve(input);
        PdfStamp.stamp(input, target, o);
        out.done();
        pw.note();
        return 0;
    }

    static class Positions implements Iterable<String> {
        @Override
        public Iterator<String> iterator() {
            return Arrays.stream(PdfStamp.Position.values()).map(PdfStamp.Position::label).iterator();
        }
    }
}
