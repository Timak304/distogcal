package fr.fonkisoft.distogcal.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;

/**
 * Manages persistence of auth tokens and distorama state to a JSON config file.
 * File location: %APPDATA%\DistoGCal\config.json
 */
public class ConfigManager {

    private static final String CONFIG_DIR_NAME = "DistoGCal";
    private static final String CONFIG_FILE_NAME = "config.json";

    private static Config instance;
    
    private static Path configPath;
    
    public static Config get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static void save() {
        try {
            Files.writeString(configPath, new Gson().toJson(instance));
        } catch (IOException e) {
            throw new RuntimeException("Failed to save config", e);
        }
    }

    /**
     * Load the configuration from disk.
     */
    private static Config load() {
        String appData = System.getenv("APPDATA");
        if (appData == null || appData.isEmpty()) {
            appData = System.getProperty("user.home");
        }
        configPath = Path.of(appData, CONFIG_DIR_NAME, CONFIG_FILE_NAME);
        try {
            Files.createDirectories(configPath.getParent());
        } catch (IOException e) {
            throw new RuntimeException("Cannot create config directory: " + configPath.getParent(), e);
        }
        if (!Files.exists(configPath)) {
            return new Config();
        }
        try {
            String json = Files.readString(configPath);
            return new Gson().fromJson(json, Config.class);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load config", e);
        }
    }

}
