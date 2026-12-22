package com.github.brane08.pdf.ui.pages;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** One thumbnail in the grid: image (rotated by the pending edit) and a caption. */
final class PageTile extends VBox {

    private static final String BASE = "-fx-padding: 6; -fx-background-radius: 6; -fx-border-radius: 6; "
            + "-fx-border-width: 2; ";
    private static final String NORMAL = BASE + "-fx-border-color: transparent; -fx-background-color: transparent;";
    private static final String SELECTED = BASE + "-fx-border-color: #3d7fd9; -fx-background-color: #dde9fa;";
    private static final String MARK_BEFORE = "-fx-border-color: transparent transparent transparent #e0661a; "
            + "-fx-border-width: 0 0 0 4; -fx-border-insets: 0 0 0 -5;";
    private static final String MARK_AFTER = "-fx-border-color: transparent #e0661a transparent transparent; "
            + "-fx-border-width: 0 4 0 0; -fx-border-insets: 0 -5 0 0;";

    final PageModel.Page page;
    private final ImageView image = new ImageView();
    private final Region placeholder = new Region();
    private final StackPane box = new StackPane();
    private final Label caption = new Label();
    private final StackPane marker = new StackPane();
    private double aspect = 0.75;

    PageTile(PageModel.Page page) {
        this.page = page;
        image.setPreserveRatio(true);
        image.setSmooth(true);
        placeholder.setStyle("-fx-background-color: white; -fx-border-color: #c8c8c8;");
        box.getChildren().addAll(placeholder, image);
        box.setAlignment(Pos.CENTER);
        caption.setStyle("-fx-font-size: 11px;");
        marker.getChildren().add(box);
        setAlignment(Pos.CENTER);
        setSpacing(4);
        getChildren().addAll(marker, caption);
        setStyle(NORMAL);
    }

    /** True while this tile is on or near the screen and should hold its thumbnail. */
    private volatile boolean wanted;

    boolean wanted() {
        return wanted;
    }

    /** Marks the tile as on screen; returns true if its thumbnail still has to be requested. */
    boolean show() {
        if (wanted) return false;
        wanted = true;
        return true;
    }

    /** Lets go of the thumbnail once the tile is far off screen. */
    void hide() {
        wanted = false;
        image.setImage(null);
        placeholder.setVisible(true);
    }

    boolean hasImage() {
        return image.getImage() != null;
    }

    void setImage(javafx.scene.image.Image img) {
        image.setImage(img);
        placeholder.setVisible(false);
        // shadow so white pages stand out from the background
        image.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 4, 0, 0, 1);");
    }

    void setAspect(double aspect) {
        this.aspect = aspect;
    }

    /** Lays out for a square cell of {@code size} px and refreshes state from the page. */
    void update(double size, boolean selected, int position) {
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        image.setFitWidth(size);
        image.setFitHeight(size);
        // An image fitting the square still fits after a quarter turn; only the placeholder
        // (shown until the thumbnail arrives) needs its sides swapped.
        boolean sideways = page.rotation() % 180 == 90;
        double w = aspect >= 1 ? size : size * aspect;
        double h = aspect >= 1 ? size / aspect : size;
        image.setRotate(page.rotation());
        placeholder.setMaxSize(sideways ? h : w, sideways ? w : h);
        String rot = page.rotation() == 0 ? "" : "  ↻" + page.rotation() + "°";
        caption.setText(position + "  (p. " + (page.source() + 1) + ")" + rot);
        setStyle(selected ? SELECTED : NORMAL);
    }

    /** -1 = none, 0 = insertion line before this tile, 1 = after it. */
    void setInsertMark(int where) {
        marker.setStyle(where < 0 ? "" : where == 0 ? MARK_BEFORE : MARK_AFTER);
    }
}
