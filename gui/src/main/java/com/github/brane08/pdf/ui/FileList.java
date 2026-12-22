package com.github.brane08.pdf.ui;

import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** An ordered list of input files with Add/Remove/Up/Down buttons; accepts dropped files. */
final class FileList extends BorderPane {

    private final Ui ui;
    private final FileChooser.ExtensionFilter filter;
    private final ListView<File> list = new ListView<>();

    FileList(Ui ui, FileChooser.ExtensionFilter filter, String chooserTitle) {
        this.ui = ui;
        this.filter = filter;
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(File f, boolean empty) {
                super.updateItem(f, empty);
                setText(empty || f == null ? null : f.getName() + "   (" + f.getParent() + ")");
            }
        });
        list.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        list.setOnDragDropped(e -> {
            List<File> dropped = e.getDragboard().hasFiles()
                    ? e.getDragboard().getFiles().stream().filter(this::accepts).toList() : List.of();
            add(dropped);
            e.setDropCompleted(!dropped.isEmpty());
            e.consume();
        });

        Button add = new Button("Add…");
        Button remove = new Button("Remove");
        Button up = new Button("Up");
        Button down = new Button("Down");
        Button clear = new Button("Clear");
        add.setOnAction(e -> add(ui.chooseOpenMany(chooserTitle, filter)));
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
        setCenter(list);
        setRight(side);
    }

    List<File> files() {
        return List.copyOf(list.getItems());
    }

    private boolean accepts(File f) {
        String name = f.getName().toLowerCase();
        return filter.getExtensions().stream().anyMatch(x -> name.endsWith(x.substring(1).toLowerCase()));
    }

    private void add(List<File> files) {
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
}
