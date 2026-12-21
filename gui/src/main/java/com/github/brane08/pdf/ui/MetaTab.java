package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfMeta;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MetaTab extends ToolTab {

    private static final List<String> EDITABLE = List.of("Title", "Author", "Subject", "Keywords", "Creator", "Producer");

    private Ui.FileField input;
    private final Map<String, TextField> fields = new LinkedHashMap<>();
    private Map<String, String> loaded = new HashMap<>();
    private File loadedFile;
    private int loadRequest;
    private Label other;
    private CheckBox strip;
    private CheckBox stripXmp;

    public MetaTab(Ui ui) {
        super(ui, "Metadata", "View and edit document properties. Clear a field to remove it.", "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        input.textProperty().addListener((obs, was, now) -> load(new File(now.strip())));
        List<Object> rows = new java.util.ArrayList<>(List.of("Input", input));
        for (String k : EDITABLE) {
            TextField tf = new TextField();
            fields.put(k, tf);
            rows.add(k);
            rows.add(tf);
        }
        other = new Label();
        other.setWrapText(true);
        other.setStyle("-fx-opacity: 0.75;");
        strip = new CheckBox("Remove all other metadata (dates, custom fields, XMP)");
        stripXmp = new CheckBox("Remove XMP metadata");
        stripXmp.disableProperty().bind(strip.selectedProperty());
        rows.addAll(List.of("Other", other, "Clean up", new HBox(16, strip, stripXmp)));
        return Ui.form(rows.toArray());
    }

    private void load(File f) {
        // drop the previous file's values at once, so they can never be saved into another one
        int request = ++loadRequest;
        loadedFile = null;
        loaded = new HashMap<>();
        fields.values().forEach(TextField::clear);
        other.setText("—");
        if (!f.isFile()) return;
        Thread.ofVirtual().start(() -> {
            try {
                PdfMeta.Meta m = PdfMeta.read(f.toPath(), "");
                Platform.runLater(() -> {
                    if (request != loadRequest) return; // the input changed meanwhile
                    show(m);
                    loadedFile = f;
                });
            } catch (Exception | Error e) {
                Platform.runLater(() -> {
                    if (request == loadRequest) ui.setStatus("Can't read metadata: " + e.getMessage());
                });
            }
        });
    }

    private void show(PdfMeta.Meta m) {
        loaded = new HashMap<>(m.info());
        for (var e : fields.entrySet()) e.getValue().setText(loaded.getOrDefault(e.getKey(), ""));
        StringBuilder sb = new StringBuilder();
        m.info().forEach((k, v) -> {
            if (!EDITABLE.contains(k)) sb.append(sb.isEmpty() ? "" : "   ").append(k).append(": ").append(v);
        });
        if (m.hasXmp()) sb.append(sb.isEmpty() ? "" : "   ").append("XMP metadata present");
        other.setText(sb.isEmpty() ? "—" : sb.toString());
        ui.setStatus("Loaded metadata");
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        if (!in.equals(loadedFile)) {
            ui.info("The metadata of " + in.getName() + " isn't loaded (still reading, or unreadable).");
            return;
        }
        Map<String, String> set = new LinkedHashMap<>();
        for (var e : fields.entrySet()) {
            String now = e.getValue().getText().strip();
            String before = loaded.getOrDefault(e.getKey(), "");
            if (strip.isSelected() ? !now.isEmpty() : !now.equals(before)) set.put(e.getKey(), now);
        }
        boolean stripAll = strip.isSelected();
        boolean xmp = stripXmp.isSelected();
        if (set.isEmpty() && !stripAll && !xmp) {
            ui.info("Nothing changed.");
            return;
        }
        File out = ui.chooseSave("Save PDF", in.getName());
        if (out == null) return;
        ui.run("Saving…", () -> {
            boolean xmpLeft = PdfMeta.update(in.toPath(), out.toPath(), set, stripAll, xmp);
            return "Saved " + out.getName() + (xmpLeft && !set.isEmpty()
                    ? " (note: XMP metadata kept; some viewers show it instead)" : "");
        }, action);
    }
}
