package com.github.brane08.pdf.cli;

import com.github.brane08.pdf.core.PdfText;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "text", mixinStandardHelpOptions = true,
        description = {"Extract text as UTF-8, to stdout or a file.",
                "Scanned pages have no text (there is no OCR)."})
class TextCommand implements Callable<Integer> {
    @Parameters(index = "0", paramLabel = "INPUT")
    Path input;

    @Option(names = {"-p", "--pages"}, paramLabel = "RANGES", description = "Pages, in the order given; default all.")
    String pages;

    @Option(names = {"-o", "--output"}, paramLabel = "FILE", description = "Write here instead of stdout.")
    Path output;

    @Option(names = {"-f", "--force"}, description = "Overwrite the output if it exists.")
    boolean force;

    @Option(names = {"-P", "--password"}, paramLabel = "PW", description = "Password for encrypted input. '-' to prompt.")
    String password = "";

    @Override
    public Integer call() throws Exception {
        if (output != null && Files.exists(output) && !force) {
            throw new FileAlreadyExistsException(output + " (use --force to overwrite)");
        }
        String pw = Passwords.resolve(password, "Password", false);
        if (output == null) {
            // not System.out: its charset follows the locale, which would mangle non-Latin text
            Writer out = new OutputStreamWriter(System.out, StandardCharsets.UTF_8);
            PdfText.extract(input, pages, pw, out);
            out.flush();
        } else {
            StringWriter text = new StringWriter(); // so a failure leaves no half-written file
            PdfText.extract(input, pages, pw, text);
            Files.writeString(output, text.toString());
        }
        return 0;
    }
}
