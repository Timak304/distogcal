package fr.fonkisoft.distogcal.ui;

import java.time.Instant;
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
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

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
    /** True while the user is connected to a calendar (buttons are usable). */
    private boolean connected;

    /** Result of a load: the Distorama state and its comparison with Google Calendar. */
    public record LoadResult(List<DistoDate> distoState, List<DayGroup> groups) {
    }

    /**
     * Initialize the controller. Events are not loaded here: see {@link #createLoadTask()}.
     */
    public void init(EventMatcher eventMatcher,
                     CalendarManager calendarManager,
                     String calendarId, String calendarName) {
        this.eventMatcher = eventMatcher;
        this.calendarManager = calendarManager;
        this.distoramaFetcher = new DistoramaFetcher();
        setCalendar(calendarId, calendarName);
    }

    /**
     * Set the authenticated calendar.
     */
    public void setCalendar(String calendarId, String calendarName) {
        this.calendarId = calendarId;
        this.connected = true;
        calendarLabel.setText(calendarName != null ? "Calendar: " + calendarName : "");
        setStatus("Connected", "connected");
        syncButton.setDisable(false);
        refreshButton.setDisable(false);
        logoutButton.setVisible(true);
        infoLabel.setText("Loading events...");
    }

    /**
     * Create the task that fetches the Distorama events and compares them to Google Calendar.
     * It runs off the JavaFX thread and reports its steps through its message;
     * give its result to {@link #showResult(LoadResult)} once it has succeeded.
     */
    public Task<LoadResult> createLoadTask() {
        return new Task<>() {
            @Override
            protected LoadResult call() throws Exception {
                updateMessage("Fetching Distorama events...");
                List<DistoDate> distoState = distoramaFetcher.fetch();

                List<Event> gcalEvents = null;
                if (calendarId != null) {
                    updateMessage("Reading Google Calendar events...");
                    YearMonth currentMonth = YearMonth.now();
                    gcalEvents = calendarManager.fetchMonthEvents(
                            calendarId, currentMonth.atDay(1), currentMonth.atEndOfMonth());
                }

                updateMessage("Comparing events...");
                List<DistoDate> prevState = ConfigManager.get().getDistorama().getState();
                return new LoadResult(distoState, eventMatcher.matchEvents(distoState, gcalEvents, prevState));
            }
        };
    }

    /**
     * Display the result of a load task.
     */
    public void showResult(LoadResult result) {
        currentDistoState = result.distoState();
        currentGroups = result.groups();

        eventsContainer.getChildren().clear();
        for (DayGroup group : currentGroups) {
            buildDayGroup(group);
        }

        if (currentGroups.isEmpty()) {
            infoLabel.setText("No events found for this month.");
        } else {
            infoLabel.setText(currentGroups.size() + " day(s) loaded.");
        }
    }

    /**
     * Reload the events in the background, keeping the window responsive.
     */
    private void loadEvents() {
        setBusy(true);
        infoLabel.setText("Loading events...");

        Task<LoadResult> task = createLoadTask();
        task.messageProperty().addListener((_, _, message) -> infoLabel.setText(message));
        task.setOnSucceeded(_ -> {
            showResult(task.getValue());
            setBusy(false);
        });
        task.setOnFailed(_ -> {
            setBusy(false);
            handleError("Could not load the events", task.getException());
        });
        Ui.runInBackground(task);
    }

    /** Disable the actions while a background operation is running. */
    private void setBusy(boolean busy) {
        boolean disabled = busy || !connected;
        syncButton.setDisable(disabled);
        refreshButton.setDisable(disabled);
    }

    /**
     * Update the status badge: the style class is one of the badge states of the stylesheet.
     */
    private void setStatus(String text, String styleClass) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().removeAll("connected", "error");
        if (styleClass != null) {
            statusLabel.getStyleClass().add(styleClass);
        }
    }

    /**
     * Show an error: status badge, info line and a dialog.
     */
    public void handleError(String header, Throwable error) {
        setStatus("Error", "error");
        infoLabel.setText(header + ": " + (error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName()));
        ErrorDialog.show(statusLabel.getScene().getWindow(), header, error);
    }

    /**
     * Build the UI for a day group.
     */
    private void buildDayGroup(DayGroup group) {
        VBox dayBox = new VBox(4);
        dayBox.getStyleClass().add("day-box");

        // Day title
        Label titleLabel = new Label(group.getTitle());
        titleLabel.getStyleClass().add("day-title");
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
        eventBox.getStyleClass().add("event-row");
        // Row color is given by the state (see the stylesheet)
        switch (event.getState()) {
            case NEW -> eventBox.getStyleClass().add("new");
            case CHANGED -> eventBox.getStyleClass().add("changed");
            case DELETED -> eventBox.getStyleClass().add("deleted");
            default -> { }
        }

        // Checkbox
        CheckBox cb = new CheckBox();
        cb.setSelected(event.isSelected());
        cb.selectedProperty().addListener((_, _, val) -> event.setSelected(val));
        
        VBox previousBox = createEventCell(event.getPrevDesc(), event.getPrevDetails());
        VBox currentBox = createEventCell(event.getDesc(), event.getDetails());
        VBox gcalBox = createEventCell(event.getGcalDesc(), event.getGcalDetails());

        // State indicator
        Label stateLabel = new Label(event.getState().toString());
        stateLabel.getStyleClass().add("state-chip");
        stateLabel.setMinWidth(Region.USE_PREF_SIZE);

        eventBox.getChildren().addAll(cb, previousBox, currentBox, gcalBox, stateLabel);

        return eventBox;
    }
    
    private VBox createEventCell(String desc, String fullDetails) {
        // The three cells (previous / current / Google Calendar) share the row width equally
        VBox eventBox = new VBox();
        eventBox.setMinWidth(0);
        eventBox.setPrefWidth(300);
        HBox.setHgrow(eventBox, Priority.ALWAYS);
        Label descLabel = new Label(desc);
        descLabel.getStyleClass().add("event-desc");
        descLabel.setWrapText(true);
        String details = fullDetails;
        if (fullDetails != null && fullDetails.length() > 500) {
            details = fullDetails.substring(0, 500) + "...";
        }
        Label detailsLabel = new Label(details);
        detailsLabel.setWrapText(true);
        detailsLabel.getStyleClass().add("event-details");
        if (fullDetails != null && fullDetails.length() > 500) {
            detailsLabel.setTooltip(new Tooltip(fullDetails));
        }
        eventBox.getChildren().addAll(descLabel, detailsLabel);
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

        // Collect selected events
        List<MatchedEvent> selected = new ArrayList<>();
        for (DayGroup group : currentGroups) {
            for (MatchedEvent event : group.getEvents()) {
                if (event.isSelected()) {
                    selected.add(event);
                }
            }
        }

        // Sync in the background
        setBusy(true);
        infoLabel.setText("Syncing " + selected.size() + " event(s)...");
        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() throws Exception {
                return calendarManager.sync(calendarId, selected);
            }
        };
        task.setOnSucceeded(_ -> {
            infoLabel.setText("Synced " + task.getValue() + " event(s) to Google Calendar.");
            saveState();
            setBusy(false);
        });
        task.setOnFailed(_ -> {
            setBusy(false);
            handleError("Could not sync the events", task.getException());
        });
        Ui.runInBackground(task);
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
        connected = false;
        setStatus("Not connected", null);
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

    @FXML
    private void onChooseCalendar() {
        // TODO
        throw new RuntimeException("Not implemented");
    }

}
