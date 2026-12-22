package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.BorderPane;

import java.io.File;
import java.util.List;

public final class MergeTab extends ToolTab {

    private FileList list;
    private CheckBox bookmarks;

    public MergeTab(Ui ui) {
        super(ui, "Merge", "Combine PDFs in the order listed. Drop files on the list or use Add.", "Merge…");
        build();
    }

    @Override
    protected Node body() {
        list = new FileList(ui, Ui.PDF, "Select PDFs");
        bookmarks = new CheckBox("Add a bookmark for each file (each file's own bookmarks nest under it)");
        BorderPane pane = new BorderPane(list);
        pane.setBottom(bookmarks);
        BorderPane.setMargin(bookmarks, new Insets(10, 0, 0, 0));
        return pane;
    }

    @Override
    protected void onAction() {
        List<File> files = list.files();
        if (files.size() < 2) {
            ui.info("Add at least two PDFs.");
            return;
        }
        File out = ui.chooseSave("Save merged PDF", "merged.pdf");
        if (out == null) return;
        boolean withBookmarks = bookmarks.isSelected();
        ui.run("Merging…", () -> {
            PdfOps.merge(files.stream().map(File::toPath).toList(), out.toPath(), withBookmarks);
            return "Saved " + out.getName();
        }, action);
    }
}
