package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfSecurityTest {

    @TempDir Path tmp;

    private Path plain() throws IOException {
        Path p = tmp.resolve("plain.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.addPage(new PDPage());
            d.save(p.toFile());
        }
        return p;
    }

    @Test
    void encryptWithUserPasswordThenDecrypt() throws IOException {
        Path enc = tmp.resolve("enc.pdf");
        PdfSecurity.encrypt(plain(), enc, "owner", "user", new PdfSecurity.Permissions(false, true, true, true));

        assertThrows(PdfFiles.PasswordException.class, () -> PdfOps.info(enc));
        assertTrue(PdfOps.info(enc, "user").encrypted());

        // user password can't lift restrictions...
        assertThrows(IllegalArgumentException.class, () -> PdfSecurity.decrypt(enc, tmp.resolve("x.pdf"), "user"));
        assertThrows(IllegalArgumentException.class, () -> PdfSecurity.decrypt(enc, tmp.resolve("x.pdf"), "nope"));

        Path dec = tmp.resolve("dec.pdf");
        PdfSecurity.decrypt(enc, dec, "owner");
        PdfOps.Info info = PdfOps.info(dec);
        assertFalse(info.encrypted());
        assertEquals(2, info.pages());
    }

    @Test
    void userPasswordDecryptsWhenNothingIsRestricted() throws IOException {
        Path enc = tmp.resolve("enc.pdf");
        PdfSecurity.encrypt(plain(), enc, "owner", "user", PdfSecurity.Permissions.ALL);
        Path dec = tmp.resolve("dec.pdf");
        PdfSecurity.decrypt(enc, dec, "user");
        assertFalse(PdfOps.info(dec).encrypted());
    }

    @Test
    void permissionsApplyWithEmptyUserPassword() throws IOException {
        Path enc = tmp.resolve("enc.pdf");
        PdfSecurity.encrypt(plain(), enc, "owner", "", new PdfSecurity.Permissions(false, false, true, true));
        try (PDDocument d = Loader.loadPDF(enc.toFile())) {
            AccessPermission ap = d.getCurrentAccessPermission();
            assertFalse(ap.canPrint());
            assertFalse(ap.canExtractContent());
            assertTrue(ap.canModify());
        }
    }

    @Test
    void rejectsMissingOwnerPasswordAndDoubleEncryption() throws IOException {
        Path enc = tmp.resolve("enc.pdf");
        assertThrows(IllegalArgumentException.class,
                () -> PdfSecurity.encrypt(plain(), enc, "", "u", PdfSecurity.Permissions.ALL));
        PdfSecurity.encrypt(plain(), enc, "owner", "", PdfSecurity.Permissions.ALL);
        assertThrows(IllegalArgumentException.class,
                () -> PdfSecurity.encrypt(enc, tmp.resolve("x.pdf"), "o2", "", PdfSecurity.Permissions.ALL));
        assertThrows(IllegalArgumentException.class, () -> PdfSecurity.decrypt(plain(), tmp.resolve("y.pdf"), "x"));
    }
}
