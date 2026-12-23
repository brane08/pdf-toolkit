package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Path;

/**
 * The one place input files are opened, so that errors name the file and encryption is treated
 * the same by every operation: reading needs a password that opens the file; producing a changed
 * copy needs owner access, and the copy is written unencrypted.
 */
public final class PdfFiles {

    private PdfFiles() {}

    /** The file is encrypted and the password given is missing, wrong or not the owner's. */
    public static final class PasswordException extends IllegalArgumentException {
        PasswordException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Opens {@code input} for reading. */
    static PDDocument open(Path input, String password) throws IOException {
        String pw = password == null ? "" : password;
        try {
            try {
                return Loader.loadPDF(input.toFile(), pw);
            } catch (InvalidPasswordException e) {
                if (pw.isEmpty()) throw e;
                // one password may be given for several inputs; some may open without any
                return Loader.loadPDF(input.toFile(), "");
            }
        } catch (InvalidPasswordException e) {
            throw new PasswordException("Wrong or missing password for " + input, e);
        } catch (FileSystemException e) {
            throw e; // already names the file
        } catch (IOException e) {
            throw new IOException(input + ": " + e.getMessage(), e);
        }
    }

    /**
     * Opens {@code input} in order to write a changed copy of its content. An encrypted file needs
     * owner access (the user password counts when nothing is restricted); the returned document
     * then saves without encryption.
     */
    static PDDocument openForChange(Path input, String password) throws IOException {
        PDDocument doc = open(input, password);
        if (doc.isEncrypted()) {
            if (!doc.getCurrentAccessPermission().isOwnerPermission()) {
                doc.close();
                throw new PasswordException(input + " is permission-restricted; its owner password is required", null);
            }
            doc.setAllSecurityToBeRemoved(true);
        }
        return doc;
    }

    /** Throws if {@code input} could not be changed and saved with {@code password}. */
    public static void checkEditable(Path input, String password) throws IOException {
        openForChange(input, password).close();
    }

    /** Whether the document as a whole has files attached (not counting attachments placed on a page). */
    public static boolean hasAttachments(Path input, String password) throws IOException {
        try (PDDocument doc = open(input, password)) {
            return PartCopy.hasAttachments(doc);
        }
    }

    public static boolean isEncrypted(Path input, String password) throws IOException {
        try (PDDocument doc = open(input, password)) {
            return doc.isEncrypted();
        }
    }
}
