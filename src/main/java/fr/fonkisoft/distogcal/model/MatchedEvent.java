package fr.fonkisoft.distogcal.model;

import lombok.Getter;
import lombok.Setter;

/**
 * A distorama event matched against GCal with its comparison state.
 */
@Getter
@Setter
public class MatchedEvent {
    private final String date;
    private final String desc;
    private final String details;
    private final EventState state;
    private boolean selected;

    // GCal event info (populated when matching)
    private String gcalEventId;
    private String gcalDesc;
    private String gcalDetails;

    // Previous saved state
    private String prevDesc;
    private String prevDetails;

    public MatchedEvent(String date, String desc, String details, EventState state) {
        this.date = date;
        this.desc = desc;
        this.details = details;
        this.state = state;
    }

    /**
     * Returns true if the current event differs from the previous saved version.
     */
    public boolean isDifferentFromPrev() {
        if (prevDesc == null && prevDetails == null) return false;
        if (prevDesc == null) prevDesc = "";
        if (prevDetails == null) prevDetails = "";
        return !prevDesc.equals(desc) || !prevDetails.equals(details);
    }
}
