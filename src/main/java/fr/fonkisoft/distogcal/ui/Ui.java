package fr.fonkisoft.distogcal.ui;

import java.util.Objects;

import javafx.concurrent.Task;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;

/**
 * Small UI helpers shared by the windows and dialogs.
 */
public final class Ui {

    private static final String THEME = Objects
            .requireNonNull(Ui.class.getResource("/fr/fonkisoft/distogcal/dark-theme.css"), "dark-theme.css not found")
            .toExternalForm();

    private Ui() {
    }

    /** Apply the dark theme to a scene. */
    public static void applyTheme(Scene scene) {
        if (!scene.getStylesheets().contains(THEME)) {
            scene.getStylesheets().add(THEME);
        }
    }

    /** Apply the dark theme to a dialog (dialogs have their own scene). */
    public static void applyTheme(DialogPane pane) {
        if (!pane.getStylesheets().contains(THEME)) {
            pane.getStylesheets().add(THEME);
        }
    }

    /** Run a task on a daemon thread, so it never blocks the JavaFX thread nor the application exit. */
    public static void runInBackground(Task<?> task) {
        Thread thread = new Thread(task, "distogcal-worker");
        thread.setDaemon(true);
        thread.start();
    }
}
