package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "split", mixinStandardHelpOptions = true, description = "Split a PDF into chunks of N pages.")
class SplitCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-n", "--pages"}, defaultValue = "1", description = "Pages per output file (default: ${DEFAULT-VALUE}).")
    int pages;

    @Option(names = {"-d", "--dir"}, defaultValue = ".", description = "Output directory (default: ${DEFAULT-VALUE}).")
    Path dir;

    @Option(names = {"-f", "--force"}, description = "Overwrite existing output files.")
    boolean force;

    @Override
    public Integer call() throws Exception {
        try {
            for (Path p : PdfOps.split(input, dir, pages, force)) System.out.println(p);
        } catch (FileAlreadyExistsException e) {
            throw new FileAlreadyExistsException(e.getFile() + " (use --force to overwrite)");
        }
        return 0;
    }
}
