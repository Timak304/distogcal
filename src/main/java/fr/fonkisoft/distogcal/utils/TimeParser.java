package fr.fonkisoft.distogcal.utils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Parses event details to extract location, start time, end time, and description.
 *
 * Details format examples:
 *   "Venue Name - 20h"                    -> location=Venue, start=20:00, default end
 *   "Venue Name - 20h à 23h30 - Desc"     -> location=Venue, start=20:00, end=23:30
 *   "Venue Name - 19h30 - 5€"             -> location=Venue, start=19:30, desc=5€
 *   "Venue Name"                           -> location=Venue, start=20:00 (default)
 *   ""                                     -> no location, start=20:00, no desc
 */
public class TimeParser {

    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d{1,2})h(\\d{2})?");
    private static final Pattern DETAILS_WITH_END = Pattern.compile(
            "^(.+?)\\s*-\\s*(\\d{1,2}(?:h\\d{2})?)\\s*(?:à|\\u2013)\\s*(\\d{1,2}(?:h\\d{2})?)\\s*-\\s*(.+)$");
    private static final Pattern DETAILS_WITH_START = Pattern.compile(
            "^(.+?)\\s*-\\s*(\\d{1,2}(?:h\\d{2})?)\\s*-\\s*(.+)$");
    private static final Pattern DETAILS_NO_TIME = Pattern.compile(
            "^(.+?)\\s*-\\s*(.+)$");

    private static final LocalTime DEFAULT_START = LocalTime.of(20, 0);

    /**
     * Represents the parsed result of an event details string.
     */
    @AllArgsConstructor
    @Getter
    public static class ParsedDetails {
        private final String location;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final String description;
    }

    /**
     * Parse the details string for a given date.
     */
    public static ParsedDetails parse(String details, LocalDate date) {
        if (details == null || details.trim().isEmpty()) {
            return new ParsedDetails("", DEFAULT_START, DEFAULT_START.plusHours(3), "");
        }

        String trimmed = details.trim();

        // Try: location - start à/– end - desc
        Matcher m1 = DETAILS_WITH_END.matcher(trimmed);
        if (m1.find()) {
            return new ParsedDetails(
                    m1.group(1).trim(),
                    parseTime(m1.group(2)),
                    parseTime(m1.group(3)),
                    m1.group(4).trim());
        }

        // Try: location - start - desc
        Matcher m2 = DETAILS_WITH_START.matcher(trimmed);
        if (m2.find()) {
            String desc = m2.group(3).trim();
            // Check for "tbd" or "??h" indicators
            if (desc.toLowerCase().contains("tbd") || desc.matches("^\\??h")) {
                return new ParsedDetails(m2.group(1).trim(), DEFAULT_START, DEFAULT_START.plusHours(3), "");
            }
            return new ParsedDetails(
                    m2.group(1).trim(),
                    parseTime(m2.group(2)),
                    DEFAULT_START.plusHours(3), // will be overridden by venue rules
                    desc);
        }

        // Try: location - desc (no time)
        Matcher m3 = DETAILS_NO_TIME.matcher(trimmed);
        if (m3.find()) {
            String desc = m3.group(2).trim();
            if (desc.toLowerCase().contains("tbd") || desc.matches("^\\??h")) {
                return new ParsedDetails(m3.group(1).trim(), DEFAULT_START, DEFAULT_START.plusHours(3), "");
            }
            return new ParsedDetails(m3.group(1).trim(), DEFAULT_START, DEFAULT_START.plusHours(3), desc);
        }

        // Fallback: entire string is location, no time
        return new ParsedDetails(trimmed, DEFAULT_START, DEFAULT_START.plusHours(3), "");
    }

    private static LocalTime parseTime(String timeStr) {
        if (timeStr == null) return DEFAULT_START;
        Matcher m = TIME_PATTERN.matcher(timeStr);
        if (m.find()) {
            int hour = Integer.parseInt(m.group(1));
            int minute = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            return LocalTime.of(hour, minute);
        }
        return DEFAULT_START;
    }
}
