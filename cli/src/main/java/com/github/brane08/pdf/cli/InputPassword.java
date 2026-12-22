package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfFiles;
import picocli.CommandLine.Option;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

/** Shared {@code -P/--password} for commands that write a changed copy of their inputs. */
class InputPassword {
    @Option(names = {"-P", "--password"}, paramLabel = "PW",
            description = "Owner password for encrypted input; the output is not encrypted. '-' to prompt.")
    String value = "";

    private boolean encrypted;

    /** Returns the password, noting whether any of {@code inputs} (nulls ignored) is encrypted. */
    String resolve(Path... inputs) throws IOException {
        String password = Passwords.resolve(value, "Owner password", false);
        for (Path input : inputs) {
            if (Objects.nonNull(input)) encrypted |= PdfFiles.isEncrypted(input, password);
        }
        return password;
    }

    /** Call after writing: protection is never carried over silently. */
    void note() {
        if (encrypted) System.err.println("note: the output is not encrypted; 'pdft encrypt' protects it again");
    }
}
