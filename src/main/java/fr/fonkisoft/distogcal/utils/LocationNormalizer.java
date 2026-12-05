package fr.fonkisoft.distogcal.utils;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Normalizes venue/location strings for comparison.
 * Rules: keep text before first comma, remove words <= 3 chars, remove accents, lowercase.
 */
public class LocationNormalizer {

    private static final Pattern SHORT_WORDS = Pattern.compile("\\b\\w{1,3}\\b");

    /**
     * Normalize a location string for comparison.
     */
    public static String normalize(String pLocation) {
        String location = pLocation;
        if (location == null || location.isEmpty()) {
            return "";
        }
        // Keep only text before first comma
        int commaIdx = location.indexOf(',');
        if (commaIdx > 0) {
            location = location.substring(0, commaIdx).trim();
        }
        int dashIdx = location.indexOf('-');
        if (dashIdx > 0) {
            location = location.substring(0, dashIdx).trim();
        }
        location = location.trim().toLowerCase();
        // Remove accents
        location = Normalizer.normalize(location, Normalizer.Form.NFD);
        location = location.replaceAll("[\\p{InCombiningDiacriticalMarks}]", "");
        if (location.contains("rex")) {
            return "rex";
        }
        if (location.contains("dream") && location.contains("clock")) {
            return "dream o clock";
        }
        if (location.contains("little") && location.contains("clock")) {
            return "little o clock";
        }
        if (location.contains("betty") && location.contains("pop")) {
            return "betty pop";
        }
        if (location.contains("cave") && location.contains("poesie")) {
            return "cave poesie";
        }
        if (location.contains("atelier") && location.contains("velpo")) {
            return "atelier velpo";
        }
        if (location.contains("chapelle")) {
            return "chapelle";
        }
        if (location.contains("fabrique")) {
            return "fabrique";
        }
        if (location.contains("ipn")) {
            return "ipn";
        }
        // Remove words of 3 characters or less
        location = SHORT_WORDS.matcher(location).replaceAll("");
        location = location.replaceAll("[^a-z ]", "").replaceAll("\\s+", " ");
        System.out.println(pLocation + " -> " + location);
        return location.trim();
    }

    /**
     * Compare two locations for equality using the normalization rules.
     */
    public static boolean equals(String a, String b) {
        return normalize(a).equals(normalize(b));
    }
}
