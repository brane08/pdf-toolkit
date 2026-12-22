package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "interleave", mixinStandardHelpOptions = true,
        description = {"Combine single-sided scans of fronts and backs into one document.",
                "Backs are taken last-to-first unless --no-reverse."})
class InterleaveCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "FRONTS")
    Path fronts;

    @Parameters(index = "1", paramLabel = "BACKS")
    Path backs;

    @Option(names = "--no-reverse", description = "Backs are already in first-to-last order.")
    boolean noReverse;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        Path target = out.checked();
        PdfOps.interleave(fronts, backs, !noReverse, target, pw.resolve(fronts, backs));
        out.done();
        pw.note();
        return 0;
    }
}
