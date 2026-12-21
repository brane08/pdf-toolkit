package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class MergeTab extends ToolTab {

    private ListView<File> list;
    private CheckBox bookmarks;

    public MergeTab(Ui ui) {
        super(ui, "Merge", "Combine PDFs in the order listed. Drop files on the list or use Add.", "Merge…");
        build();
    }

    @Override
    protected Node body() {
        list = new ListView<>();
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(File f, boolean empty) {
                super.updateItem(f, empty);
                setText(empty || f == null ? null : f.getName() + "   (" + f.getParent() + ")");
            }
        });
        list.setOnDragOver(this::onDragOver);
        list.setOnDragDropped(this::onDragDropped);

        Button add = new Button("Add…");
        Button remove = new Button("Remove");
        Button up = new Button("Up");
        Button down = new Button("Down");
        Button clear = new Button("Clear");
        add.setOnAction(e -> addFiles(ui.chooseOpenMany("Select PDFs")));
        remove.setOnAction(e -> list.getItems().removeAll(new ArrayList<>(list.getSelectionModel().getSelectedItems())));
        up.setOnAction(e -> move(-1));
        down.setOnAction(e -> move(1));
        clear.setOnAction(e -> list.getItems().clear());

        VBox side = new VBox(8, add, remove, up, down, clear);
        side.setPadding(new Insets(0, 0, 0, 10));
        for (Node n : side.getChildren()) {
            Button b = (Button) n;
            b.setMaxWidth(Double.MAX_VALUE);
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        side.setMinWidth(Region.USE_PREF_SIZE);

        bookmarks = new CheckBox("Add a bookmark for each file (each file's own bookmarks nest under it)");

        BorderPane pane = new BorderPane();
        pane.setCenter(list);
        pane.setRight(side);
        pane.setBottom(bookmarks);
        BorderPane.setMargin(bookmarks, new Insets(10, 0, 0, 0));
        return pane;
    }

    @Override
    protected void onAction() {
        List<File> files = List.copyOf(list.getItems());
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

    private void addFiles(List<File> files) {
        if (files.isEmpty()) return;
        int added = 0;
        for (File f : files) {
            File abs = f.getAbsoluteFile();
            if (!list.getItems().contains(abs)) {
                list.getItems().add(abs);
                added++;
            }
        }
        int skipped = files.size() - added;
        ui.setStatus(list.getItems().size() + " file(s)" + (skipped > 0 ? " (" + skipped + " duplicate(s) skipped)" : ""));
    }

    private void move(int delta) {
        ObservableList<File> items = list.getItems();
        int i = list.getSelectionModel().getSelectedIndex();
        int j = i + delta;
        if (i < 0 || j < 0 || j >= items.size()) return;
        File f = items.remove(i);
        items.add(j, f);
        list.getSelectionModel().clearAndSelect(j);
    }

    private void onDragOver(DragEvent e) {
        if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
        e.consume();
    }

    private void onDragDropped(DragEvent e) {
        List<File> pdfs = e.getDragboard().hasFiles()
                ? e.getDragboard().getFiles().stream().filter(f -> f.getName().toLowerCase().endsWith(".pdf")).toList()
                : List.of();
        addFiles(pdfs);
        e.setDropCompleted(!pdfs.isEmpty());
        e.consume();
    }
}
