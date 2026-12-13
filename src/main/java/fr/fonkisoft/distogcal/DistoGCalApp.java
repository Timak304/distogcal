package fr.fonkisoft.distogcal;

import java.io.IOException;
import java.util.List;

import com.google.api.services.calendar.model.CalendarListEntry;

import fr.fonkisoft.distogcal.calendar.CalendarManager;
import fr.fonkisoft.distogcal.config.Config.Authent;
import fr.fonkisoft.distogcal.config.ConfigManager;
import fr.fonkisoft.distogcal.distorama.EventMatcher;
import fr.fonkisoft.distogcal.oauth.OAuthManager;
import fr.fonkisoft.distogcal.ui.ErrorDialog;
import fr.fonkisoft.distogcal.ui.EventController;
import fr.fonkisoft.distogcal.ui.SplashScreen;
import fr.fonkisoft.distogcal.ui.Ui;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Main entry point for the DistoGCal desktop application.
 * Shows a splash screen while it authenticates to Google and loads the events,
 * then opens the main window.
 *
 * Run with: mvn javafx:run
 */
public class DistoGCalApp extends Application {

    /** Result of the connection step: the Calendar service and, if no calendar is chosen yet, the candidates. */
    private record Connection(CalendarManager manager, List<CalendarListEntry> calendars) {
    }

    private Stage primaryStage;
    private SplashScreen splash;
    private OAuthManager oauthManager;
    private EventMatcher eventMatcher;
    private CalendarManager calendarManager;
    private EventController mainController;

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        try {
            Authent authent = ConfigManager.get().getAuthent();
            eventMatcher = new EventMatcher();
            oauthManager = new OAuthManager();

            // Load OAuth credentials from the config or from a dialog
            if (authent.getClientId() == null) {
                String[] credentials = showCredentialDialog();
                if (credentials == null) {
                    return;
                }
                authent.setClientId(credentials[0]);
                authent.setClientSecret(credentials[1]);
                ConfigManager.save();
            }

            splash = new SplashScreen();
            splash.show();
            connect();
        } catch (Exception e) {
            fail("Could not start DistoGCal", e);
        }
    }

    /**
     * Authenticate to Google (stored credential, or browser sign-in) and, if needed, list the calendars.
     * Runs in the background so the splash screen stays alive while the browser is open.
     */
    private void connect() {
        Authent authent = ConfigManager.get().getAuthent();
        boolean needsSignIn = authent.getRefreshToken() == null || authent.getRefreshToken().isEmpty();
        boolean needsCalendar = authent.getCalendarId() == null;

        splash.setStatus("Connecting to Google...");
        Task<Connection> task = new Task<>() {
            @Override
            protected Connection call() throws Exception {
                updateMessage(needsSignIn
                        ? "Waiting for your Google sign-in in the browser..."
                        : "Connecting to Google...");
                // Loads the stored credential, or runs the interactive authentication if none is stored
                CalendarManager manager = new CalendarManager(oauthManager);

                List<CalendarListEntry> calendars = null;
                if (needsCalendar) {
                    updateMessage("Fetching your calendars...");
                    calendars = manager.getCalendarList().stream()
                            .filter(cal -> "owner".equals(cal.getAccessRole()))
                            .toList();
                }
                return new Connection(manager, calendars);
            }
        };
        splash.follow(task);
        task.setOnSucceeded(_ -> {
            Connection connection = task.getValue();
            calendarManager = connection.manager();
            if (connection.calendars() != null) {
                chooseCalendar(connection.calendars());
            }
            showMainWindow();
        });
        task.setOnFailed(_ -> fail("Could not connect to Google", task.getException()));
        Ui.runInBackground(task);
    }

    /**
     * Build the main window, load the events behind the splash screen, then show the window.
     */
    private void showMainWindow() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("event-view.fxml"));
            Parent root = loader.load();

            Authent authent = ConfigManager.get().getAuthent();
            mainController = loader.getController();
            mainController.init(eventMatcher, calendarManager, authent.getCalendarId(), authent.getCalendarName());

            Scene scene = new Scene(root, 1000, 720);
            Ui.applyTheme(scene);
            primaryStage.setTitle("DistoGCal");
            primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/calendar.png")));
            primaryStage.setScene(scene);

            Task<EventController.LoadResult> task = mainController.createLoadTask();
            splash.follow(task);
            task.setOnSucceeded(_ -> {
                mainController.showResult(task.getValue());
                openMainWindow();
            });
            task.setOnFailed(_ -> {
                // Still open the window (Refresh / Logout remain usable), and report the error over it
                openMainWindow();
                mainController.handleError("Could not load the events", task.getException());
            });
            Ui.runInBackground(task);
        } catch (IOException e) {
            fail("Could not create the main window", e);
        }
    }

    /** Show the main window, then close the splash (never the other way round: the app exits with its last window). */
    private void openMainWindow() {
        primaryStage.show();
        splash.close();
    }

    /**
     * Report a fatal startup error in a dialog, then exit.
     */
    private void fail(String header, Throwable error) {
        ErrorDialog.show(splash != null ? splash.getWindow() : null, header, error);
        if (splash != null) {
            splash.close();
        }
        Platform.exit();
    }

    /**
     * Show a dialog for entering Google OAuth credentials.
     */
    private String[] showCredentialDialog() {
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Google OAuth Setup");
        dialog.setHeaderText("Enter your Google OAuth credentials");

        TextField clientIdField = new TextField();
        clientIdField.setPromptText("Client ID (e.g., xxx.apps.googleusercontent.com)");
        clientIdField.setMaxWidth(400);

        TextField clientSecretField = new TextField();
        clientSecretField.setPromptText("Client Secret");
        clientSecretField.setMaxWidth(400);

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));
        content.getChildren().addAll(
                new Label("Client ID:"),
                clientIdField,
                new Label("Client Secret:"),
                clientSecretField,
                new Label("Get these from Google Cloud Console > Credentials")
        );
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Ui.applyTheme(dialog.getDialogPane());

        dialog.setResultConverter(buttonType -> {
            if (buttonType == ButtonType.OK) {
                String id = clientIdField.getText();
                String secret = clientSecretField.getText();
                if (id != null && !id.isEmpty() && secret != null && !secret.isEmpty()) {
                    return new String[]{id, secret};
                }
            }
            return null;
        });

        String[] result = dialog.showAndWait().orElse(null);
        if (result == null) {
            Platform.exit();
        }
        return result;
    }

    private void chooseCalendar(List<CalendarListEntry> calendars) {
        if (calendars.isEmpty()) {
            return;
        }
        if (calendars.size() == 1) {
            CalendarListEntry cal = calendars.get(0);
            setCalendar(cal.getId(), cal.getSummary());
        } else {
            showCalendarSelection(calendars);
        }
    }

    /**
     * Set the calendar and save it in the config.
     */
    private void setCalendar(String calendarId, String calendarName) {
        Authent authent = ConfigManager.get().getAuthent();
        authent.setCalendarId(calendarId);
        authent.setCalendarName(calendarName);
        ConfigManager.save();
        if (mainController != null) {
            mainController.setCalendar(calendarId, calendarName);
        }
    }

    /**
     * Show calendar selection dialog.
     */
    private void showCalendarSelection(List<CalendarListEntry> calendars) {
        ObservableList<String> names = FXCollections.observableArrayList(
                calendars.stream().map(CalendarListEntry::getSummary).toList());

        ChoiceDialog<String> dialog = new ChoiceDialog<>(names.get(0), names);
        dialog.initOwner(splash.getWindow());
        dialog.setTitle("Choose Calendar");
        dialog.setHeaderText("Select the Google Calendar to sync:");
        dialog.setContentText("Calendar:");
        Ui.applyTheme(dialog.getDialogPane());

        dialog.showAndWait().ifPresent(name -> {
            var selected = calendars.stream()
                    .filter(c -> c.getSummary().equals(name))
                    .findFirst()
                    .orElse(null);
            if (selected != null) {
                setCalendar(selected.getId(), selected.getSummary());
            }
        });
    }

    public static void main(String[] args) {
        launch(args);
    }
}
