package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfFiles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;

/** Shared window state and helpers for the tool tabs. */
public final class Ui {

    /** Work that may throw; run off the FX thread. */
    @FunctionalInterface
    public interface Job {
        String run() throws Exception; // returns the status text on success
    }

    private final Stage stage;
    private final Label status = new Label("Ready.");
    private File lastDir;

    public Ui(Stage stage) {
        this.stage = stage;
    }

    public Label status() {
        return status;
    }

    public void setStatus(String text) {
        status.setText(text);
    }

    // ---- file dialogs --------------------------------------------------------------------

    public List<File> chooseOpenMany(String title, FileChooser.ExtensionFilter filter) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(filter);
        if (lastDir != null && lastDir.isDirectory()) fc.setInitialDirectory(lastDir);
        List<File> files = fc.showOpenMultipleDialog(stage);
        if (files != null && !files.isEmpty()) lastDir = files.get(0).getParentFile();
        return files == null ? List.of() : files;
    }

    public File chooseOpen(String title) {
        return remember(pdfChooser(title).showOpenDialog(stage));
    }

    public File chooseOpen(String title, FileChooser.ExtensionFilter filter) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(filter);
        if (lastDir != null && lastDir.isDirectory()) fc.setInitialDirectory(lastDir);
        return remember(fc.showOpenDialog(stage));
    }

    public File chooseSave(String title, String initialName) {
        FileChooser fc = pdfChooser(title);
        fc.setInitialFileName(initialName);
        return remember(fc.showSaveDialog(stage));
    }

    public File chooseDir(String title) {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle(title);
        if (lastDir != null && lastDir.isDirectory()) dc.setInitialDirectory(lastDir);
        File d = dc.showDialog(stage);
        if (d != null) lastDir = d;
        return d;
    }

    private FileChooser pdfChooser(String title) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files", "*.pdf"));
        if (lastDir != null && lastDir.isDirectory()) fc.setInitialDirectory(lastDir);
        return fc;
    }

    private File remember(File f) {
        if (f != null) lastDir = f.getParentFile();
        return f;
    }

    /** Suggested output name next to the input: {@code report.pdf -> report-<suffix>.pdf}. */
    public static String suggestName(File input, String suffix) {
        String n = input.getName();
        String base = n.toLowerCase().endsWith(".pdf") ? n.substring(0, n.length() - 4) : n;
        return base + "-" + suffix + ".pdf";
    }

    // ---- background work -----------------------------------------------------------------

    /** Runs {@code job} on a virtual thread; reports success in the status bar, failure in a dialog. */
    public void run(String busyText, Job job, Node... disableWhileRunning) {
        run(busyText, job, null, disableWhileRunning);
    }

    /** As {@link #run(String, Job, Node...)}, then calls {@code onSuccess} on the FX thread. */
    public void run(String busyText, Job job, Runnable onSuccess, Node... disableWhileRunning) {
        status.setText(busyText);
        for (Node n : disableWhileRunning) n.setDisable(true);
        Thread.ofVirtual().start(() -> {
            String done = null;
            Throwable error = null;
            try {
                done = job.run();
            } catch (Exception | Error ex) { // e.g. StackOverflowError on malformed input
                error = ex;
            }
            String ok = done;
            Throwable err = error;
            Platform.runLater(() -> {
                for (Node n : disableWhileRunning) n.setDisable(false);
                if (err == null) {
                    status.setText(ok);
                    if (onSuccess != null) onSuccess.run();
                } else {
                    status.setText("Failed");
                    error(describe(err));
                }
            });
        });
    }

    /** Text for an error dialog. */
    public static String describe(Throwable t) {
        String message = t.getMessage() != null ? t.getMessage() : t.toString();
        if (t instanceof PdfFiles.PasswordException) message += "\n\nRemove the protection in the Security tab first.";
        return message;
    }

    public void error(String message) {
        Alert a = new Alert(Alert.AlertType.ERROR, message);
        a.initOwner(stage);
        a.showAndWait();
    }

    public boolean confirm(String message) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, message);
        a.initOwner(stage);
        return a.showAndWait().filter(b -> b == javafx.scene.control.ButtonType.OK).isPresent();
    }

    public void info(String message) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, message);
        a.initOwner(stage);
        a.showAndWait();
    }

    // ---- layout --------------------------------------------------------------------------

    public static final FileChooser.ExtensionFilter PDF = new FileChooser.ExtensionFilter("PDF files", "*.pdf");
    public static final FileChooser.ExtensionFilter FONTS =
            new FileChooser.ExtensionFilter("Fonts", "*.ttf", "*.otf", "*.TTF", "*.OTF");

    /** A text field plus "Browse…" button for one file; also accepts a dropped file. */
    public final class FileField extends HBox {
        private final TextField text = new TextField();
        private final FileChooser.ExtensionFilter filter;

        FileField(String browseTitle, FileChooser.ExtensionFilter filter, String prompt) {
            super(8);
            this.filter = filter;
            Button browse = new Button("Browse…");
            browse.setMinWidth(Region.USE_PREF_SIZE);
            browse.setOnAction(e -> {
                File f = chooseOpen(browseTitle, filter);
                if (f != null) text.setText(f.getAbsolutePath());
            });
            text.setPromptText(prompt);
            HBox.setHgrow(text, Priority.ALWAYS);
            getChildren().addAll(text, browse);
            setOnDragOver(e -> {
                if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            });
            setOnDragDropped(e -> {
                boolean ok = false;
                for (File f : e.getDragboard().getFiles()) {
                    if (accepts(f)) {
                        text.setText(f.getAbsolutePath());
                        ok = true;
                        break;
                    }
                }
                e.setDropCompleted(ok);
                e.consume();
            });
        }

        private boolean accepts(File f) {
            String n = f.getName().toLowerCase();
            return filter.getExtensions().stream().anyMatch(ext -> n.endsWith(ext.substring(1).toLowerCase()));
        }

        public javafx.beans.property.StringProperty textProperty() {
            return text.textProperty();
        }

        public boolean isBlank() {
            return text.getText().isBlank();
        }

        /** The chosen file, or null after telling the user one is needed. */
        public File require(String what) {
            String t = text.getText().strip();
            if (t.isEmpty()) {
                info("Choose " + what + " first.");
                return null;
            }
            File f = new File(t);
            if (!f.isFile()) {
                error("Not a file: " + t);
                return null;
            }
            return f;
        }
    }

    public FileField fileField(String browseTitle) {
        return new FileField(browseTitle, PDF, "Choose or drop a PDF");
    }

    public FileField fileField(String browseTitle, FileChooser.ExtensionFilter filter, String prompt) {
        return new FileField(browseTitle, filter, prompt);
    }

    /** Two-column label/control form. */
    public static GridPane form(Object... labelControlPairs) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        g.setPadding(new Insets(4, 0, 0, 0));
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints controls = new ColumnConstraints();
        controls.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(labels, controls);
        for (int i = 0, row = 0; i < labelControlPairs.length; i += 2, row++) {
            Object label = labelControlPairs[i];
            Node control = (Node) labelControlPairs[i + 1];
            if (label != null) g.add(new Label((String) label), 0, row);
            g.add(control, 1, row);
        }
        return g;
    }

    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
