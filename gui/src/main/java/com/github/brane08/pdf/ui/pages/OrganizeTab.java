package com.github.brane08.pdf.ui.pages;

import com.github.brane08.pdf.core.PdfFiles;
import com.github.brane08.pdf.core.PdfOps;
import com.github.brane08.pdf.ui.Ui;
import javafx.geometry.Bounds;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Tab;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.io.File;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Visual page editor: thumbnails of one PDF, multi-select, drag to reorder, rotate, delete,
 * duplicate, undo; saves everything in one pass via {@link PdfOps#editPages}.
 */
public final class OrganizeTab extends Tab {

    private static final String DRAG_TOKEN = "pdft-pages";
    private static final KeyCombination UNDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination REDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    private static final KeyCombination REDO_Y = new KeyCodeCombination(KeyCode.Y, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination SELECT_ALL = new KeyCodeCombination(KeyCode.A, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination DUPLICATE = new KeyCodeCombination(KeyCode.D, KeyCombination.SHORTCUT_DOWN);

    private final Ui ui;
    private final PageModel model = new PageModel();
    private final FlowPane grid = new FlowPane(10, 10);
    private final ScrollPane scroll = new ScrollPane(grid);
    private final Map<PageModel.Page, PageTile> tiles = new IdentityHashMap<>();
    private final Label summary = new Label("Open a PDF, or drop one here.");
    private final Slider zoom = new Slider(80, Thumbnails.MAX_PX, 140);
    private final Button save = new Button("Save…");
    private final Button undo = new Button("Undo");
    private final Button redo = new Button("Redo");
    private final List<Button> needSelection;
    private Thumbnails thumbs;
    private File file;
    private int insertAt = -1;
    private boolean thumbnailsScheduled;

    public OrganizeTab(Ui ui) {
        super("Organize");
        this.ui = ui;
        setClosable(false);

        Button open = new Button("Open…");
        Button left = new Button("⟲ Rotate left");
        Button right = new Button("⟳ Rotate right");
        Button dup = new Button("Duplicate");
        Button delete = new Button("Delete");
        Button all = new Button("Select all");
        needSelection = List.of(left, right, dup, delete);
        tip(left, "Rotate selected pages counter-clockwise (Shift+R)");
        tip(right, "Rotate selected pages clockwise (R)");
        tip(dup, "Insert a copy after each selected page (Ctrl+D)");
        tip(delete, "Remove selected pages (Delete)");
        tip(undo, "Ctrl+Z");
        tip(redo, "Ctrl+Shift+Z");
        open.setOnAction(e -> chooseAndOpen());
        left.setOnAction(e -> model.rotateSelected(-90));
        right.setOnAction(e -> model.rotateSelected(90));
        dup.setOnAction(e -> model.duplicateSelected());
        delete.setOnAction(e -> delete());
        undo.setOnAction(e -> model.undo());
        redo.setOnAction(e -> model.redo());
        all.setOnAction(e -> model.selectAll());
        save.setDefaultButton(true);
        save.setOnAction(e -> save());
        zoom.setPrefWidth(120);
        zoom.valueProperty().addListener((o, a, b) -> refresh());
        tip(zoom, "Thumbnail size");

        // wraps onto more rows in a narrow window; a single HBox would squeeze the labels to "…"
        FlowPane toolbar = new FlowPane(20, 8, group(open), group(left, right), group(dup, delete),
                group(undo, redo, all), group(new Label("Size"), zoom));

        grid.setPadding(new Insets(12));
        grid.setStyle("-fx-background-color: #ececec;");
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #ececec; -fx-background-color: #ececec;");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        grid.minHeightProperty().bind(scroll.heightProperty().subtract(4)); // whole area is a drop/click target

        grid.setOnMouseClicked(e -> {
            if (e.getTarget() == grid) model.clearSelection();
            scroll.requestFocus();
        });
        grid.setOnDragOver(this::onDragOver);
        grid.setOnDragDropped(this::onDragDropped);
        grid.setOnDragExited(e -> setInsertAt(-1));
        scroll.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);

        HBox bottom = new HBox(12, summary, Ui.spacer(), save);
        bottom.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label hint = new Label("Click to select, Ctrl/Shift+click for more. Drag pages to reorder.");
        hint.setStyle("-fx-opacity: 0.75;");
        VBox root = new VBox(10, hint, toolbar, scroll, bottom);
        root.setPadding(new Insets(12));
        setContent(root);

        scroll.vvalueProperty().addListener((o, a, b) -> scheduleThumbnails());
        scroll.viewportBoundsProperty().addListener((o, a, b) -> scheduleThumbnails());
        grid.heightProperty().addListener((o, a, b) -> scheduleThumbnails());
        model.setOnChange(this::refresh);
        refresh();
    }

    /** Controls that stay together on one toolbar row. */
    private static HBox group(Node... controls) {
        HBox box = new HBox(8, controls);
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return box;
    }

    private static void tip(javafx.scene.control.Control c, String text) {
        c.setTooltip(new Tooltip(text));
    }

    // ---- open / save -----------------------------------------------------------------------

    private void chooseAndOpen() {
        if (!confirmDiscard()) return;
        File f = ui.chooseOpen("Open PDF to organize");
        if (f != null) open(f);
    }

    /** Asks before unsaved changes are thrown away; true if it is fine to go ahead. */
    public boolean confirmDiscard() {
        return !model.isModified() || ui.confirm("Discard unsaved page changes to " + file.getName() + "?");
    }

    /** Loads {@code f} into the editor (also used by tests and after saving). */
    public void open(File f) {
        Thumbnails next;
        try {
            PdfFiles.checkEditable(f.toPath(), ""); // fail now rather than on Save
            next = new Thumbnails(f);
        } catch (IOException | PdfFiles.PasswordException e) {
            ui.error("Can't open " + f.getName() + ": " + Ui.describe(e));
            return;
        }
        closeDocument();
        thumbs = next;
        file = f.getAbsoluteFile();
        tiles.clear();
        model.load(thumbs.pageCount());
        ui.setStatus("Opened " + f.getName());
    }

    private void save() {
        if (file == null) {
            ui.info("Open a PDF first.");
            return;
        }
        if (!model.isModified()) {
            ui.info("No changes to save.");
            return;
        }
        File out = ui.chooseSave("Save organized PDF", Ui.suggestName(file, "organized"));
        if (out != null) saveTo(out);
    }

    /** Writes the edited document to {@code out} and reopens it. */
    void saveTo(File out) {
        File in = file;
        List<PdfOps.PageEdit> edits = model.edits();
        // the whole editor is locked: open(out) below would discard edits made during the save
        ui.run("Saving…", () -> {
            PdfOps.editPages(in.toPath(), edits, out.toPath());
            return "Saved " + out.getName();
        }, () -> open(out), getContent());
    }

    /** Releases the open document (call on exit). */
    public void closeDocument() {
        if (thumbs != null) {
            try {
                thumbs.close();
            } catch (IOException ignored) {
                // nothing useful to do on exit
            }
            thumbs = null;
        }
    }

    public PageModel model() {
        return model;
    }

    // ---- view ------------------------------------------------------------------------------

    private void refresh() {
        double size = zoom.getValue();
        List<PageModel.Page> pages = model.pages();
        java.util.Set<PageModel.Page> live = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        live.addAll(pages);
        tiles.keySet().retainAll(live);
        Node[] nodes = new Node[pages.size()];
        for (int i = 0; i < pages.size(); i++) {
            PageTile t = tiles.computeIfAbsent(pages.get(i), this::newTile);
            t.update(size, model.isSelected(pages.get(i)), i + 1);
            t.setInsertMark(-1);
            nodes[i] = t;
        }
        grid.getChildren().setAll(nodes);
        insertAt = -1;
        scheduleThumbnails();

        int sel = model.selection().size();
        boolean loaded = file != null;
        needSelection.forEach(b -> b.setDisable(sel == 0));
        undo.setDisable(!model.canUndo());
        redo.setDisable(!model.canRedo());
        save.setDisable(!loaded);
        if (loaded) {
            summary.setText(file.getName() + " — " + pages.size() + " page(s)"
                    + (sel > 0 ? ", " + sel + " selected" : "")
                    + (model.isModified() ? " — unsaved changes" : ""));
        }
    }

    /** Coalesces the many triggers into one pass, after the next layout. */
    private void scheduleThumbnails() {
        if (thumbnailsScheduled) return;
        thumbnailsScheduled = true;
        Platform.runLater(() -> {
            thumbnailsScheduled = false;
            updateThumbnails();
        });
    }

    /** Loads thumbnails for the tiles within a screen of the viewport and drops the others. */
    private void updateThumbnails() {
        double view = scroll.getViewportBounds().getHeight();
        if (thumbs == null || view <= 0) return;
        grid.applyCss();
        grid.layout();
        double top = scroll.getVvalue() * Math.max(0, grid.getHeight() - view);
        for (Node node : grid.getChildren()) {
            PageTile t = (PageTile) node;
            javafx.geometry.Bounds b = t.getBoundsInParent();
            if (b.getHeight() <= 0) continue; // not laid out yet; a later trigger will come
            if (b.getMaxY() >= top - view && b.getMinY() <= top + 2 * view) {
                if (t.show()) thumbs.request(t.page.source(), t::wanted, t::setImage);
            } else {
                t.hide();
            }
        }
    }

    /** How many tiles currently hold a thumbnail (for tests). */
    long loadedThumbnails() {
        return grid.getChildren().stream().filter(n -> ((PageTile) n).hasImage()).count();
    }

    private PageTile newTile(PageModel.Page p) {
        PageTile t = new PageTile(p);
        t.setAspect(thumbs.aspect(p.source()));
        t.setOnMouseClicked(e -> {
            if (!e.isStillSincePress()) return;
            model.click(p, e.isShortcutDown(), e.isShiftDown());
            scroll.requestFocus();
            e.consume();
        });
        t.setOnDragDetected(e -> {
            model.ensureSelected(p);
            Dragboard db = t.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent c = new ClipboardContent();
            c.putString(DRAG_TOKEN);
            db.setContent(c);
            SnapshotParameters sp = new SnapshotParameters();
            sp.setFill(Color.TRANSPARENT);
            db.setDragView(t.snapshot(sp, null));
            e.consume();
        });
        t.setOnDragDone(e -> setInsertAt(-1));
        return t;
    }

    // ---- drag and drop ---------------------------------------------------------------------

    private void onDragOver(DragEvent e) {
        Dragboard db = e.getDragboard();
        if (DRAG_TOKEN.equals(db.getString()) && e.getGestureSource() != null) {
            e.acceptTransferModes(TransferMode.MOVE);
            setInsertAt(insertionIndex(grid.sceneToLocal(e.getSceneX(), e.getSceneY())));
        } else if (db.hasFiles() && db.getFiles().stream().anyMatch(OrganizeTab::isPdf)) {
            e.acceptTransferModes(TransferMode.COPY);
        }
        e.consume();
    }

    private void onDragDropped(DragEvent e) {
        Dragboard db = e.getDragboard();
        boolean ok = false;
        if (DRAG_TOKEN.equals(db.getString()) && insertAt >= 0) {
            int target = insertAt;
            setInsertAt(-1);
            model.moveSelectedTo(target);
            ok = true;
        } else if (db.hasFiles()) {
            File f = db.getFiles().stream().filter(OrganizeTab::isPdf).findFirst().orElse(null);
            if (f != null && confirmDiscard()) {
                open(f);
                ok = true;
            }
        }
        e.setDropCompleted(ok);
        e.consume();
    }

    private static boolean isPdf(File f) {
        return f.getName().toLowerCase().endsWith(".pdf");
    }

    /**
     * Where a drop at {@code pt} (grid coordinates) inserts, in reading order: the number of
     * tiles that come before the point (rows above, or same row and further left).
     */
    int insertionIndex(Point2D pt) {
        List<Node> kids = grid.getChildren();
        int index = 0;
        for (Node n : kids) {
            Bounds b = n.getBoundsInParent();
            boolean rowAbove = b.getMaxY() < pt.getY();
            boolean sameRowLeft = pt.getY() >= b.getMinY() && pt.getY() <= b.getMaxY() && b.getCenterX() < pt.getX();
            if (rowAbove || sameRowLeft) index++;
        }
        return index;
    }

    private void setInsertAt(int index) {
        if (index == insertAt) return;
        List<Node> kids = grid.getChildren();
        if (insertAt >= 0) markAt(kids, insertAt, false);
        insertAt = index;
        if (index >= 0) markAt(kids, index, true);
    }

    private static void markAt(List<Node> kids, int index, boolean on) {
        if (kids.isEmpty()) return;
        if (index < kids.size()) ((PageTile) kids.get(index)).setInsertMark(on ? 0 : -1);
        else ((PageTile) kids.get(kids.size() - 1)).setInsertMark(on ? 1 : -1);
    }

    // ---- keyboard --------------------------------------------------------------------------

    private void onKey(KeyEvent e) {
        if (getContent().isDisabled()) return; // a focused node may still get keys while saving
        if (UNDO.match(e)) model.undo();
        else if (REDO.match(e) || REDO_Y.match(e)) model.redo();
        else if (SELECT_ALL.match(e)) model.selectAll();
        else if (DUPLICATE.match(e)) model.duplicateSelected();
        else if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) delete();
        else if (e.getCode() == KeyCode.R && !e.isShortcutDown()) model.rotateSelected(e.isShiftDown() ? -90 : 90);
        else if (e.getCode() == KeyCode.ESCAPE) model.clearSelection();
        else return;
        e.consume();
    }

    private void delete() {
        try {
            model.deleteSelected();
        } catch (IllegalStateException ex) {
            ui.info(ex.getMessage() + ".");
        }
    }
}
