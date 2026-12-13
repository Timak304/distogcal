package fr.fonkisoft.distogcal.ui;

import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Splash screen shown while the application authenticates and loads the events.
 * It displays the current step, fed by the message of the running background task.
 */
public class SplashScreen {

    private final Stage stage = new Stage(StageStyle.TRANSPARENT);
    private final Label statusLabel = new Label("Starting...");

    public SplashScreen() {
        Image logo = new Image(getClass().getResourceAsStream("/calendar.png"));
        ImageView icon = new ImageView(logo);
        icon.setFitWidth(64);
        icon.setFitHeight(64);
        icon.setPreserveRatio(true);
        icon.setSmooth(true);
        Rectangle iconClip = new Rectangle(64, 64);
        iconClip.setArcWidth(18);
        iconClip.setArcHeight(18);
        icon.setClip(iconClip);

        Label title = new Label("DistoGCal");
        title.getStyleClass().add("splash-title");

        Label subtitle = new Label("Distorama to Google Calendar");
        subtitle.getStyleClass().add("splash-subtitle");

        ProgressBar progress = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        progress.setPrefWidth(300);

        statusLabel.getStyleClass().add("splash-status");
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(340);
        statusLabel.setAlignment(Pos.CENTER);
        statusLabel.setMinHeight(36);

        VBox card = new VBox(12, icon, title, subtitle, progress, statusLabel);
        card.getStyleClass().add("splash-card");
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(28, 30, 22, 30));

        // The outer padding leaves room for the drop shadow of the card
        StackPane root = new StackPane(card);
        root.getStyleClass().add("splash-root");
        root.setPadding(new Insets(20));

        Scene scene = new Scene(root, 420, 320);
        scene.setFill(Color.TRANSPARENT);
        Ui.applyTheme(scene);

        stage.setTitle("DistoGCal");
        stage.getIcons().add(logo);
        stage.setScene(scene);
    }

    public void show() {
        stage.show();
        stage.centerOnScreen();
    }

    public void close() {
        stage.close();
    }

    /** The splash window, to use as owner of dialogs displayed while it is visible. */
    public Window getWindow() {
        return stage;
    }

    public void setStatus(String message) {
        statusLabel.setText(message);
    }

    /** Display the messages of the task (updateMessage) as they come. */
    public void follow(Task<?> task) {
        task.messageProperty().addListener((_, _, message) -> {
            if (message != null && !message.isEmpty()) {
                statusLabel.setText(message);
            }
        });
    }
}
