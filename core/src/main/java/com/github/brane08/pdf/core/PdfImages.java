package com.github.brane08.pdf.core;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.CCITTFactory;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.util.Matrix;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Turns images (scans, photos) into a PDF, one page per image. */
public final class PdfImages {

    private PdfImages() {}

    public enum PageSize {
        /** Each page takes the size of its image at the image's resolution. */
        FIT(null), A4(PDRectangle.A4), LETTER(PDRectangle.LETTER);

        final PDRectangle box;

        PageSize(PDRectangle box) {
            this.box = box;
        }

        public static PageSize parse(String s) {
            try {
                return valueOf(s.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown page size '" + s + "'; use fit, a4 or letter");
            }
        }
    }

    public static final class Options {
        public PageSize pageSize = PageSize.FIT;
        /** White border around the image, in points. */
        public float margin = 0;
        /** Image resolution for {@link PageSize#FIT}; NaN = what the file says, else 96. */
        public float dpi = Float.NaN;
    }

    private static final float MAX_PAGE = 14_400; // PDF's page size limit, in points

    /**
     * Writes {@code images} (JPEG, PNG, TIFF, BMP, GIF) to {@code output}. JPEG data is embedded
     * as it is, without recompression, and its EXIF orientation is honoured; every frame of a
     * multi-page TIFF becomes a page.
     */
    public static void toPdf(List<Path> images, Path output, Options o) throws IOException {
        if (images.isEmpty()) throw new IllegalArgumentException("No images given");
        if (o.margin < 0) throw new IllegalArgumentException("Margin can't be negative");
        if (!Float.isNaN(o.dpi) && o.dpi <= 0) throw new IllegalArgumentException("DPI must be positive");
        try (PDDocument doc = new PDDocument()) {
            for (Path file : images) add(doc, file, o);
            PdfOps.save(doc, output);
        }
    }

    private static void add(PDDocument doc, Path file, Options o) throws IOException {
        byte[] data = Files.readAllBytes(file);
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IllegalArgumentException(file + " is not a supported image");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (format.equals("jpeg")) {
                    place(doc, JPEGFactory.createFromByteArray(doc, data), dpi(reader, 0), orientation(data), o);
                    return;
                }
                int frames = format.startsWith("tif") ? reader.getNumImages(true) : 1;
                for (int i = 0; i < frames; i++) {
                    BufferedImage image = reader.read(i);
                    PDImageXObject x = isBlackAndWhite(image)
                            ? CCITTFactory.createFromImage(doc, image)
                            : LosslessFactory.createFromImage(doc, withoutBitmapPalette(image));
                    place(doc, x, dpi(reader, i), 1, o);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IOException(file + ": " + e.getMessage(), e);
        }
    }

    private static void place(PDDocument doc, PDImageXObject image, Dpi fileDpi, int orientation, Options o)
            throws IOException {
        boolean sideways = orientation >= 5;
        Dpi dpi = fileDpi != null ? fileDpi : new Dpi(96, 96);
        if (!Float.isNaN(o.dpi)) dpi = new Dpi(o.dpi, o.dpi * dpi.y() / dpi.x()); // pixels keep their shape
        float storedW = image.getWidth() * 72 / dpi.x();
        float storedH = image.getHeight() * 72 / dpi.y();
        float natW = sideways ? storedH : storedW; // natural size as displayed, in points
        float natH = sideways ? storedW : storedH;

        float w, h, pageW, pageH;
        if (o.pageSize == PageSize.FIT) {
            float shrink = Math.min(1, (MAX_PAGE - 2 * o.margin) / Math.max(natW, natH));
            w = natW * shrink;
            h = natH * shrink;
            pageW = w + 2 * o.margin;
            pageH = h + 2 * o.margin;
        } else {
            boolean landscape = natW > natH;
            pageW = landscape ? o.pageSize.box.getHeight() : o.pageSize.box.getWidth();
            pageH = landscape ? o.pageSize.box.getWidth() : o.pageSize.box.getHeight();
            float scale = Math.min((pageW - 2 * o.margin) / natW, (pageH - 2 * o.margin) / natH);
            if (scale <= 0) throw new IllegalArgumentException("Margin leaves no room for the image");
            w = natW * scale;
            h = natH * scale;
        }
        PDPage page = new PDPage(new PDRectangle(pageW, pageH));
        doc.addPage(page);
        float x = (pageW - w) / 2;
        float y = (pageH - h) / 2;
        // maps the image's unit square onto the w x h box, applying the EXIF orientation
        Matrix m = switch (orientation) {
            case 2 -> new Matrix(-w, 0, 0, h, x + w, y);
            case 3 -> new Matrix(-w, 0, 0, -h, x + w, y + h);
            case 4 -> new Matrix(w, 0, 0, -h, x, y + h);
            case 5 -> new Matrix(0, -h, -w, 0, x + w, y + h);
            case 6 -> new Matrix(0, -h, w, 0, x, y + h);
            case 7 -> new Matrix(0, h, w, 0, x, y);
            case 8 -> new Matrix(0, h, -w, 0, x + w, y);
            default -> new Matrix(w, 0, 0, h, x, y);
        };
        try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
            content.drawImage(image, m);
        }
    }

    /** True for 1-bit black and white, the only thing CCITT compression can represent. */
    private static boolean isBlackAndWhite(BufferedImage image) {
        if (!(image.getColorModel() instanceof IndexColorModel palette)
                || palette.getPixelSize() != 1 || palette.getMapSize() != 2) return false;
        int a = palette.getRGB(0);
        int b = palette.getRGB(1);
        return Math.min(a, b) == 0xFF000000 && Math.max(a, b) == 0xFFFFFFFF;
    }

    /** PDFBox encodes any 1-bit image as black and white, ignoring its palette; full colour avoids that. */
    private static BufferedImage withoutBitmapPalette(BufferedImage image) {
        if (image.getColorModel().getPixelSize() != 1) return image;
        boolean alpha = image.getColorModel().hasAlpha();
        BufferedImage full = new BufferedImage(image.getWidth(), image.getHeight(),
                alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) full.setRGB(x, y, image.getRGB(x, y));
        }
        return full;
    }

    /** Pixels per inch along the stored image's rows and columns; fax scans differ in the two. */
    private record Dpi(float x, float y) {}

    /** The resolution recorded in the file, or null if it has none. */
    private static Dpi dpi(ImageReader reader, int frame) {
        try {
            IIOMetadata meta = reader.getImageMetadata(frame);
            if (meta == null || !meta.isStandardMetadataFormatSupported()) return null;
            Element tree = (Element) meta.getAsTree("javax_imageio_1.0");
            float x = dpi(tree, "HorizontalPixelSize");
            float y = dpi(tree, "VerticalPixelSize");
            if (x < 1) return null;
            // an implausible ratio means damaged metadata, not a real scan
            return y < 1 || Math.max(x / y, y / x) > 4 ? new Dpi(x, x) : new Dpi(x, y);
        } catch (IOException | RuntimeException e) {
            return null; // damaged metadata is no reason to refuse the picture
        }
    }

    private static float dpi(Element tree, String pixelSize) {
        NodeList nodes = tree.getElementsByTagName(pixelSize);
        if (nodes.getLength() == 0) return 0;
        float mm = Float.parseFloat(((Element) nodes.item(0)).getAttribute("value"));
        return mm > 0 ? Math.round(25.4f / mm) : 0;
    }

    /** The EXIF orientation tag (1-8) of a JPEG, or 1. */
    static int orientation(byte[] jpeg) {
        try {
            ByteBuffer b = ByteBuffer.wrap(jpeg);
            int at = 2; // after the start-of-image marker
            while (at + 4 <= jpeg.length && jpeg[at] == (byte) 0xFF) {
                int marker = jpeg[at + 1] & 0xFF;
                if (marker == 0xDA) break; // image data starts
                int length = b.getShort(at + 2) & 0xFFFF;
                if (marker == 0xE1 && length >= 16 && b.getInt(at + 4) == 0x45786966) { // "Exif"
                    int tiff = at + 10;
                    ByteBuffer t = ByteBuffer.wrap(jpeg).order(
                            jpeg[tiff] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                    int ifd = tiff + t.getInt(tiff + 4);
                    int entries = t.getShort(ifd) & 0xFFFF;
                    for (int i = 0; i < entries; i++) {
                        int entry = ifd + 2 + 12 * i;
                        if ((t.getShort(entry) & 0xFFFF) == 0x0112) {
                            int value = t.getShort(entry + 8) & 0xFFFF;
                            return value >= 1 && value <= 8 ? value : 1;
                        }
                    }
                }
                at += 2 + length;
            }
        } catch (IndexOutOfBoundsException e) {
            // truncated or nonsensical EXIF block
        }
        return 1;
    }
}
