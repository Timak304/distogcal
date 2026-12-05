package fr.fonkisoft.distogcal.model;

import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Groups events for a single day with a display title.
 */
@Getter
@AllArgsConstructor
public class DayGroup {
    private final LocalDate date;
    private final String title;
    private final List<MatchedEvent> events;
}
