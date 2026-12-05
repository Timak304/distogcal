package fr.fonkisoft.distogcal.calendar;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.CalendarListEntry;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import com.google.api.services.calendar.model.Events;

import fr.fonkisoft.distogcal.config.ConfigManager;
import fr.fonkisoft.distogcal.model.MatchedEvent;
import fr.fonkisoft.distogcal.oauth.OAuthManager;
import fr.fonkisoft.distogcal.utils.LocationNormalizer;
import fr.fonkisoft.distogcal.utils.TimeParser;

/**
 * Manages sync of distorama events to Google Calendar.
 */
public class CalendarManager {

    private static final String SOURCE_LINE = "\n\nSource : https://distorama.neocities.org/\n";
    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    
    private Calendar calendar;
    private OAuthManager oauthManager;

    public CalendarManager(OAuthManager oauthManager) {
        calendar = createCalendarService();
        this.oauthManager = oauthManager;
    }
    
    /**
     * Sync selected events to Google Calendar.
     * Creates new events or updates existing ones.
     *
     * @param gcal      Google Calendar service instance
     * @param calendarId the calendar to sync to
     * @param events     list of matched events (only selected ones are synced)
     * @return           number of events synced
     */
    public int sync(String calendarId, List<MatchedEvent> events) throws IOException {
        int count = 0;
        for (MatchedEvent event : events) {
            if (!event.isSelected()) continue;

            TimeParser.ParsedDetails parsed = TimeParser.parse(event.getDetails(), LocalDate.parse(event.getDate()));

            Event gcalEvent = new Event();

            // Start
            String startDateTimeStr = event.getDate() + "T" +
                    String.format("%02d:%02d:00", parsed.getStartTime().getHour(), parsed.getStartTime().getMinute());
            gcalEvent.setStart(new EventDateTime()
                    .setDateTime(new DateTime(startDateTimeStr))
                    .setTimeZone(ZONE.getId()));

            // End
            String endDateTimeStr = event.getDate() + "T" +
                    String.format("%02d:%02d:00", parsed.getEndTime().getHour(), parsed.getEndTime().getMinute());
            gcalEvent.setEnd(new EventDateTime()
                    .setDateTime(new DateTime(endDateTimeStr))
                    .setTimeZone(ZONE.getId()));

            // Location
            gcalEvent.setLocation(parsed.getLocation());

            // Summary
            gcalEvent.setSummary(event.getDesc());

            // Description
            String description = parsed.getDescription();
            if (description == null) description = "";
            description += SOURCE_LINE;
            gcalEvent.setDescription(description);

            if (event.getGcalEventId() != null && !event.getGcalEventId().isEmpty()) {
                // Update existing
                gcalEvent.setId(event.getGcalEventId());
                calendar.events().update(calendarId, event.getGcalEventId(), gcalEvent).execute();
            } else {
                // Create new
                gcalEvent = calendar.events().insert(calendarId, gcalEvent).execute();
                event.setGcalEventId(gcalEvent.getId());
            }
            count++;
        }
        return count;
    }

    /**
     * Fetch current month's events from Google Calendar for comparison.
     */
    public List<Event> fetchMonthEvents(String calendarId, LocalDate start, LocalDate end) throws IOException {
        long timeMin = start.atStartOfDay().atZone(ZoneOffset.systemDefault()).toEpochSecond() * 1000;
        long timeMax = end.atTime(23, 59, 59).atZone(ZoneOffset.systemDefault()).toEpochSecond() * 1000;

        return authenticationWraper(() -> {
            Events gcalEvents = calendar.events().list(calendarId)
                    .setTimeMin(new DateTime(timeMin))
                    .setTimeMax(new DateTime(timeMax))
                    .setMaxResults(2500)
                    .execute();
            if (gcalEvents.getItems() == null) {
                return List.of();
            }
            return gcalEvents.getItems();
        });
    }
    
    private static interface GCallable<T> {
        T get() throws IOException;
    }
    
    private <T> T authenticationWraper(GCallable<T> callback) throws IOException {
        try {
            return callback.get();
        }
        catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 401) {
                // Refresh token
                try {
                    oauthManager.refreshToken();
                }
                catch (TokenResponseException e1) {
                    if (e1.getStatusCode() == 401) {
                        oauthManager.performAuth();
                    }
                    else {
                        throw e1;
                    }
                }
                calendar = createCalendarService();
                return callback.get();
            }
            else {
                throw e;
            }
        }
    }

    /**
     * Calculate end time with venue-specific rules.
     *
     * @param start  start time
     * @param date   event date
     * @param location venue name (for venue-specific rules)
     * @return       calculated end time
     */
    public static LocalTime calculateEndTime(LocalTime start, LocalDate date, String location) {
        String normLoc = LocationNormalizer.normalize(location);

        // Venue-specific rules
        if (normLoc.contains("ravelin")) {
            return LocalTime.of(22, 30);
        }
        if (normLoc.contains("mecanique") && normLoc.contains("fluides")) {
            if (!start.isAfter(LocalTime.of(20, 0))) {
                return LocalTime.of(22, 0);
            }
        }
        if (normLoc.contains("winger")) {
            return LocalTime.of(21, 30);
        }

        // Default: start + 3 hours, not past midnight
        LocalTime end = start.plusHours(3);
        if (end.isAfter(LocalTime.MAX)) {
            end = LocalTime.MAX;
        }
        return end;
    }
    
    /**
     * Create a Google Calendar service with the given access token.
     * @return 
     */
    private Calendar createCalendarService() {
        String accessToken = ConfigManager.get().getAuthent().getAccessToken();
        HttpRequestInitializer credential = (request) -> request.getHeaders().setAuthorization("Bearer " + accessToken);
        try {
            return new Calendar.Builder(
                    GoogleNetHttpTransport.newTrustedTransport(),
                    JacksonFactory.getDefaultInstance(),
                    credential)
                    .setApplicationName("DistoGCal")
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to create Calendar service", e);
        }
    }

    public List<CalendarListEntry> getCalendarList() throws IOException {
        return calendar.calendarList().list().execute().getItems();
    }
}
