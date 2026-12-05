package fr.fonkisoft.distogcal.model;

/**
 * Represents the state of a distorama event compared against Google Calendar.
 */
public enum EventState {
    /** New event (in current distorama, not in previous distorama) – green */
    NEW,
    /** Existing in last saved distorama and unchanged – no color */
    UNCHANGED,
    /** Changed event (different from last saved) – blue */
    CHANGED,
    /** Deleted event (was in last saved, not in current) – red */
    DELETED
}
