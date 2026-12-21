package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.io.File;

public final class RotateTab extends ToolTab {

    private Ui.FileField input;
    private ChoiceBox<Integer> angle;
    private TextField ranges;

    public RotateTab(Ui ui) {
        super(ui, "Rotate", "Rotate all pages or selected pages.", "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        angle = new ChoiceBox<>();
        angle.getItems().addAll(90, 180, -90);
        angle.setValue(90);
        angle.setConverter(new StringConverter<>() {
            @Override public String toString(Integer a) {
                if (a == null) return "";
                return switch (a) {
                    case 90 -> "90° clockwise";
                    case -90 -> "90° counter-clockwise";
                    default -> "180°";
                };
            }
            @Override public Integer fromString(String s) { return null; }
        });
        ranges = new TextField();
        ranges.setPromptText("All pages (or e.g. 1-3,odd)");
        return Ui.form("Input", input, "Rotate", angle, "Pages", ranges);
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        File out = ui.chooseSave("Save rotated PDF", Ui.suggestName(in, "rotated"));
        if (out == null) return;
        int degrees = angle.getValue();
        String spec = ranges.getText().strip();
        ui.run("Rotating…", () -> {
            PdfOps.rotate(in.toPath(), degrees, spec, out.toPath());
            return "Saved " + out.getName();
        }, action);
    }
}
