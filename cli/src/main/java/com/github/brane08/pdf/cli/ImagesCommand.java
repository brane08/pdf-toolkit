package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfImages;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

@Command(name = "img2pdf", mixinStandardHelpOptions = true,
        description = {"Make a PDF from images (JPEG, PNG, TIFF, BMP, GIF), one page each.",
                "JPEGs are embedded without recompression and follow their EXIF orientation."},
        footer = {"", "Examples:",
                "  pdft img2pdf scan1.jpg scan2.jpg -o scans.pdf",
                "  pdft img2pdf *.png --page-size a4 --margin 36 -o album.pdf"})
class ImagesCommand implements Callable<Integer> {
    @Parameters(arity = "1..*", paramLabel = "IMAGE", description = "Images, in order.")
    List<Path> images;

    @Option(names = "--page-size", defaultValue = "fit", paramLabel = "SIZE",
            description = "fit (page matches image), a4 or letter (default: ${DEFAULT-VALUE}).")
    String pageSize;

    @Option(names = "--margin", defaultValue = "0", paramLabel = "PT", description = "Border in points (default: ${DEFAULT-VALUE}).")
    float margin;

    @Option(names = "--dpi", paramLabel = "DPI", description = "Image resolution for 'fit'; default: from the file, else 96.")
    Float dpi;

    @Mixin Output out;

    @Override
    public Integer call() throws Exception {
        PdfImages.Options o = new PdfImages.Options();
        o.pageSize = PdfImages.PageSize.parse(pageSize);
        o.margin = margin;
        if (dpi != null) o.dpi = dpi;
        PdfImages.toPdf(images, out.checked(), o);
        out.done();
        return 0;
    }
}
