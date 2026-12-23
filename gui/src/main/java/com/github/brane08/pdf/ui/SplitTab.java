package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfFiles;
import com.github.brane08.pdf.core.PdfOps;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;

public final class SplitTab extends ToolTab {

    private Ui.FileField input;
    private static final String EVERY = "Every N pages";
    private static final String AT = "At page ranges";
    private static final String BOOKMARKS = "At each bookmark";

    private ChoiceBox<String> mode;
    private Spinner<Integer> pages;
    private TextField ranges;
    private CheckBox overwrite;

    public SplitTab(Ui ui) {
        super(ui, "Split", "Split a PDF into <name>-1.pdf, <name>-2.pdf, … Each part keeps its bookmarks and form fields.",
                "Split…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF to split");
        pages = new Spinner<>(1, 10_000, 1);
        pages.setEditable(true);
        mode = new ChoiceBox<>();
        mode.getItems().addAll(EVERY, AT, BOOKMARKS);
        mode.setValue(EVERY);
        ranges = new TextField();
        ranges.setPromptText("One file per item, e.g. 1-3,4-9,10-");
        pages.disableProperty().bind(mode.valueProperty().isNotEqualTo(EVERY));
        ranges.disableProperty().bind(mode.valueProperty().isNotEqualTo(AT));
        overwrite = new CheckBox("Overwrite existing files");
        return Ui.form("Input", input, "Split", mode, "Pages per file", pages, "Ranges", ranges, "Existing", overwrite);
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF to split");
        if (in == null) return;
        String how = mode.getValue();
        String at = ranges.getText().strip();
        int n = 1;
        if (how.equals(EVERY)) {
            try { // editable spinners only commit typed text on Enter
                n = Integer.parseInt(pages.getEditor().getText().strip());
            } catch (NumberFormatException e) {
                ui.error("Pages per file must be a whole number.");
                return;
            }
            if (n < 1) {
                ui.error("Pages per file must be at least 1.");
                return;
            }
        } else if (how.equals(AT) && at.isEmpty()) {
            ui.info("Enter the page ranges.");
            return;
        }
        int perFile = n;
        File dir = ui.chooseDir("Choose output folder");
        if (dir == null) return;
        boolean force = overwrite.isSelected();
        ui.run("Splitting…", () -> {
            boolean attachments = PdfFiles.hasAttachments(in.toPath(), "");
            List<Path> parts;
            try {
                parts = switch (how) {
                    case AT -> PdfOps.splitAt(in.toPath(), dir.toPath(), at, force, "");
                    case BOOKMARKS -> PdfOps.splitByBookmarks(in.toPath(), dir.toPath(), force, "");
                    default -> PdfOps.split(in.toPath(), dir.toPath(), perFile, force);
                };
            } catch (FileAlreadyExistsException e) {
                throw new IOException(e.getFile() + " already exists. Tick “Overwrite existing files” to replace it.");
            }
            return "Wrote " + parts.size() + " file(s) to " + dir.getName()
                    + (attachments ? " (without the file's attachments)" : "");
        }, action);
    }
}
