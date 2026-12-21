package com.github.brane08.pdf.ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * A tab with a short description, a body and a right-aligned primary action.
 * Subclasses call {@link #build()} at the end of their constructor, after their own fields are
 * initialised (calling body() from this constructor would run before them).
 */
abstract class ToolTab extends Tab {

    protected final Ui ui;
    protected final Button action;

    private final String description;

    ToolTab(Ui ui, String title, String description, String actionText) {
        super(title);
        this.ui = ui;
        this.description = description;
        setClosable(false);
        action = new Button(actionText);
        action.setDefaultButton(true);
        action.setOnAction(e -> onAction());
    }

    protected final void build() {
        Label desc = new Label(description);
        desc.setWrapText(true);
        desc.setStyle("-fx-opacity: 0.75;");
        Node body = body();
        VBox.setVgrow(body, Priority.ALWAYS);
        HBox bottom = new HBox(Ui.spacer(), action);
        VBox root = new VBox(12, desc, body, bottom);
        root.setPadding(new Insets(12));
        setContent(root);
    }

    protected abstract Node body();

    protected abstract void onAction();
}
