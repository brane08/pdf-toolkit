package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EncryptedInputTest {

    @TempDir Path tmp;

    Path plain;
    /** Opens without a password, but may not be modified. */
    Path restricted;

    @BeforeEach
    void files() throws IOException {
        plain = tmp.resolve("plain.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.addPage(new PDPage());
            d.save(plain.toFile());
        }
        restricted = tmp.resolve("restricted.pdf");
        PdfSecurity.encrypt(plain, restricted, "owner", "", new PdfSecurity.Permissions(true, false, false, false));
    }

    @Test
    void changingARestrictedFileNeedsTheOwnerPassword() {
        Path out = tmp.resolve("out.pdf");
        var error = assertThrows(PdfFiles.PasswordException.class, () -> PdfOps.reverse(restricted, out));
        assertTrue(error.getMessage().contains("restricted.pdf"));
        assertThrows(PdfFiles.PasswordException.class, () -> PdfOps.merge(List.of(plain, restricted), out));
        assertThrows(PdfFiles.PasswordException.class, () -> PdfOps.split(restricted, tmp, 1, false));
        assertThrows(PdfFiles.PasswordException.class, () -> PdfOps.selectPages(restricted, "1", out));
        assertThrows(PdfFiles.PasswordException.class,
                () -> PdfMeta.update(restricted, out, Map.of("Title", "t"), false, false));
        assertFalse(Files.exists(out));
    }

    @Test
    void ownerPasswordAllowsItAndTheOutputIsPlain() throws IOException {
        Path out = tmp.resolve("out.pdf");
        PdfOps.rotate(restricted, 90, null, out, "owner");
        assertFalse(PdfFiles.isEncrypted(out, ""));
        // one password for several inputs: the unprotected one still opens
        PdfOps.merge(List.of(plain, restricted), out, false, "owner");
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertEquals(4, d.getNumberOfPages());
            assertFalse(d.isEncrypted());
        }
    }

    @Test
    void corruptInputIsNamed() throws IOException {
        Path junk = Files.writeString(tmp.resolve("junk.pdf"), "not a pdf");
        var error = assertThrows(IOException.class, () -> PdfOps.merge(List.of(plain, junk), tmp.resolve("o.pdf")));
        assertTrue(error.getMessage().contains("junk.pdf"));
    }
}
