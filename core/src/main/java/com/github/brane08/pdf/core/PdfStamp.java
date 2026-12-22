package com.github.brane08.pdf.core;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Text stamps: page numbers, labels, watermarks. Placed relative to the page as displayed. */
public final class PdfStamp {

    private PdfStamp() {}

    public enum Position {
        TOP_LEFT, TOP, TOP_RIGHT, LEFT, CENTER, RIGHT, BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT;

        /** Accepts {@code bottom-right}, {@code BOTTOM_RIGHT}, etc. */
        public static Position parse(String s) {
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown position '" + s + "'; use one of " + names());
            }
        }

        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        public static String names() {
            return String.join(", ", java.util.Arrays.stream(values()).map(Position::label).toList());
        }
    }

    /** Built-in fonts (no embedding; Latin-1 text only). */
    public enum BaseFont {
        HELVETICA(Standard14Fonts.FontName.HELVETICA), HELVETICA_BOLD(Standard14Fonts.FontName.HELVETICA_BOLD),
        TIMES(Standard14Fonts.FontName.TIMES_ROMAN), TIMES_BOLD(Standard14Fonts.FontName.TIMES_BOLD),
        COURIER(Standard14Fonts.FontName.COURIER), COURIER_BOLD(Standard14Fonts.FontName.COURIER_BOLD);

        final Standard14Fonts.FontName name;

        BaseFont(Standard14Fonts.FontName name) {
            this.name = name;
        }

        public static BaseFont parse(String s) {
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown font '" + s + "'; use helvetica, helvetica-bold, "
                        + "times, times-bold, courier, courier-bold or --font-file");
            }
        }
    }

    /** Stamp settings. Unset numeric fields ({@code NaN}) get defaults that depend on {@link #diagonal}. */
    public static final class Options {
        /** Text; {@code {n}} is the page number, {@code {total}} the last number used. */
        public String text = "{n}";
        public Position position = Position.BOTTOM;
        /** Points; NaN = 10, or fit to the page diagonal when {@link #diagonal}. */
        public float fontSize = Float.NaN;
        /** 0..1; NaN = 1, or 0.25 when {@link #diagonal}. */
        public float opacity = Float.NaN;
        /** RGB 0..1; null = black, or mid-grey when {@link #diagonal}. */
        public float[] color;
        /** Degrees counter-clockwise; ignored when {@link #diagonal}. */
        public float angle;
        /** Watermark across the page diagonal, centred. */
        public boolean diagonal;
        /** Distance from the page edge, points. */
        public float margin = 24;
        /** Pages to stamp; null/blank = all. */
        public String pages;
        /** Number shown on the first stamped page. */
        public int firstNumber = 1;
        /** Draw beneath the page content instead of on top. */
        public boolean under;
        public BaseFont font = BaseFont.HELVETICA;
        /** TrueType font to embed (needed for non-Latin text); overrides {@link #font}. */
        public Path fontFile;
        /** Owner password, for encrypted input. */
        public String password = "";
    }

    public static void stamp(Path input, Path output, Options o) throws IOException {
        if (o.text == null || o.text.isBlank()) throw new IllegalArgumentException("Stamp text is empty");
        if (!Float.isNaN(o.opacity) && (o.opacity < 0 || o.opacity > 1)) {
            throw new IllegalArgumentException("Opacity must be between 0 and 1");
        }
        if (!Float.isNaN(o.fontSize) && o.fontSize <= 0) throw new IllegalArgumentException("Font size must be positive");
        try (PDDocument doc = PdfFiles.openForChange(input, o.password)) {
            PDFont font = o.fontFile != null
                    ? loadFont(doc, o.fontFile)
                    : new PDType1Font(o.font.name);
            int n = doc.getNumberOfPages();
            List<Integer> pages = o.pages == null || o.pages.isBlank()
                    ? PageRanges.parse("1-z", n) : List.copyOf(new LinkedHashSet<>(PageRanges.parse(o.pages, n)));
            int total = o.firstNumber + pages.size() - 1;
            float opacity = Float.isNaN(o.opacity) ? (o.diagonal ? 0.25f : 1f) : o.opacity;
            float[] rgb = o.color != null ? o.color : o.diagonal ? new float[]{0.5f, 0.5f, 0.5f} : new float[]{0, 0, 0};

            for (int k = 0; k < pages.size(); k++) {
                PDPage page = doc.getPage(pages.get(k));
                String text = o.text.replace("{n}", String.valueOf(o.firstNumber + k))
                        .replace("{total}", String.valueOf(total));
                drawOn(doc, page, font, text, o, opacity, rgb);
            }
            PdfOps.save(doc, output);
        }
    }

    private static PDFont loadFont(PDDocument doc, Path file) throws IOException {
        try {
            return PDType0Font.load(doc, file.toFile());
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().contains("CFF")) {
                throw new IllegalArgumentException(file + " uses CFF outlines (as most .otf files do), "
                        + "which can't be embedded; use a TrueType .ttf font", e);
            }
            throw e;
        }
    }

    private static void drawOn(PDDocument doc, PDPage page, PDFont font, String text, Options o,
                               float opacity, float[] rgb) throws IOException {
        PDRectangle crop = page.getCropBox();
        int rot = Math.floorMod(page.getRotation(), 360);
        boolean sideways = rot == 90 || rot == 270;
        float w = sideways ? crop.getHeight() : crop.getWidth();   // as displayed
        float h = sideways ? crop.getWidth() : crop.getHeight();

        float unitWidth = width(font, text) / 1000f;                // text width at size 1
        float size = !Float.isNaN(o.fontSize) ? o.fontSize
                : o.diagonal ? 0.7f * (float) Math.hypot(w, h) / unitWidth : 10f;
        float textWidth = unitWidth * size;
        float capHeight = capHeight(font) * size;
        float angle = o.diagonal ? (float) Math.toDegrees(Math.atan2(h, w)) : o.angle;
        Position pos = o.diagonal ? Position.CENTER : o.position;

        float cx = switch (pos) {
            case TOP_LEFT, LEFT, BOTTOM_LEFT -> o.margin + textWidth / 2;
            case TOP_RIGHT, RIGHT, BOTTOM_RIGHT -> w - o.margin - textWidth / 2;
            default -> w / 2;
        };
        float cy = switch (pos) {
            case TOP_LEFT, TOP, TOP_RIGHT -> h - o.margin - capHeight / 2;
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> o.margin + capHeight / 2;
            default -> h / 2;
        };

        var mode = o.under ? PDPageContentStream.AppendMode.PREPEND : PDPageContentStream.AppendMode.APPEND;
        try (PDPageContentStream cs = new PDPageContentStream(doc, page, mode, true, true)) {
            cs.saveGraphicsState();
            if (opacity < 1) {
                PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
                gs.setNonStrokingAlphaConstant(opacity);
                cs.setGraphicsStateParameters(gs);
            }
            cs.transform(displayToPage(rot, crop));
            cs.transform(Matrix.getTranslateInstance(cx, cy));
            if (angle != 0) cs.transform(Matrix.getRotateInstance(Math.toRadians(angle), 0, 0));
            cs.setNonStrokingColor(rgb[0], rgb[1], rgb[2]);
            cs.beginText();
            cs.setFont(font, size);
            cs.newLineAtOffset(-textWidth / 2, -capHeight / 2);
            cs.showText(text);
            cs.endText();
            cs.restoreGraphicsState();
        }
    }

    /** Maps "as displayed" coordinates (origin bottom-left of the visible page) to user space. */
    static Matrix displayToPage(int rotation, PDRectangle crop) {
        float x = crop.getLowerLeftX();
        float y = crop.getLowerLeftY();
        float w = crop.getWidth();
        float h = crop.getHeight();
        return switch (rotation) {
            case 90 -> new Matrix(0, 1, -1, 0, x + w, y);
            case 180 -> new Matrix(-1, 0, 0, -1, x + w, y + h);
            case 270 -> new Matrix(0, -1, 1, 0, x, y + h);
            default -> new Matrix(1, 0, 0, 1, x, y);
        };
    }

    private static float width(PDFont font, String text) throws IOException {
        try {
            return font.getStringWidth(text);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(e.getMessage() + " (use a font file that has it)", e);
        }
    }

    private static float capHeight(PDFont font) {
        var fd = font.getFontDescriptor();
        float ch = fd == null ? 0 : fd.getCapHeight();
        return (ch > 0 ? ch : 700) / 1000f;
    }

    /** Parses {@code #rrggbb} or {@code rrggbb} into RGB 0..1. */
    public static float[] parseColor(String hex) {
        String s = hex.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (!s.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Color must be #rrggbb, got '" + hex + "'");
        int v = Integer.parseInt(s, 16);
        return new float[]{((v >> 16) & 0xff) / 255f, ((v >> 8) & 0xff) / 255f, (v & 0xff) / 255f};
    }
}
