package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "pages", mixinStandardHelpOptions = true,
        description = "Keep (or with --delete, drop) the given pages.",
        footer = {"", "RANGES: comma-separated 1-based items, kept in the order given:",
                "  7  1-3  5-1 (backwards)  10- (to end)  -3 (from start)  z (last)  odd  even",
                "Examples:  pdft pages in.pdf 1-3,z -o out.pdf",
                "           pdft pages in.pdf 2,4 --delete -o out.pdf"})
class PagesCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Parameters(index = "1", paramLabel = "RANGES")
    String ranges;

    @Option(names = {"-x", "--delete"}, description = "Drop the given pages instead of keeping them.")
    boolean delete;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        Path target = out.checked();
        String password = pw.resolve(input);
        if (delete) PdfOps.deletePages(input, ranges, target, password);
        else PdfOps.selectPages(input, ranges, target, password);
        out.done();
        pw.note();
        return 0;
    }
}
