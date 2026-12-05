package fr.fonkisoft.distogcal;

import java.io.IOException;
import java.util.List;

import com.google.api.services.calendar.model.CalendarListEntry;

import fr.fonkisoft.distogcal.calendar.CalendarManager;
import fr.fonkisoft.distogcal.config.Config.Authent;
import fr.fonkisoft.distogcal.config.ConfigManager;
import fr.fonkisoft.distogcal.distorama.EventMatcher;
import fr.fonkisoft.distogcal.oauth.OAuthManager;
import fr.fonkisoft.distogcal.ui.EventController;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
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
 * Handles OAuth authentication and bootstraps the JavaFX UI.
 *
 * Usage:
 * 1. Place oauth-config.json in the working directory with your Google OAuth credentials
 * 2. Run with: mvn javafx:run
 */
public class DistoGCalApp extends Application {

//    static {
//        // Configure JUL logging to write to distogcal.log in the working directory
//        try {
//            FileHandler fh = new FileHandler("distogcal.log", 0, 1, true);
//            fh.setEncoding("UTF-8");
//            fh.setFormatter(new SimpleFormatter());
//            Logger logger = Logger.getLogger("com.distogcal");
//            logger.setLevel(Level.INFO);
//            logger.addHandler(fh);
//            Logger.getLogger("").addHandler(fh);
//        } catch (Exception e) {
//            System.err.println("Failed to configure logging: " + e.getMessage());
//        }
//    }

    private OAuthManager oauthManager;
    private EventMatcher eventMatcher;
    private CalendarManager calendarManager;
    private EventController mainController;

    @Override
    public void start(Stage primaryStage) {
        try {
            // Load OAuth credentials from file or dialog
            Authent authent = ConfigManager.get().getAuthent();
            eventMatcher = new EventMatcher();
            oauthManager = new OAuthManager();
            calendarManager = new CalendarManager(oauthManager);
            
            if (authent.getClientId() == null) {
                String[] credentials = showCredentialDialog(primaryStage);
                if (credentials == null) {
                    return;
                }
                else {
                    authent.setClientId(credentials[0]);
                    authent.setClientSecret(credentials[1]);
                    ConfigManager.save();
                }
            }
    
            if (authent.getAccessToken() == null) {
                oauthManager.performAuth();
            }
            if (authent.getCalendarId() == null) {
                chooseCalendar();
            }
            
            // Create the main UI
            createMainUI();
        } catch (Exception e) {
            e.printStackTrace();
            String message = e.getClass().getName() + ":\n" + e.getMessage();
            Throwable cause = getRootCause(e);
            if (e != cause) {
                message += "\n\n" + cause.getClass().getName() + ":\n" + cause.getMessage();
            }
            showErrorDialog(message);
        }
    }
    
    private Throwable getRootCause(Throwable throwable) {
        if (throwable.getCause() == null || throwable.getCause() == throwable) {
            return throwable;
        }
        else {
            return getRootCause(throwable.getCause());
        }
    }

    /**
     * Show a dialog for entering Google OAuth credentials.
     */
    private String[] showCredentialDialog(Stage primaryStage) {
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

    private void chooseCalendar() throws IOException {
        // List calendars for selection
        List<CalendarListEntry> calendars = calendarManager.getCalendarList().stream()
                .filter(cal -> cal.getAccessRole().equals("owner"))
                .toList();

        // Select calendar
        if (calendars != null && !calendars.isEmpty()) {
            if (calendars.size() == 1) {
                CalendarListEntry cal = calendars.get(0);
                setCalendar(cal.getId(), cal.getSummary());
            } else {
                showCalendarSelection(calendars);
            }
        }
    }

    /**
     * Create the main application UI.
     * @throws IOException 
     */
    private void createMainUI() throws IOException {
        // Create a placeholder calendar service for init

        FXMLLoader loader = new FXMLLoader(getClass().getResource("event-view.fxml"));
        javafx.scene.Parent root = loader.load();

        Authent authent = ConfigManager.get().getAuthent();
        mainController = loader.getController();
        mainController.init(eventMatcher, calendarManager, authent.getCalendarId(), authent.getCalendarName());

        Scene scene = new Scene(root, 900, 700);
        Stage stage = new Stage();
        stage.setTitle("DistoGCal");
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/calendar.png")));
        stage.setScene(scene);
        stage.show();
    }

    /**
     * Set the calendar and load events.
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
        dialog.setTitle("Choose Calendar");
        dialog.setHeaderText("Select the Google Calendar to sync:");
        dialog.setContentText("Calendar:");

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

    /**
     * Show an error dialog.
     */
    private void showErrorDialog(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText("An error occurred");
        alert.setContentText(message);
        alert.showAndWait();
    }

    @Override
    public void stop() {
        if (oauthManager != null) {
            oauthManager.revoke();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
