package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "rotate", mixinStandardHelpOptions = true, description = "Rotate pages clockwise.")
class RotateCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-a", "--angle"}, defaultValue = "90",
            description = "Degrees clockwise, multiple of 90; negative = counter-clockwise (default: ${DEFAULT-VALUE}).")
    int angle;

    @Option(names = {"-p", "--pages"}, paramLabel = "RANGES",
            description = "Pages to rotate (see 'pdft pages --help'); default all.")
    String ranges;

    @Mixin Output out;

    @Mixin InputPassword pw;

    @Override
    public Integer call() throws Exception {
        Path target = out.checked();
        PdfOps.rotate(input, angle, ranges, target, pw.resolve(input));
        out.done();
        pw.note();
        return 0;
    }
}
