package com.github.brane08.pdf.ui.pages;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** One thumbnail in the grid: image (rotated by the pending edit) and a caption. */
final class PageTile extends VBox {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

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
        placeholder.getStyleClass().add("placeholder");
        image.getStyleClass().add("thumbnail");
        box.getChildren().addAll(placeholder, image);
        box.setAlignment(Pos.CENTER);
        caption.getStyleClass().add("caption");
        marker.getChildren().add(box);
        setAlignment(Pos.CENTER);
        setSpacing(4);
        getChildren().addAll(marker, caption);
        getStyleClass().add("page-tile");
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
        pseudoClassStateChanged(SELECTED, selected);
    }

    /** -1 = none, 0 = insertion line before this tile, 1 = after it. */
    void setInsertMark(int where) {
        marker.getStyleClass().removeAll("insert-before", "insert-after");
        if (where >= 0) marker.getStyleClass().add(where == 0 ? "insert-before" : "insert-after");
    }
}
