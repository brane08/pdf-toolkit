package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfStamp;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;

import java.io.File;
import java.util.Locale;

public final class StampTab extends ToolTab {

    private Ui.FileField input;
    private TextField text;
    private CheckBox diagonal;
    private ChoiceBox<PdfStamp.Position> position;
    private TextField size;
    private Slider opacity;
    private ColorPicker color;
    private TextField pages;
    private TextField firstNumber;
    private CheckBox under;
    private ChoiceBox<PdfStamp.BaseFont> font;
    private Ui.FileField fontFile;

    public StampTab(Ui ui) {
        super(ui, "Stamp", "Add page numbers, a label or a diagonal watermark. "
                + "{n} is the page number, {total} the last number.", "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        text = new TextField("Page {n} of {total}");

        diagonal = new CheckBox("Diagonal watermark (large, centred, faint)");
        position = new ChoiceBox<>();
        position.getItems().addAll(PdfStamp.Position.values());
        position.setValue(PdfStamp.Position.BOTTOM);
        position.setConverter(new StringConverter<>() {
            @Override public String toString(PdfStamp.Position p) { return p == null ? "" : p.label(); }
            @Override public PdfStamp.Position fromString(String s) { return PdfStamp.Position.parse(s); }
        });
        position.disableProperty().bind(diagonal.selectedProperty());

        size = new TextField();
        size.setPromptText("auto");
        size.setPrefColumnCount(5);
        opacity = new Slider(5, 100, 100);
        opacity.setPrefWidth(160);
        Label opacityValue = new Label();
        opacityValue.textProperty().bind(opacity.valueProperty().asString("%.0f%%"));
        color = new ColorPicker(Color.BLACK);
        diagonal.selectedProperty().addListener((obs, was, on) -> {
            opacity.setValue(on ? 25 : 100);
            color.setValue(on ? Color.gray(0.5) : Color.BLACK);
            if (on && text.getText().contains("{n}")) text.setText("CONFIDENTIAL");
        });

        pages = new TextField();
        pages.setPromptText("All pages (e.g. 2- to skip the cover)");
        firstNumber = new TextField("1");
        firstNumber.setPrefColumnCount(5);
        under = new CheckBox("Behind page content");

        font = new ChoiceBox<>();
        font.getItems().addAll(PdfStamp.BaseFont.values());
        font.setValue(PdfStamp.BaseFont.HELVETICA);
        font.setConverter(new StringConverter<>() {
            @Override public String toString(PdfStamp.BaseFont f) {
                return f == null ? "" : f.name().toLowerCase(Locale.ROOT).replace('_', '-');
            }
            @Override public PdfStamp.BaseFont fromString(String s) { return PdfStamp.BaseFont.parse(s); }
        });
        fontFile = ui.fileField("Select font", Ui.FONTS, "Optional TrueType font, needed for non-Latin text");
        font.disableProperty().bind(fontFile.textProperty().isNotEmpty());
        HBox.setHgrow(fontFile, javafx.scene.layout.Priority.ALWAYS);

        return Ui.form(
                "Input", input,
                "Text", text,
                null, diagonal,
                "Position", row(16, position, new Label("Size (pt)"), size, new Label("First number"), firstNumber),
                "Look", row(10, color, new Label("Opacity"), opacity, opacityValue, under),
                "Pages", pages,
                "Font", new HBox(10, font, fontFile));
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        PdfStamp.Options o = new PdfStamp.Options();
        o.text = text.getText();
        o.diagonal = diagonal.isSelected();
        o.position = position.getValue();
        try {
            if (!size.getText().isBlank()) o.fontSize = Float.parseFloat(size.getText().strip());
            o.firstNumber = Integer.parseInt(firstNumber.getText().strip());
        } catch (NumberFormatException e) {
            ui.error("Size and first number must be numbers.");
            return;
        }
        o.opacity = (float) (opacity.getValue() / 100);
        Color c = color.getValue();
        o.color = new float[]{(float) c.getRed(), (float) c.getGreen(), (float) c.getBlue()};
        o.pages = pages.getText().strip();
        o.under = under.isSelected();
        o.font = font.getValue();
        if (!fontFile.isBlank()) {
            File f = fontFile.require("a font file");
            if (f == null) return;
            o.fontFile = f.toPath();
        }
        File out = ui.chooseSave("Save stamped PDF", Ui.suggestName(in, "stamped"));
        if (out == null) return;
        ui.run("Stamping…", () -> {
            PdfStamp.stamp(in.toPath(), out.toPath(), o);
            return "Saved " + out.getName();
        }, action);
    }

    /** Controls side by side, vertically centred so labels line up with their fields. */
    private static HBox row(double spacing, Node... controls) {
        HBox box = new HBox(spacing, controls);
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return box;
    }
}
