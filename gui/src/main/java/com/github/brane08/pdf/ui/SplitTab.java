package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Spinner;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;

public final class SplitTab extends ToolTab {

    private Ui.FileField input;
    private Spinner<Integer> pages;
    private CheckBox overwrite;

    public SplitTab(Ui ui) {
        super(ui, "Split", "Split a PDF into files of N pages each, named <name>-1.pdf, <name>-2.pdf, …", "Split…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF to split");
        pages = new Spinner<>(1, 10_000, 1);
        pages.setEditable(true);
        overwrite = new CheckBox("Overwrite existing files");
        return Ui.form("Input", input, "Pages per file", pages, "Existing", overwrite);
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF to split");
        if (in == null) return;
        int n;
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
        File dir = ui.chooseDir("Choose output folder");
        if (dir == null) return;
        boolean force = overwrite.isSelected();
        ui.run("Splitting…", () -> {
            List<Path> parts;
            try {
                parts = PdfOps.split(in.toPath(), dir.toPath(), n, force);
            } catch (FileAlreadyExistsException e) {
                throw new IOException(e.getFile() + " already exists. Tick “Overwrite existing files” to replace it.");
            }
            return "Wrote " + parts.size() + " file(s) to " + dir.getName();
        }, action);
    }
}
