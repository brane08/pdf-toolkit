package com.github.brane08.pdf.ui;

import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.control.ChoiceBox;

import java.util.prefs.Preferences;

/** Light and dark looks (AtlantaFX Cupertino); the choice is remembered between runs. */
public final class Themes {

    private static final String SYSTEM = "System";
    private static final String LIGHT = "Light";
    private static final String DARK = "Dark";

    private static final Preferences PREFS = Preferences.userNodeForPackage(Themes.class);

    private Themes() {}

    /** A theme picker, with the remembered theme applied. */
    public static ChoiceBox<String> picker() {
        ChoiceBox<String> box = new ChoiceBox<>();
        box.getItems().addAll(SYSTEM, LIGHT, DARK);
        String saved = PREFS.get("theme", SYSTEM);
        box.setValue(box.getItems().contains(saved) ? saved : SYSTEM);
        apply(box.getValue());
        box.valueProperty().addListener((o, was, now) -> {
            PREFS.put("theme", now);
            apply(now);
        });
        Platform.getPreferences().colorSchemeProperty().addListener((o, was, now) -> {
            if (SYSTEM.equals(box.getValue())) apply(SYSTEM);
        });
        return box;
    }

    private static void apply(String choice) {
        boolean dark = DARK.equals(choice)
                || SYSTEM.equals(choice) && Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        var theme = dark ? new CupertinoDark() : new CupertinoLight();
        Application.setUserAgentStylesheet(theme.getUserAgentStylesheet());
    }
}
