package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfImages;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Spinner;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.List;
import java.util.Locale;

public final class ImagesTab extends ToolTab {

    private static final FileChooser.ExtensionFilter IMAGES = new FileChooser.ExtensionFilter("Images",
            "*.jpg", "*.jpeg", "*.png", "*.tif", "*.tiff", "*.bmp", "*.gif",
            "*.JPG", "*.JPEG", "*.PNG", "*.TIF", "*.TIFF", "*.BMP", "*.GIF");

    private FileList files;
    private ChoiceBox<String> pageSize;
    private Spinner<Integer> margin;

    public ImagesTab(Ui ui) {
        super(ui, "Images", "Make a PDF from images, one page each, in the order listed. "
                + "Drop files on the list or use Add.", "Create PDF…");
        build();
    }

    @Override
    protected Node body() {
        files = new FileList(ui, IMAGES, "Select images");
        pageSize = new ChoiceBox<>();
        pageSize.getItems().addAll("Fit image", "A4", "Letter");
        pageSize.getSelectionModel().selectFirst();
        margin = new Spinner<>(0, 200, 0, 6);
        margin.setEditable(true);
        var options = Ui.form("Page size", pageSize, "Margin (points)", margin);
        var pane = new javafx.scene.layout.BorderPane(files);
        pane.setBottom(options);
        javafx.scene.layout.BorderPane.setMargin(options, new javafx.geometry.Insets(10, 0, 0, 0));
        return pane;
    }

    @Override
    protected void onAction() {
        List<File> images = files.files();
        if (images.isEmpty()) {
            ui.info("Add at least one image.");
            return;
        }
        PdfImages.Options o = new PdfImages.Options();
        o.pageSize = PdfImages.PageSize.parse(pageSize.getValue().split(" ")[0].toLowerCase(Locale.ROOT));
        try { // editable spinners only commit typed text on Enter
            o.margin = Integer.parseInt(margin.getEditor().getText().strip());
        } catch (NumberFormatException e) {
            ui.error("Margin must be a whole number.");
            return;
        }
        File out = ui.chooseSave("Save PDF", "images.pdf");
        if (out == null) return;
        ui.run("Creating…", () -> {
            PdfImages.toPdf(images.stream().map(File::toPath).toList(), out.toPath(), o);
            return "Saved " + out.getName();
        }, action);
    }
}
