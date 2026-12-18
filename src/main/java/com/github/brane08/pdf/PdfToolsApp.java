package com.github.brane08.pdf;

import javafx.application.Application;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PdfToolsApp extends Application {

    private final ListView<File> list = new ListView<>();
    private final Label status = new Label("Add PDFs or drop them here.");
    private File lastDir;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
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
        VBox.setVgrow(list, Priority.ALWAYS);

        Button add = new Button("Add…");
        Button remove = new Button("Remove");
        Button up = new Button("Up");
        Button down = new Button("Down");
        Button clear = new Button("Clear");
        Button merge = new Button("Merge…");
        merge.setDefaultButton(true);

        add.setOnAction(e -> addFiles(stage));
        remove.setOnAction(e -> list.getItems().removeAll(new ArrayList<>(list.getSelectionModel().getSelectedItems())));
        up.setOnAction(e -> move(-1));
        down.setOnAction(e -> move(1));
        clear.setOnAction(e -> list.getItems().clear());
        merge.setOnAction(e -> merge(stage));

        VBox side = new VBox(8, add, remove, up, down, clear);
        side.setPadding(new Insets(0, 0, 0, 10));
        for (var n : side.getChildren()) ((Button) n).setMaxWidth(Double.MAX_VALUE);
        for (Button b : List.of(add, remove, up, down, clear, merge)) b.setMinWidth(Region.USE_PREF_SIZE);
        side.setMinWidth(Region.USE_PREF_SIZE);

        HBox bottom = new HBox(12, status, spacer(), merge);
        bottom.setPadding(new Insets(10, 0, 0, 0));

        BorderPane root = new BorderPane();
        root.setCenter(list);
        root.setRight(side);
        root.setBottom(bottom);
        root.setPadding(new Insets(12));

        stage.setTitle("PDF Tools");
        stage.setScene(new Scene(root, 760, 480));
        stage.show();
    }

    private static Region spacer() {
        var r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private void addFiles(Stage stage) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Select PDFs");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files", "*.pdf"));
        if (lastDir != null) fc.setInitialDirectory(lastDir);
        List<File> files = fc.showOpenMultipleDialog(stage);
        if (files != null && !files.isEmpty()) {
            int added = addUnique(files);
            lastDir = files.get(0).getParentFile();
            status.setText(list.getItems().size() + " file(s)" + skippedNote(files.size() - added));
        }
    }

    private int addUnique(List<File> files) {
        int added = 0;
        for (File f : files) {
            File abs = f.getAbsoluteFile();
            if (!list.getItems().contains(abs)) {
                list.getItems().add(abs);
                added++;
            }
        }
        return added;
    }

    private static String skippedNote(int skipped) {
        return skipped > 0 ? " (" + skipped + " duplicate(s) skipped)" : "";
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
        boolean ok = false;
        if (e.getDragboard().hasFiles()) {
            List<File> pdfs = e.getDragboard().getFiles().stream()
                    .filter(f -> f.getName().toLowerCase().endsWith(".pdf"))
                    .toList();
            int added = addUnique(pdfs);
            ok = !pdfs.isEmpty();
            status.setText(list.getItems().size() + " file(s)" + skippedNote(pdfs.size() - added));
        }
        e.setDropCompleted(ok);
        e.consume();
    }

    private void merge(Stage stage) {
        List<File> files = List.copyOf(list.getItems());
        if (files.size() < 2) {
            new Alert(Alert.AlertType.INFORMATION, "Add at least two PDFs.").showAndWait();
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Save merged PDF");
        fc.setInitialFileName("merged.pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files", "*.pdf"));
        if (lastDir != null) fc.setInitialDirectory(lastDir);
        File out = fc.showSaveDialog(stage);
        if (out == null) return;

        status.setText("Merging…");
        Thread.ofVirtual().start(() -> {
            try {
                PDFMergerUtility m = new PDFMergerUtility();
                m.setDestinationFileName(out.getAbsolutePath());
                for (File f : files) m.addSource(f);
                m.mergeDocuments(IOUtils.createMemoryOnlyStreamCache());
                javafx.application.Platform.runLater(() -> status.setText("Saved " + out.getName()));
            } catch (Exception ex) {
                javafx.application.Platform.runLater(() -> {
                    status.setText("Failed");
                    new Alert(Alert.AlertType.ERROR, String.valueOf(ex.getMessage())).showAndWait();
                });
            }
        });
    }
}
