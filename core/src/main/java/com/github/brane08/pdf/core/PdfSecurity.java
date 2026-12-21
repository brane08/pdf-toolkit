package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;

import java.io.IOException;
import java.nio.file.Path;

/** Password protection (AES-256) and its removal. Uses only JDK crypto. */
public final class PdfSecurity {

    private PdfSecurity() {}

    /** What a user who opens the file with the user password may do. All allowed by default. */
    public record Permissions(boolean print, boolean copy, boolean modify, boolean annotate) {
        public static final Permissions ALL = new Permissions(true, true, true, true);
    }

    /**
     * Encrypts {@code input} with AES-256.
     *
     * @param ownerPassword required; grants full access and lets the file be decrypted later
     * @param userPassword  needed to open the file; empty means anyone can open it, but
     *                      {@code permissions} still apply
     */
    public static void encrypt(Path input, Path output, String ownerPassword, String userPassword,
                               Permissions permissions) throws IOException {
        if (ownerPassword == null || ownerPassword.isEmpty()) {
            throw new IllegalArgumentException("Owner password is required");
        }
        try (PDDocument doc = load(input, "")) {
            if (doc.isEncrypted()) throw new IllegalArgumentException(input + " is already encrypted; decrypt it first");
            AccessPermission ap = new AccessPermission();
            ap.setCanPrint(permissions.print());
            ap.setCanPrintFaithful(permissions.print());
            ap.setCanExtractContent(permissions.copy());
            ap.setCanModify(permissions.modify());
            ap.setCanAssembleDocument(permissions.modify());
            ap.setCanModifyAnnotations(permissions.annotate());
            ap.setCanFillInForm(permissions.annotate());
            StandardProtectionPolicy policy = new StandardProtectionPolicy(
                    ownerPassword, userPassword == null ? "" : userPassword, ap);
            policy.setEncryptionKeyLength(256);
            doc.protect(policy);
            PdfOps.save(doc, output);
        }
    }

    /**
     * Removes encryption. Requires owner-level access: the owner password, or the user password
     * when the file restricts nothing (PDFBox treats that as owner access). A user password on a
     * file with restrictions is refused.
     */
    public static void decrypt(Path input, Path output, String ownerPassword) throws IOException {
        try (PDDocument doc = load(input, ownerPassword == null ? "" : ownerPassword)) {
            if (!doc.isEncrypted()) throw new IllegalArgumentException(input + " is not encrypted");
            if (!doc.getCurrentAccessPermission().isOwnerPermission()) {
                throw new IllegalArgumentException("Owner password required to remove encryption");
            }
            doc.setAllSecurityToBeRemoved(true);
            PdfOps.save(doc, output);
        }
    }

    private static PDDocument load(Path input, String password) throws IOException {
        try {
            return Loader.loadPDF(input.toFile(), password);
        } catch (InvalidPasswordException e) {
            throw new IllegalArgumentException("Wrong or missing password for " + input, e);
        }
    }
}
