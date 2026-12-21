package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

@Command(name = "merge", mixinStandardHelpOptions = true, description = "Merge PDFs in the given order.")
class MergeCommand implements Callable<Integer> {
    @Parameters(arity = "2..*", paramLabel = "INPUT", description = "Input PDFs, in order.")
    List<Path> inputs;

    @Option(names = {"-b", "--bookmarks"},
            description = "Replace bookmarks with one per input file, named after the file.")
    boolean bookmarks;

    @Mixin Output out;

    @Override
    public Integer call() throws Exception {
        PdfOps.merge(inputs, out.checked(), bookmarks);
        out.done();
        return 0;
    }
}
