package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfSecurity;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "decrypt", mixinStandardHelpOptions = true,
        description = "Remove password protection (needs the owner password).")
class DecryptCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-P", "--password"}, paramLabel = "PW",
            description = "Owner password (default: empty). '-' to prompt.")
    String password = "";

    @Mixin Output out;

    @Override
    public Integer call() throws Exception {
        Path target = out.checked();
        PdfSecurity.decrypt(input, target, Passwords.resolve(password, "Owner password", false));
        out.done();
        return 0;
    }
}
