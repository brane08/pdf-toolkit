package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfFiles;
import com.github.brane08.pdf.core.PdfOps;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

@Command(name = "info", mixinStandardHelpOptions = true, description = "Print basic PDF metadata.")
class InfoCommand implements Callable<Integer> {
    @Parameters(arity = "1..*", paramLabel = "INPUT")
    List<Path> inputs;

    @Option(names = {"-P", "--password"}, paramLabel = "PW",
            description = "Password for encrypted files. '-' to prompt.")
    String password = "";

    @Override
    public Integer call() throws Exception {
        String pw = Passwords.resolve(password, "Password", false);
        int rc = 0;
        for (Path p : inputs) {
            PdfOps.Info i;
            try {
                i = PdfOps.info(p, pw);
            } catch (NoSuchFileException e) {
                System.err.println("error: no such file: " + p);
                rc = 1;
                continue;
            } catch (IOException | PdfFiles.PasswordException e) {
                System.err.println("error: " + e.getMessage()); // names the file
                rc = 1;
                continue;
            }
            System.out.printf("%s%n  pages:     %d%n  version:   %.1f%n  encrypted: %b%n  title:     %s%n  author:    %s%n  producer:  %s%n",
                    p, i.pages(), i.version(), i.encrypted(), nz(i.title()), nz(i.author()), nz(i.producer()));
        }
        return rc;
    }

    private static String nz(String s) {
        return s == null ? "-" : s;
    }
}
