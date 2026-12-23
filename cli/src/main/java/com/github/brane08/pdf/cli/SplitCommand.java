package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfFiles;
import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

@Command(name = "split", mixinStandardHelpOptions = true,
        description = {"Split a PDF into several files: every N pages (default 1), at given ranges,",
                "or at its top-level bookmarks. Bookmarks, links and form fields go with their pages."},
        footer = {"", "Examples:",
                "  pdft split in.pdf -n 2 -d parts",
                "  pdft split in.pdf --at 1-3,4-9,10-",
                "  pdft split book.pdf --by-bookmark -d chapters"})
class SplitCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    static class Mode {
        @Option(names = {"-n", "--pages"}, paramLabel = "N", description = "Pages per output file.")
        Integer pages;

        @Option(names = "--at", paramLabel = "RANGES", description = "One file per comma-separated item.")
        String at;

        @Option(names = "--by-bookmark", description = "One file per top-level bookmark, named after it.")
        boolean byBookmark;
    }

    @ArgGroup(exclusive = true, multiplicity = "0..1")
    Mode mode;

    @Option(names = {"-d", "--dir"}, defaultValue = ".", description = "Output directory (default: ${DEFAULT-VALUE}).")
    Path dir;

    @Option(names = {"-f", "--force"}, description = "Overwrite existing output files.")
    boolean force;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        String password = pw.resolve(input);
        boolean attachments = PdfFiles.hasAttachments(input, password);
        try {
            List<Path> written;
            if (mode != null && mode.at != null) written = PdfOps.splitAt(input, dir, mode.at, force, password);
            else if (mode != null && mode.byBookmark) written = PdfOps.splitByBookmarks(input, dir, force, password);
            else written = PdfOps.split(input, dir, mode == null ? 1 : mode.pages, force, password);
            written.forEach(System.out::println);
        } catch (FileAlreadyExistsException e) {
            throw new FileAlreadyExistsException(e.getFile() + " (use --force to overwrite)");
        }
        if (attachments) System.err.println("note: the file's attachments are not included in the parts");
        pw.note();
        return 0;
    }
}
