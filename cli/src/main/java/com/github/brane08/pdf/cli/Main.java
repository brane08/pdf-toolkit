package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfFiles;
import picocli.AutoComplete;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;

@Command(name = "pdft", mixinStandardHelpOptions = true, versionProvider = Version.class,
        description = "PDF utilities.",
        subcommands = {
                MergeCommand.class, SplitCommand.class, PagesCommand.class, RotateCommand.class,
                ReverseCommand.class, InterleaveCommand.class, StampCommand.class,
                OverlayCommand.class, MetaCommand.class, EncryptCommand.class,
                DecryptCommand.class, InfoCommand.class, TextCommand.class, ImagesCommand.class, CommandLine.HelpCommand.class,
                AutoComplete.GenerateCompletion.class})
public class Main {

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String... args) {
        // PDFBox touches java.awt.image at class init; never try to open a display.
        System.setProperty("java.awt.headless", "true");
        return commandLine()
                .setExecutionExceptionHandler((ex, cmd, parsed) -> {
                    cmd.getErr().println("error: " + describe(ex));
                    return 1;
                })
                .execute(args);
    }

    /** The configured command tree (also used by the man page generator). */
    static CommandLine commandLine() {
        CommandLine cl = new CommandLine(new Main())
                // page ranges like "-2,z" look like options; let them through as RANGES
                .setUnmatchedOptionsArePositionalParams(true);
        // ...but only where ranges are accepted, so a mistyped option isn't taken for a file name
        for (String name : new String[]{"merge", "reverse", "interleave", "meta", "encrypt", "decrypt", "info", "img2pdf"}) {
            cl.getSubcommands().get(name).setUnmatchedOptionsArePositionalParams(false);
        }
        // `source <(pdft generate-completion)`; installed by `make install`, so keep it out of --help
        cl.getSubcommands().get("generate-completion").getCommandSpec().usageMessage().hidden(true);
        return cl;
    }

    private static String describe(Exception ex) {
        if (ex instanceof NoSuchFileException e) return "no such file: " + e.getFile();
        if (ex instanceof FileAlreadyExistsException e) return "already exists: " + e.getFile();
        if (ex instanceof PdfFiles.PasswordException) return ex.getMessage() + " (use -P)";
        return ex.getMessage() != null ? ex.getMessage() : ex.toString();
    }
}
