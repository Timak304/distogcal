package fr.fonkisoft.distogcal.config;

import java.util.ArrayList;
import java.util.List;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.FieldDefaults;

@Getter
@ToString
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Config {
    
    Authent authent = new Authent();
    
    Distorama distorama = new Distorama();

    @Getter
    @Setter
    @ToString
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class Authent {
        String clientId;
        String clientSecret;
        String accessToken;
        /** milliseconds timestamp from 01/01/1970 */
        long accessTokenExpiration;
        String refreshToken;
        String calendarId;
        String calendarName;
    }
    
    @Getter
    @Setter
    @ToString
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class Distorama {
        String lastFetch;
        String modifiedDate;
        List<DistoDate> state = new ArrayList<>();
    }
    
    @Getter
    @Setter
    @ToString(includeFieldNames = false)
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class DistoDate {
        String date;
        List<DistoEvent> events = new ArrayList<>();
    }

    @Getter
    @Setter
    @ToString(includeFieldNames = false)
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class DistoEvent {
        String desc;
        String details;
    }
}
