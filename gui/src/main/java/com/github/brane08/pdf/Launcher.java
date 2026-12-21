package com.github.brane08.pdf;

/**
 * Entry point that does not extend Application, so system properties set here
 * are in place before the JavaFX toolkit starts.
 */
public class Launcher {

    public static void main(String[] args) {
        applyUiScale(args);
        PdfToolsApp.main(args);
    }

    /** HiDPI on Linux/GTK: `--scale=2` arg or UI_SCALE env (e.g. 1.5, 2) sets glass.gtk.uiScale. */
    private static void applyUiScale(String[] args) {
        if (System.getProperty("glass.gtk.uiScale") != null) return;
        String scale = System.getenv("UI_SCALE");
        for (String a : args) {
            if (a.startsWith("--scale=")) scale = a.substring("--scale=".length());
        }
        if (scale != null && !scale.isBlank()) System.setProperty("glass.gtk.uiScale", scale.trim());
    }
}
