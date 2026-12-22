package com.github.brane08.pdf.core;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Document information dictionary and XMP metadata. */
public final class PdfMeta {

    private PdfMeta() {}

    /** Standard Info keys, in display order. */
    public static final List<String> STANDARD_KEYS = List.of(
            "Title", "Author", "Subject", "Keywords", "Creator", "Producer", "CreationDate", "ModDate");

    /** Info entries (standard keys first, then custom) and whether an XMP packet is present. */
    public record Meta(Map<String, String> info, boolean hasXmp) {}

    public static Meta read(Path input, String password) throws IOException {
        try (PDDocument doc = PdfFiles.open(input, password)) {
            PDDocumentInformation di = doc.getDocumentInformation();
            Map<String, String> out = new LinkedHashMap<>();
            for (String k : STANDARD_KEYS) {
                String v = value(di, k);
                if (v != null) out.put(k, v);
            }
            for (String k : di.getMetadataKeys()) {
                if (!out.containsKey(k) && !STANDARD_KEYS.contains(k)) {
                    String v = value(di, k);
                    if (v != null) out.put(k, v);
                }
            }
            return new Meta(out, doc.getDocumentCatalog().getMetadata() != null);
        }
    }

    /**
     * Applies changes and writes {@code output}.
     *
     * @param set      key -> value; an empty value removes the key. Date keys take ISO-8601
     *                 ({@code 2024-05-01} or {@code 2024-05-01T10:30:00+02:00}).
     * @param stripAll remove all Info entries and XMP metadata (document and pages) first
     * @param stripXmp remove only the XMP metadata
     * @return whether the output still carries XMP metadata (which many viewers show in
     *         preference to the Info entries that were just edited)
     */
    public static boolean update(Path input, Path output, Map<String, String> set,
                                 boolean stripAll, boolean stripXmp) throws IOException {
        return update(input, output, set, stripAll, stripXmp, "");
    }

    /** As above, with the owner password for encrypted input. */
    public static boolean update(Path input, Path output, Map<String, String> set,
                                 boolean stripAll, boolean stripXmp, String password) throws IOException {
        try (PDDocument doc = PdfFiles.openForChange(input, password)) {
            if (stripAll) {
                doc.setDocumentInformation(new PDDocumentInformation());
                for (PDPage p : doc.getPages()) p.getCOSObject().removeItem(COSName.METADATA);
            }
            if (stripAll || stripXmp) doc.getDocumentCatalog().getCOSObject().removeItem(COSName.METADATA);

            PDDocumentInformation di = doc.getDocumentInformation();
            Map<String, String> changes = new LinkedHashMap<>();
            set.forEach((k, v) -> changes.put(canonical(k), v));
            changes.forEach((k, v) -> put(di, k, v));
            if (!changes.isEmpty() && !changes.containsKey("ModDate")) di.setModificationDate(Calendar.getInstance());
            PdfOps.save(doc, output);
            return doc.getDocumentCatalog().getMetadata() != null;
        }
    }

    /** Maps case-insensitive standard key names to their canonical spelling. */
    static String canonical(String key) {
        for (String k : STANDARD_KEYS) if (k.equalsIgnoreCase(key)) return k;
        if (key.isBlank() || !key.matches("[A-Za-z0-9_.\\-]+")) {
            throw new IllegalArgumentException("Invalid metadata key '" + key + "'");
        }
        return key;
    }

    private static void put(PDDocumentInformation di, String key, String value) {
        if (value == null || value.isEmpty()) {
            di.getCOSObject().removeItem(COSName.getPDFName(key));
        } else if (key.endsWith("Date")) {
            di.getCOSObject().setDate(COSName.getPDFName(key), parseDate(value));
        } else {
            di.setCustomMetadataValue(key, value);
        }
    }

    private static String value(PDDocumentInformation di, String key) {
        if (key.endsWith("Date")) {
            Calendar c = di.getCOSObject().getDate(COSName.getPDFName(key));
            if (c != null) return formatDate(c);
        }
        String v = di.getCustomMetadataValue(key);
        return v == null || v.isEmpty() ? null : v;
    }

    static Calendar parseDate(String s) {
        try {
            OffsetDateTime odt;
            try {
                odt = OffsetDateTime.parse(s);
            } catch (DateTimeParseException e) {
                odt = LocalDate.parse(s).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
            }
            GregorianCalendar c = new GregorianCalendar(TimeZone.getTimeZone(odt.getOffset()));
            c.setTimeInMillis(odt.toInstant().toEpochMilli());
            return c;
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date '" + s + "' (use 2024-05-01 or 2024-05-01T10:30:00+02:00)");
        }
    }

    private static String formatDate(Calendar c) {
        ZoneOffset off = ZoneOffset.ofTotalSeconds(c.getTimeZone().getOffset(c.getTimeInMillis()) / 1000);
        return c.toInstant().atOffset(off).withNano(0).toString();
    }
}
