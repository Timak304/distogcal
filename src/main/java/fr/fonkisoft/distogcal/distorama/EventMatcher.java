package fr.fonkisoft.distogcal.distorama;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.google.api.services.calendar.model.Event;

import fr.fonkisoft.distogcal.config.Config.DistoDate;
import fr.fonkisoft.distogcal.config.Config.DistoEvent;
import fr.fonkisoft.distogcal.model.DayGroup;
import fr.fonkisoft.distogcal.model.EventState;
import fr.fonkisoft.distogcal.model.MatchedEvent;
import fr.fonkisoft.distogcal.utils.LocationNormalizer;

/**
 * Matches distorama events against Google Calendar events.
 */
public class EventMatcher {

    /**
     * Match current month's distorama events against GCal events.
     *
     * @param distoramaDays  current distorama data for the month
     * @param gcalEvents     events from Google Calendar for the month
     * @param prevState      previously saved distorama state
     * @return               list of day groups with matched events
     */
    public List<DayGroup> matchEvents(List<DistoDate> distoramaDays,
                                       List<Event> gcalEvents,
                                       List<DistoDate> prevState) {
        YearMonth currentMonth = YearMonth.now();
        LocalDate monthStart = currentMonth.atDay(1);
        LocalDate monthEnd = currentMonth.atEndOfMonth();

        // Index GCal events by (date, normalized location)
        Map<String, List<Event>> gcalIndex = new HashMap<>();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");
        for (Event g : gcalEvents) {
                String start;
                if (g.getStart().getDate() != null) {
                    start = g.getStart().getDate().toString();
                }
                else {
                    start = dateFormat.format(new Date(g.getStart().getDateTime().getValue()));
                }
                String key = start + "|" + LocationNormalizer.normalize(g.getLocation());
                gcalIndex.computeIfAbsent(key, _ -> new ArrayList<>()).add(g);
        }

        // Index previous state by (date, normalized location)
        Map<String, DistoEvent> prevIndex = new HashMap<>();
        if (prevState != null) {
            for (DistoDate day : prevState) {
                if (day.getEvents() != null) {
                    for (DistoEvent evt : day.getEvents()) {
                        String key = day.getDate() + "|" + LocationNormalizer.normalize(evt.getDetails());
                        prevIndex.put(key, evt);
                    }
                }
            }
        }

        // Process current distorama events
        Map<LocalDate, List<MatchedEvent>> eventsByDate = new TreeMap<>();

        for (DistoDate day : distoramaDays) {
            LocalDate eventDate = LocalDate.parse(day.getDate());
            if (eventDate.isBefore(monthStart) || eventDate.isAfter(monthEnd)) continue;

            List<MatchedEvent> dayEvents = new ArrayList<>();

            if (day.getEvents() != null) {
                for (DistoEvent evt : day.getEvents()) {
                    String normLocation = LocationNormalizer.normalize(evt.getDetails());
                    String key = day.getDate() + "|" + normLocation;

                    // Check against previous state
                    DistoEvent prev = prevIndex.get(key);
                    boolean isDifferentFromPrev = prev != null &&
                            (!prev.getDesc().equals(evt.getDesc()) ||
                             !prev.getDetails().equals(evt.getDetails()));

                    // Check against GCal
                    List<Event> matchingGcal = gcalIndex.get(key);
                    Event matchingEvent = findMatchingGcal(matchingGcal, evt.getDetails());

                    EventState state;
                    if (prev == null) {
                        // In GCal but not in previous state — treat as existing
                        state = EventState.NEW;
                    } else if (isDifferentFromPrev) {
                        // Changed event
                        state = EventState.CHANGED;
                    } else {
                        // Unchanged
                        state = EventState.UNCHANGED;
                    }

                    MatchedEvent matched = new MatchedEvent(
                            day.getDate(), evt.getDesc(), evt.getDetails(), state);

                    // Set previous state info
                    if (prev != null) {
                        matched.setPrevDesc(prev.getDesc());
                        matched.setPrevDetails(prev.getDetails());
                    }

                    // Set GCal info if matched
                    if (matchingEvent != null) {
                        matched.setGcalEventId(matchingEvent.getId());
                        matched.setGcalDesc(matchingEvent.getSummary());
                        matched.setGcalDetails(matchingEvent.getDescription());
                    }

                    dayEvents.add(matched);
                }
            }

            eventsByDate.put(eventDate, dayEvents);
        }

        // Add deleted events (in previous state but not in current)
        addDeletedEvents(eventsByDate, prevIndex, distoramaDays, monthStart, monthEnd);
        for (List<MatchedEvent> events : eventsByDate.values()) {
            for (MatchedEvent event : events) {
                if (
                    event.getState() == EventState.NEW && event.getGcalEventId() == null
                    || event.getState() == EventState.DELETED && event.getGcalEventId() != null
                ) {
                    event.setSelected(true);
                }
            }
        }

        // Build day groups
        List<DayGroup> result = new ArrayList<>();
        for (Map.Entry<LocalDate, List<MatchedEvent>> entry : eventsByDate.entrySet()) {
            String title = formatDayTitle(entry.getKey());
            result.add(new DayGroup(entry.getKey(), title, entry.getValue()));
        }

        return result;
    }

    /**
     * Find a matching GCal event for a distorama event.
     */
    private Event findMatchingGcal(List<Event> candidates, String details) {
        if (candidates == null || candidates.isEmpty()) return null;
        if (candidates.size() == 1) return candidates.get(0);

        // Try to match by description content
        for (Event g : candidates) {
            String gdesc = g.getDescription();
            if (gdesc != null && gdesc.contains(details)) return g;
        }
        // Return first candidate
        return candidates.get(0);
    }

    /**
     * Add deleted events (in previous state but not in current distorama).
     */
    private void addDeletedEvents(Map<LocalDate, List<MatchedEvent>> eventsByDate,
                                   Map<String, DistoEvent> prevIndex,
                                   List<DistoDate> currentDays,
                                   LocalDate monthStart, LocalDate monthEnd) {
        // Build set of current (date, location) keys
        Set<String> currentKeys = new HashSet<>();
        for (DistoDate day : currentDays) {
            if (day.getEvents() != null) {
                for (DistoEvent evt : day.getEvents()) {
                    currentKeys.add(day.getDate() + "|" + LocationNormalizer.normalize(evt.getDetails()));
                }
            }
        }

        for (Map.Entry<String, DistoEvent> entry : prevIndex.entrySet()) {
            String key = entry.getKey();
            if (!currentKeys.contains(key)) {
                // This event was in previous state but not in current — deleted
                String[] parts = key.split("\\|", 2);
                LocalDate date = LocalDate.parse(parts[0]);
                if (!date.isBefore(monthStart) && !date.isAfter(monthEnd)) {
                    DistoEvent prev = entry.getValue();
                    MatchedEvent deleted = new MatchedEvent(
                            date.toString(), prev.getDesc(), prev.getDetails(), EventState.DELETED);
                    deleted.setPrevDesc(prev.getDesc());
                    deleted.setPrevDetails(prev.getDetails());
                    eventsByDate.computeIfAbsent(date, _ -> new ArrayList<>()).add(deleted);
                }
            }
        }
    }

    /**
     * Format a day title like "Tuesday, November 4".
     */
    private static String formatDayTitle(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.FRENCH)
                + " " + date.getDayOfMonth() + " "
                + date.getMonth().getDisplayName(TextStyle.FULL, Locale.FRENCH);
    }
}
