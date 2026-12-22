package com.github.brane08.pdf.ui.pages;

import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Renders page thumbnails of one open document on a single background thread (PDFBox
 * documents are not thread-safe) and caches them. Results are delivered on the FX thread.
 */
final class Thumbnails implements Closeable {

    /** Longest side of a rendered thumbnail, in pixels; the view scales down from this. */
    static final int MAX_PX = 300;
    private static final int CACHE_SIZE = 200;

    private final PDDocument doc;
    private final PDFRenderer renderer;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "thumbnails");
        t.setDaemon(true);
        return t;
    });
    /** Most recently used thumbnails; a long document must not keep every page in memory. */
    private final Map<Integer, Image> cache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Image> eldest) {
            return size() > CACHE_SIZE;
        }
    });
    private final double[] aspects;
    private volatile boolean closed;

    Thumbnails(File file) throws IOException {
        doc = Loader.loadPDF(file);
        renderer = new PDFRenderer(doc);
        // read everything the FX thread needs now, before the worker starts touching the document
        aspects = new double[doc.getNumberOfPages()];
        for (int i = 0; i < aspects.length; i++) aspects[i] = displayAspect(doc.getPage(i));
    }

    int pageCount() {
        return aspects.length;
    }

    /** Page size as displayed (rotation applied), for placeholders before the image exists. */
    double aspect(int page) {
        return aspects[page];
    }

    private static double displayAspect(PDPage p) {
        PDRectangle box = p.getCropBox();
        boolean sideways = Math.floorMod(p.getRotation(), 180) == 90;
        return sideways ? box.getHeight() / box.getWidth() : box.getWidth() / box.getHeight();
    }

    /**
     * Calls {@code done} on the FX thread with the thumbnail of source page {@code page}.
     * {@code wanted} is checked when the page's turn comes, so pages scrolled past are skipped.
     */
    void request(int page, BooleanSupplier wanted, Consumer<Image> done) {
        Image cached = cache.get(page);
        if (cached != null) {
            done.accept(cached);
            return;
        }
        worker.submit(() -> {
            if (closed || !wanted.getAsBoolean()) return;
            Image img = cache.get(page);
            if (img == null) {
                img = render(page);
                if (img == null) return;
                cache.put(page, img);
            }
            Image result = img;
            Platform.runLater(() -> { if (!closed && wanted.getAsBoolean()) done.accept(result); });
        });
    }

    private Image render(int page) {
        try {
            PDPage p = doc.getPage(page);
            PDRectangle box = p.getCropBox();
            float scale = MAX_PX / Math.max(box.getWidth(), box.getHeight());
            BufferedImage bi = renderer.renderImage(page, scale, ImageType.RGB);
            int w = bi.getWidth();
            int h = bi.getHeight();
            int[] argb = bi.getRGB(0, 0, w, h, null, 0, w);
            WritableImage img = new WritableImage(w, h);
            img.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), argb, 0, w);
            return img;
        } catch (Exception | Error e) {
            return null; // broken page: the tile keeps its placeholder
        }
    }

    @Override
    public void close() throws IOException {
        closed = true;
        // close on the worker, after any render in progress; queued renders return early
        worker.execute(() -> {
            try {
                doc.close();
            } catch (IOException ignored) {
                // read-only document: nothing to lose
            }
        });
        worker.shutdown();
        try {
            worker.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
