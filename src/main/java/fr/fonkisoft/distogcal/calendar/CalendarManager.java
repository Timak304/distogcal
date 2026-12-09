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
    
    private final Calendar calendar;
    private final OAuthManager oauthManager;

    public CalendarManager(OAuthManager oauthManager) throws IOException {
        this.oauthManager = oauthManager;
        this.calendar = createCalendarService(oauthManager.getCredential());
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
                final Event toUpdate = gcalEvent;
                call(() -> calendar.events().update(calendarId, toUpdate.getId(), toUpdate).execute());
            } else {
                // Create new
                final Event toInsert = gcalEvent;
                gcalEvent = call(() -> calendar.events().insert(calendarId, toInsert).execute());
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

        return call(() -> {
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
    
    /**
     * Run a Calendar call. The {@link com.google.api.client.auth.oauth2.Credential} already refreshes
     * the access token by itself; the only case left is a refresh token rejected by Google
     * (revoked, expired, invalid_grant): the user must authenticate again, then the call is retried once.
     */
    private <T> T call(GCallable<T> callback) throws IOException {
        try {
            return callback.get();
        }
        catch (TokenResponseException e) {
            // The token endpoint refused the refresh token
        }
        catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() != 401) {
                throw e;
            }
        }
        oauthManager.reauthenticate();
        return callback.get();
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
     * Create a Google Calendar service authorized (and auto-refreshed) by the given credential.
     */
    private static Calendar createCalendarService(HttpRequestInitializer credential) {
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
        return call(() -> calendar.calendarList().list().execute().getItems());
    }
}
