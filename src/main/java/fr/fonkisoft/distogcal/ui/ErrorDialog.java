package fr.fonkisoft.distogcal.ui;

import java.io.PrintWriter;
import java.io.StringWriter;

import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;

import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;
import javafx.stage.Window;

/**
 * Error dialog with a readable message and the technical details in an expandable area.
 */
public final class ErrorDialog {

    private ErrorDialog() {
    }

    /**
     * Show an error dialog and wait for it to be closed. Must be called on the JavaFX thread.
     *
     * @param owner  window the dialog belongs to (may be null)
     * @param header what the application was doing when the error happened
     * @param error  the error
     */
    public static void show(Window owner, String header, Throwable error) {
        error.printStackTrace();

        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Error");
        alert.setHeaderText(header);
        alert.setContentText(isAuthenticationError(error)
                ? "Google authentication failed. Please log in again (restart the application to sign in)."
                : describe(error));

        TextArea details = new TextArea(stackTrace(error));
        details.setEditable(false);
        details.setWrapText(false);
        details.setPrefRowCount(10);
        details.setPrefColumnCount(60);
        alert.getDialogPane().setExpandableContent(details);

        Ui.applyTheme(alert.getDialogPane());
        alert.showAndWait();
    }

    /** True if the error (or one of its causes) means the Google credentials are no longer valid. */
    public static boolean isAuthenticationError(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof TokenResponseException) {
                return true;
            }
            if (t instanceof GoogleJsonResponseException g && g.getStatusCode() == 401) {
                return true;
            }
            if (t.getMessage() != null && t.getMessage().contains("invalid_grant")) {
                return true;
            }
        }
        return false;
    }

    private static String describe(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
        if (root != error && error.getMessage() != null && !error.getMessage().equals(message)) {
            message = error.getMessage() + "\n\n" + message;
        }
        return message;
    }

    private static String stackTrace(Throwable error) {
        StringWriter writer = new StringWriter();
        error.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }
}
