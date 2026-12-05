package fr.fonkisoft.distogcal.distorama;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import fr.fonkisoft.distogcal.config.Config.DistoDate;
import fr.fonkisoft.distogcal.config.ConfigManager;
import lombok.Getter;

/**
 * Fetches and parses the Distorama events JSON from the remote URL.
 * Supports HTTP conditional requests (If-Modified-Since / If-None-Match)
 * and handles 304 Not Modified responses.
 */
public class DistoramaFetcher {

    private static final String DISTORAMA_URL = "https://distorama.neocities.org/events.json";
    
    @Getter
    private String lastModified;

    /**
     * Fetch the events JSON from the Distorama website.
     * @return list of day entries
     */
    public List<DistoDate> fetch() throws IOException {
        URL url = URI.create(DISTORAMA_URL).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);

        // Send cache validation headers from persisted config
        String lastModified = ConfigManager.get().getDistorama().getModifiedDate();
        if (lastModified != null) {
            conn.setRequestProperty("If-Modified-Since", lastModified);
        }

        int status = conn.getResponseCode();
        if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
            return ConfigManager.get().getDistorama().getState();
        }

        if (status != HttpURLConnection.HTTP_OK) {
            throw new IOException("Distorama fetch failed with status " + status);
        }

        // Store cache headers for next request
        lastModified = conn.getHeaderField("Last-Modified");

        try (Reader reader = new InputStreamReader(conn.getInputStream())) {
            return new Gson().fromJson(reader, new TypeToken<List<DistoDate>>(){});
        }
    }

}
