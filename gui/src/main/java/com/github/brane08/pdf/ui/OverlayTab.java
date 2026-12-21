package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOverlay;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

import java.io.File;

public final class OverlayTab extends ToolTab {

    private Ui.FileField input;
    private Ui.FileField overlay;
    private Ui.FileField first;
    private CheckBox onTop;
    private CheckBox cycle;
    private TextField pages;

    public OverlayTab(Ui ui) {
        super(ui, "Overlay", "Put a page of another PDF behind or over each page, e.g. a letterhead or form template.",
                "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        overlay = ui.fileField("Select overlay PDF");
        first = ui.fileField("Select first-page overlay", Ui.PDF, "Optional: different overlay for page 1");
        onTop = new CheckBox("On top of the content (default: behind)");
        cycle = new CheckBox("Use overlay page N on page N (repeat)");
        pages = new TextField();
        pages.setPromptText("All pages (or e.g. 2-)");
        pages.disableProperty().bind(cycle.selectedProperty());
        return Ui.form("Input", input, "Overlay", overlay, "First page", first,
                "Options", new HBox(16, onTop, cycle), "Pages", pages);
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        File ov = overlay.require("an overlay PDF");
        if (ov == null) return;
        PdfOverlay.Options o = new PdfOverlay.Options();
        o.overlay = ov.toPath();
        if (!first.isBlank()) {
            File f = first.require("a first-page overlay");
            if (f == null) return;
            o.firstPage = f.toPath();
        }
        o.onTop = onTop.isSelected();
        o.cycle = cycle.isSelected();
        o.pages = cycle.isSelected() ? null : pages.getText().strip();
        File out = ui.chooseSave("Save PDF", Ui.suggestName(in, "overlay"));
        if (out == null) return;
        ui.run("Applying overlay…", () -> {
            PdfOverlay.overlay(in.toPath(), out.toPath(), o);
            return "Saved " + out.getName();
        }, action);
    }
}
