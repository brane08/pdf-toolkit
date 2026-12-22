package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfFiles;
import com.github.brane08.pdf.core.PdfMeta;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;
import picocli.CommandLine.Model.CommandSpec;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

@Command(name = "meta", mixinStandardHelpOptions = true,
        description = {"Show or edit document metadata.",
                "Without edit options, prints the metadata. With any, writes -o FILE."},
        footer = {"", "An empty value removes a field:  pdft meta in.pdf --author '' -o out.pdf",
                "Dates are ISO-8601:  --set CreationDate=2024-05-01T10:30:00+02:00"})
class MetaCommand implements Callable<Integer> {
    @Spec CommandSpec spec;

    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = "--title", paramLabel = "TEXT") String title;
    @Option(names = "--author", paramLabel = "TEXT") String author;
    @Option(names = "--subject", paramLabel = "TEXT") String subject;
    @Option(names = "--keywords", paramLabel = "TEXT") String keywords;
    @Option(names = "--creator", paramLabel = "TEXT", description = "Application that created the original.") String creator;
    @Option(names = "--producer", paramLabel = "TEXT", description = "Application that produced the PDF.") String producer;

    @Option(names = "--set", paramLabel = "KEY=VALUE", description = "Any field, including custom ones. Repeatable.")
    Map<String, String> extra = new LinkedHashMap<>();

    @Option(names = "--strip", description = "Remove all metadata (Info and XMP) before applying edits.")
    boolean strip;

    @Option(names = "--strip-xmp", description = "Remove only the XMP metadata packet.")
    boolean stripXmp;

    @Option(names = {"-o", "--output"}, paramLabel = "FILE", description = "Output PDF (required when editing).")
    Path output;

    @Option(names = {"-f", "--force"}, description = "Overwrite the output if it exists (may be the input file).")
    boolean force;

    @Option(names = {"-P", "--password"}, paramLabel = "PW", description = "Password for encrypted input (owner password to edit). '-' to prompt.")
    String password = "";

    @Override
    public Integer call() throws Exception {
        Map<String, String> set = new LinkedHashMap<>();
        put(set, "Title", title);
        put(set, "Author", author);
        put(set, "Subject", subject);
        put(set, "Keywords", keywords);
        put(set, "Creator", creator);
        put(set, "Producer", producer);
        set.putAll(extra);

        if (set.isEmpty() && !strip && !stripXmp) {
            if (output != null) throw new ParameterException(spec.commandLine(), "Nothing to change; -o needs an edit option");
            show();
            return 0;
        }
        if (output == null) throw new ParameterException(spec.commandLine(), "Editing needs -o FILE");
        if (Files.exists(output) && !force) throw new FileAlreadyExistsException(output + " (use --force to overwrite)");
        String pw = Passwords.resolve(password, "Owner password", false);
        boolean encrypted = PdfFiles.isEncrypted(input, pw);
        boolean xmpLeft = PdfMeta.update(input, output, set, strip, stripXmp, pw);
        if (encrypted) System.err.println("note: the output is not encrypted; 'pdft encrypt' protects it again");
        System.out.println("Wrote " + output);
        if (xmpLeft && !set.isEmpty()) {
            System.err.println("note: the file also has XMP metadata, which some viewers show instead; "
                    + "add --strip-xmp to remove it");
        }
        return 0;
    }

    private void show() throws Exception {
        PdfMeta.Meta m = PdfMeta.read(input, Passwords.resolve(password, "Password", false));
        int width = m.info().keySet().stream().mapToInt(String::length).max().orElse(0);
        m.info().forEach((k, v) -> System.out.printf("%-" + (width + 1) + "s %s%n", k + ":", v));
        if (m.info().isEmpty()) System.out.println("(no document info)");
        System.out.println(m.hasXmp() ? "XMP metadata: present" : "XMP metadata: none");
    }

    private static void put(Map<String, String> set, String key, String value) {
        if (value != null) set.put(key, value);
    }
}
