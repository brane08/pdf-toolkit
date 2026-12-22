package com.github.brane08.pdf.ui.pages;

import com.github.brane08.pdf.ui.Ui;
import javafx.application.Platform;
import javafx.scene.Scene;
import java.util.List;
import java.util.ArrayList;
import javafx.scene.text.Text;
import javafx.scene.control.Labeled;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Organize tab end to end. Needs a display (e.g. under xvfb-run); skipped without one. */
@Timeout(60)
class OrganizeTabTest {

    @TempDir Path tmp;

    @BeforeAll
    static void toolkit() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (RuntimeException e) {
            Assumptions.abort("no display: " + e.getMessage());
        }
        assertTrue(started.await(20, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static <T> T fx(Callable<T> call) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(call.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    private static void await(String what, BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 200; i++) {
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(50);
        }
        throw new AssertionError("timed out waiting for " + what);
    }

    /** Buttons and labels showing something other than their full text. */
    private static List<String> truncated(Node node, List<String> found) {
        if (node instanceof Labeled labeled && labeled.getText() != null) {
            for (Node child : labeled.getChildrenUnmodifiable()) {
                if (child instanceof Text shown && shown.isVisible() && !shown.getText().equals(labeled.getText())) {
                    found.add(labeled.getText() + " -> " + shown.getText());
                }
            }
        }
        if (node instanceof Parent parent) parent.getChildrenUnmodifiable().forEach(c -> truncated(c, found));
        return found;
    }

    @Test
    void openEditSaveAndGuardUnsavedChanges() throws Exception {
        Path in = tmp.resolve("in.pdf");
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < 100; i++) d.addPage(new PDPage());
            d.save(in.toFile());
        }
        Stage stage = fx(Stage::new);
        OrganizeTab tab = fx(() -> {
            OrganizeTab t = new OrganizeTab(new Ui(stage));
            stage.setScene(new Scene(new TabPane(t), 600, 400));
            stage.show();
            t.open(in.toFile());
            return t;
        });
        try {
            await("thumbnails", () -> tab.loadedThumbnails() > 0);
            Thread.sleep(300);
            long loaded = fx(tab::loadedThumbnails);
            assertTrue(loaded < 50, "only tiles near the screen are rendered, got " + loaded);

            // a narrow window wraps the toolbar; no label may be cut short
            fx(() -> {
                stage.setWidth(600);
                return null;
            });
            Thread.sleep(300);
            assertEquals(List.of(), fx(() -> truncated(tab.getContent(), new ArrayList<>())));

            fx(() -> {
                assertTrue(tab.confirmDiscard(), "nothing to discard yet");
                tab.model().click(tab.model().pages().get(0), false, false);
                tab.model().rotateSelected(90);
                return null;
            });

            // the question is modal: ask from the FX thread, then answer it
            CompletableFuture<Boolean> discard = new CompletableFuture<>();
            Platform.runLater(() -> discard.complete(tab.confirmDiscard()));
            await("the dialog", () -> Window.getWindows().size() > 1);
            fx(() -> {
                for (Window w : java.util.List.copyOf(Window.getWindows())) {
                    if (w != stage && w.getScene().getRoot() instanceof DialogPane pane) {
                        ((Button) pane.lookupButton(ButtonType.CANCEL)).fire();
                    }
                }
                return null;
            });
            assertFalse(discard.get(10, TimeUnit.SECONDS), "Cancel keeps the edits");

            File out = tmp.resolve("out.pdf").toFile();
            fx(() -> {
                tab.saveTo(out);
                return null;
            });
            await("save and reopen", () -> out.isFile() && !tab.model().isModified());
            try (PDDocument d = Loader.loadPDF(out)) {
                assertEquals(100, d.getNumberOfPages());
                assertEquals(90, d.getPage(0).getRotation());
            }
        } finally {
            fx(() -> {
                tab.closeDocument();
                stage.close();
                return null;
            });
        }
    }
}
