package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;

import java.io.File;

public final class PagesTab extends ToolTab {

    private Ui.FileField input;
    private RadioButton keep;
    private RadioButton delete;
    private TextField ranges;

    public PagesTab(Ui ui) {
        super(ui, "Pages", "Keep or delete pages, reorder them, or reverse the whole document.", "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        ToggleGroup mode = new ToggleGroup();
        keep = new RadioButton("Keep only these pages");
        delete = new RadioButton("Delete these pages");
        RadioButton reverse = new RadioButton("Reverse all pages");
        for (RadioButton r : new RadioButton[]{keep, delete, reverse}) r.setToggleGroup(mode);
        keep.setSelected(true);

        ranges = new TextField();
        ranges.setPromptText("e.g. 1-3,7,10-   z = last page   odd / even   5-1 = backwards");
        ranges.disableProperty().bind(reverse.selectedProperty());

        Label hint = new Label("Pages are kept in the order you list them, so \"3,1,2\" also reorders.");
        hint.setStyle("-fx-opacity: 0.7;");
        return Ui.form("Input", input, "Mode", new HBox(16, keep, delete, reverse), "Pages", ranges, null, hint);
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        String spec = ranges.getText().strip();
        boolean isReverse = !keep.isSelected() && !delete.isSelected();
        if (!isReverse && spec.isEmpty()) {
            ui.info("Enter the pages, e.g. 1-3,7.");
            return;
        }
        String suffix = isReverse ? "reversed" : keep.isSelected() ? "pages" : "trimmed";
        File out = ui.chooseSave("Save PDF", Ui.suggestName(in, suffix));
        if (out == null) return;
        boolean isDelete = delete.isSelected();
        ui.run("Working…", () -> {
            if (isReverse) PdfOps.reverse(in.toPath(), out.toPath());
            else if (isDelete) PdfOps.deletePages(in.toPath(), spec, out.toPath());
            else PdfOps.selectPages(in.toPath(), spec, out.toPath());
            return "Saved " + out.getName();
        }, action);
    }
}
