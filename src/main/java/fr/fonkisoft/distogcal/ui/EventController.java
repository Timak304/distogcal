package fr.fonkisoft.distogcal.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import com.google.api.services.calendar.model.Event;

import fr.fonkisoft.distogcal.calendar.CalendarManager;
import fr.fonkisoft.distogcal.config.Config.DistoDate;
import fr.fonkisoft.distogcal.config.ConfigManager;
import fr.fonkisoft.distogcal.distorama.DistoramaFetcher;
import fr.fonkisoft.distogcal.distorama.EventMatcher;
import fr.fonkisoft.distogcal.model.DayGroup;
import fr.fonkisoft.distogcal.model.MatchedEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Controller for the main event view.
 */
public class EventController {

    @FXML
    private Label statusLabel;
    @FXML
    private Button syncButton;
    @FXML
    private Button refreshButton;
    @FXML
    private Button logoutButton;
    @FXML
    private Button calendarButton;
    @FXML
    private Label calendarLabel;
    @FXML
    private VBox eventsContainer;
    @FXML
    private Label infoLabel;

    private EventMatcher eventMatcher;
    private CalendarManager calendarManager;
    private String calendarId;
    private List<DayGroup> currentGroups;
    List<DistoDate> currentDistoState;
    private DistoramaFetcher distoramaFetcher;

    /**
     * Initialize the controller.
     */
    public void init(EventMatcher eventMatcher,
                     CalendarManager calendarManager,
                     String calendarId, String calendarName) {
        this.eventMatcher = eventMatcher;
        this.calendarManager = calendarManager;
        this.distoramaFetcher = new DistoramaFetcher();
        setCalendar(calendarId, calendarName);
        loadEvents();
    }

    /**
     * Set the authenticated calendar ID and start loading events.
     */
    public void setCalendar(String calendarId, String calendarName) {
        this.calendarId = calendarId;
        calendarLabel.setText(calendarName != null ? "Calendar: " + calendarName : "");
        statusLabel.setText("Connected");
        statusLabel.setStyle("-fx-text-fill: green;");
        syncButton.setDisable(false);
        refreshButton.setDisable(false);
        logoutButton.setVisible(true);
        infoLabel.setText("Loading events...");
    }

    /**
     * Load events from Distorama and match against GCal.
     */
    private void loadEvents() {
        eventsContainer.getChildren().clear();

        try {
            // Fetch current distorama events
            currentDistoState = distoramaFetcher.fetch();

            // Get current month range
            YearMonth currentMonth = java.time.YearMonth.now();
            LocalDate monthStart = currentMonth.atDay(1);
            LocalDate monthEnd = currentMonth.atEndOfMonth();

            // Fetch GCal events for the month
            List<Event> gcalEvents = null;
            if (calendarId != null) {
                gcalEvents = calendarManager.fetchMonthEvents(calendarId, monthStart, monthEnd);
            }

            // Load previous state for comparison
            List<DistoDate> prevState = ConfigManager.get().getDistorama().getState();

            // Match events
            currentGroups = eventMatcher.matchEvents(currentDistoState, gcalEvents, prevState);

            // Build UI
            for (DayGroup group : currentGroups) {
                buildDayGroup(group);
            }

            if (currentGroups.isEmpty()) {
                infoLabel.setText("No events found for this month.");
            } else {
                infoLabel.setText(currentGroups.size() + " day(s) loaded.");
            }

        } catch (Exception e) {
            e.printStackTrace();
            infoLabel.setText("Error loading events: " + e.getMessage());
            statusLabel.setText("Error");
            statusLabel.setStyle("-fx-text-fill: red;");
        }
    }

    /**
     * Build the UI for a day group.
     */
    private void buildDayGroup(DayGroup group) {
        VBox dayBox = new VBox(4);
        dayBox.setPadding(new Insets(5, 0, 5, 0));

        // Day title
        Label titleLabel = new Label(group.getTitle());
        titleLabel.setFont(Font.font("SansSerif", FontWeight.BOLD, 16));
        titleLabel.setStyle("-fx-padding: 5 0 5 0;");
        dayBox.getChildren().add(titleLabel);

        // Events
        for (MatchedEvent event : group.getEvents()) {
            HBox eventBox = buildEventRow(event);
            dayBox.getChildren().add(eventBox);
        }

        eventsContainer.getChildren().add(dayBox);
    }

    /**
     * Build a single event row with checkbox and comparison info.
     */
    private HBox buildEventRow(MatchedEvent event) {
        HBox eventBox = new HBox(10);
        eventBox.setPadding(new Insets(3, 5, 3, 10));

        // Background color based on state
        String bgColor;
        switch (event.getState()) {
            case NEW -> bgColor = "#d4edda";
            case CHANGED -> bgColor = "#cce5ff";
            case DELETED -> bgColor = "#f8d7da";
            default -> bgColor = "transparent";
        }
        // Gray bottom border between rows
        eventBox.setStyle("-fx-background-color: " + bgColor + "; -fx-border-color: #ddd; -fx-border-width: 0 0 1 0;");
        
        // Checkbox
        CheckBox cb = new CheckBox();
        cb.setSelected(event.isSelected());
        cb.selectedProperty().addListener((_, _, val) -> event.setSelected(val));
        
        VBox previousBox = createEventCell(event.getPrevDesc(), event.getPrevDetails());
        VBox currentBox = createEventCell(event.getDesc(), event.getDetails());
        VBox gcalBox = createEventCell(event.getGcalDesc(), event.getGcalDetails());

        // State indicator
        Label stateLabel = new Label(event.getState().toString());
        stateLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: gray;");

        eventBox.getChildren().addAll(cb, previousBox, currentBox, gcalBox, stateLabel);

        return eventBox;
    }
    
    private VBox createEventCell(String desc, String fullDetails) {
        VBox eventBox = new VBox();
        Label descLabel = new Label(desc);
        descLabel.setWrapText(true);
        descLabel.setPrefWidth(400);
        String details = fullDetails;
        if (fullDetails != null && fullDetails.length() > 500) {
            details = fullDetails.substring(0, 500) + "...";
        }
        Label detailsLabel = new Label(details);
        detailsLabel.setWrapText(true);
        detailsLabel.setPrefWidth(400);
        detailsLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: gray;");
        if (fullDetails != null && fullDetails.length() > 500) {
            detailsLabel.setTooltip(new Tooltip(fullDetails));
        }
        eventBox.getChildren().addAll(descLabel, detailsLabel);
        HBox.setHgrow(descLabel, Priority.ALWAYS);
        HBox.setHgrow(detailsLabel, Priority.ALWAYS);
        return eventBox;
    }

    /**
     * Sync selected events to Google Calendar.
     */
    @FXML
    private void onSync() {
        if (currentGroups == null || currentGroups.isEmpty()) {
            infoLabel.setText("No events to sync.");
            return;
        }

        try {
            // Collect selected events
            List<MatchedEvent> selected = new ArrayList<>();
            for (DayGroup group : currentGroups) {
                for (MatchedEvent event : group.getEvents()) {
                    if (event.isSelected()) {
                        selected.add(event);
                    }
                }
            }

            // Sync
            int count = calendarManager.sync(calendarId, selected);

            infoLabel.setText("Synced " + count + " event(s) to Google Calendar.");

            // Save state
            saveState();

        } catch (Exception e) {
            handleSyncError(e);
        }
    }

    /**
     * Refresh events from Distorama.
     */
    @FXML
    private void onRefresh() {
        infoLabel.setText("Refreshing...");
        loadEvents();
    }

    /**
     * Logout and clear saved credentials.
     */
    @FXML
    private void onLogout() {
        ConfigManager.get().getAuthent().setAccessToken(null);
        ConfigManager.get().getAuthent().setRefreshToken(null);
        ConfigManager.save();
        statusLabel.setText("Not connected");
        statusLabel.setStyle("-fx-text-fill: gray;");
        syncButton.setDisable(true);
        refreshButton.setDisable(true);
        logoutButton.setVisible(false);
        calendarLabel.setText("");
        calendarId = null;
        eventsContainer.getChildren().clear();
        infoLabel.setText("Logged out. Please connect your Google account.");
    }

    /**
     * Save current state to config.
     */
    private void saveState() {
        ConfigManager.get().getDistorama().setLastFetch(Instant.now().toString());
        ConfigManager.get().getDistorama().setModifiedDate(distoramaFetcher.getLastModified());
        ConfigManager.get().getDistorama().setState(currentDistoState);
        ConfigManager.save();
    }

    /**
     * Handle sync errors.
     */
    private void handleSyncError(Exception e) {
        String msg = e.getMessage();
        if (msg != null && msg.contains("401")) {
            infoLabel.setText("Authentication error. Please re-authenticate.");
            statusLabel.setText("Auth error");
            statusLabel.setStyle("-fx-text-fill: red;");
        } else {
            infoLabel.setText("Error: " + (msg != null ? msg : "Unknown error"));
        }
    }

    @FXML
    private void onChooseCalendar() {
        // TODO
        throw new RuntimeException("Not implemented");
    }

}
