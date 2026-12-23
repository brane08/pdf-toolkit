package com.github.brane08.pdf;

import com.github.brane08.pdf.ui.ImagesTab;
import com.github.brane08.pdf.ui.InterleaveTab;
import com.github.brane08.pdf.ui.MergeTab;
import com.github.brane08.pdf.ui.MetaTab;
import com.github.brane08.pdf.ui.OverlayTab;
import com.github.brane08.pdf.ui.PagesTab;
import com.github.brane08.pdf.ui.RotateTab;
import com.github.brane08.pdf.ui.SecurityTab;
import com.github.brane08.pdf.ui.SplitTab;
import com.github.brane08.pdf.ui.StampTab;
import com.github.brane08.pdf.ui.Themes;
import com.github.brane08.pdf.ui.Ui;
import com.github.brane08.pdf.ui.pages.OrganizeTab;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

public class PdfToolsApp extends Application {

    private OrganizeTab organize;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Ui ui = new Ui(stage);
        organize = new OrganizeTab(ui);
        TabPane tabs = new TabPane(
                new MergeTab(ui), organize, new SplitTab(ui), new PagesTab(ui),
                new RotateTab(ui), new InterleaveTab(ui), new StampTab(ui), new OverlayTab(ui),
                new MetaTab(ui), new ImagesTab(ui), new SecurityTab(ui));

        BorderPane root = new BorderPane();
        root.setCenter(tabs);
        HBox bottom = new HBox(8, ui.status(), Ui.spacer(), new Label("Theme"), Themes.picker());
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(6, 12, 8, 12));
        root.setBottom(bottom);

        stage.setTitle("PDF Tools");
        Scene scene = new Scene(root, 1040, 680);
        scene.getStylesheets().add(Ui.class.getResource("app.css").toExternalForm());
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            if (!organize.confirmDiscard()) e.consume();
        });
        stage.show();
    }

    @Override
    public void stop() {
        if (organize != null) organize.closeDocument();
    }
}
