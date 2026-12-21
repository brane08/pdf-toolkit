package com.github.brane08.pdf.cli;

import picocli.CommandLine.Option;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Shared {@code -o/--output} and {@code -f/--force} options. */
class Output {
    @Option(names = {"-o", "--output"}, required = true, paramLabel = "FILE", description = "Output PDF.")
    Path path;

    @Option(names = {"-f", "--force"}, description = "Overwrite the output if it exists (may be the input file).")
    boolean force;

    /** Returns the output path after checking it may be written. */
    Path checked() throws FileAlreadyExistsException {
        if (Files.exists(path) && !force) {
            throw new FileAlreadyExistsException(path + " (use --force to overwrite)");
        }
        return path;
    }

    void done() {
        System.out.println("Wrote " + path);
    }
}
