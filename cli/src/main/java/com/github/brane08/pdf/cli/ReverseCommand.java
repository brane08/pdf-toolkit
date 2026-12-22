package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "reverse", mixinStandardHelpOptions = true, description = "Reverse page order.")
class ReverseCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        Path target = out.checked();
        PdfOps.reverse(input, target, pw.resolve(input));
        out.done();
        pw.note();
        return 0;
    }
}
