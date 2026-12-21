package com.github.brane08.pdf.core;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfMetaTest {

    @TempDir Path tmp;

    private Path pdf() throws IOException {
        Path p = tmp.resolve("in.pdf");
        try (PDDocument d = new PDDocument()) {
            PDPage page = new PDPage();
            d.addPage(page);
            d.getDocumentInformation().setTitle("Old title");
            d.getDocumentInformation().setAuthor("Someone");
            d.getDocumentInformation().setCustomMetadataValue("Department", "Ops");
            PDMetadata xmp = new PDMetadata(d);
            xmp.importXMPMetadata("<x:xmpmeta xmlns:x='adobe:ns:meta/'/>".getBytes(StandardCharsets.UTF_8));
            d.getDocumentCatalog().setMetadata(xmp);
            page.setMetadata(new PDMetadata(d));
            d.save(p.toFile());
        }
        return p;
    }

    @Test
    void readsStandardThenCustomKeys() throws IOException {
        PdfMeta.Meta m = PdfMeta.read(pdf(), "");
        assertEquals(List.of("Title", "Author", "Department"), List.copyOf(m.info().keySet()));
        assertTrue(m.hasXmp());
    }

    @Test
    void setRemoveAndDates() throws IOException {
        Path out = tmp.resolve("out.pdf");
        Map<String, String> set = new LinkedHashMap<>();
        set.put("title", "New title");           // case-insensitive standard key
        set.put("Author", "");                   // remove
        set.put("Project", "pdft");              // custom
        set.put("CreationDate", "2024-05-01T10:30:00+02:00");
        boolean xmpLeft = PdfMeta.update(pdf(), out, set, false, false);
        assertTrue(xmpLeft);
        Map<String, String> info = PdfMeta.read(out, "").info();
        assertEquals("New title", info.get("Title"));
        assertNull(info.get("Author"));
        assertEquals("pdft", info.get("Project"));
        assertEquals("Ops", info.get("Department"));
        assertEquals("2024-05-01T10:30+02:00", info.get("CreationDate"));
        assertTrue(info.containsKey("ModDate"));  // bumped on edit
    }

    @Test
    void stripRemovesEverything() throws IOException {
        Path out = tmp.resolve("out.pdf");
        assertFalse(PdfMeta.update(pdf(), out, Map.of(), true, false));
        PdfMeta.Meta m = PdfMeta.read(out, "");
        assertTrue(m.info().isEmpty(), m.info().toString());
        assertFalse(m.hasXmp());
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertNull(d.getPage(0).getCOSObject().getDictionaryObject(COSName.METADATA));
        }
    }

    @Test
    void stripXmpOnly() throws IOException {
        Path out = tmp.resolve("out.pdf");
        assertFalse(PdfMeta.update(pdf(), out, Map.of(), false, true));
        assertEquals("Old title", PdfMeta.read(out, "").info().get("Title"));
    }

    @Test
    void rejectsBadInput() throws IOException {
        Path in = pdf();
        Path out = tmp.resolve("out.pdf");
        assertThrows(IllegalArgumentException.class, () -> PdfMeta.update(in, out, Map.of("ModDate", "yesterday"), false, false));
        assertThrows(IllegalArgumentException.class, () -> PdfMeta.update(in, out, Map.of("bad key", "x"), false, false));
    }

    @Test
    void explicitModDateWinsWhateverTheKeyCase() throws IOException {
        Path out = tmp.resolve("dated.pdf");
        PdfMeta.update(pdf(), out, Map.of("moddate", "2020-01-01"), false, false);
        assertTrue(PdfMeta.read(out, "").info().get("ModDate").startsWith("2020-01-01"));
    }
}
