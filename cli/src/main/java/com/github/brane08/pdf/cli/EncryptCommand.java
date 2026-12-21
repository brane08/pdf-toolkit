package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfSecurity;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "encrypt", mixinStandardHelpOptions = true,
        description = {"Password-protect a PDF (AES-256).",
                "Pass '-' as a password to be prompted (or to read it from stdin), keeping it out of shell history."})
class EncryptCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-O", "--owner-password"}, required = true, paramLabel = "PW",
            description = "Full-access password; needed to decrypt later. '-' to prompt.")
    String owner;

    @Option(names = {"-U", "--user-password"}, paramLabel = "PW",
            description = "Password to open the file; omit to allow opening without one. '-' to prompt.")
    String user;

    @Option(names = "--no-print", description = "Disallow printing.") boolean noPrint;
    @Option(names = "--no-copy", description = "Disallow copying text and images.") boolean noCopy;
    @Option(names = "--no-modify", description = "Disallow editing and page assembly.") boolean noModify;
    @Option(names = "--no-annotate", description = "Disallow annotations and form filling.") boolean noAnnotate;

    @Mixin Output out;

    @Override
    public Integer call() throws Exception {
        var perms = new PdfSecurity.Permissions(!noPrint, !noCopy, !noModify, !noAnnotate);
        Path target = out.checked();
        String ownerPw = Passwords.resolve(owner, "Owner password", true);
        String userPw = user == null ? "" : Passwords.resolve(user, "User password", true);
        PdfSecurity.encrypt(input, target, ownerPw, userPw, perms);
        out.done();
        return 0;
    }
}
