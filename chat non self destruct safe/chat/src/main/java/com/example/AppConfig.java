package com.example;

import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Properties;

public class AppConfig {

    private static final Path CONFIG_PATH = Paths.get("config.properties");

    public String myId = "";
    public int myPort = 8081;
    public String bootstrapPeer = "";
    public boolean showSystemLog = true;
    public boolean showRoute = true;
    public boolean showDeliveryStatus = true;
    public boolean discoveryLogs = false;
    public boolean pingLogs = false;
    public boolean routingLogs = false;
    public boolean allowRelay = true;
    public boolean offlineDeliveryEnabled = true;
    public int offlineRetryIntervalSeconds = 10;
    public int offlineMaxRetryCount = 0;
    public boolean offlineSaveToDisk = true;

    public static AppConfig load() {
        AppConfig config = new AppConfig();

        if (!CONFIG_PATH.toFile().exists()) {
            return config;
        }

        Properties properties = new Properties();

        try (FileInputStream input = new FileInputStream(CONFIG_PATH.toFile())) {
            properties.load(input);
            config.myId = properties.getProperty("myId", "");
            config.myPort = parseInt(properties.getProperty("myPort"), 8081);
            config.bootstrapPeer = firstNonBlank(
                    properties.getProperty("bootstrapPeer", ""),
                    firstPeer(properties.getProperty("peers", "")));
            config.showSystemLog = parseBoolean(properties, "debug.showSystemLog", true);
            config.showRoute = parseBoolean(properties, "debug.showRoute", true);
            config.showDeliveryStatus = parseBoolean(properties, "debug.showDeliveryStatus", true);
            config.discoveryLogs = parseBoolean(properties, "debug.discoveryLogs", false);
            config.pingLogs = parseBoolean(properties, "debug.pingLogs", false);
            config.routingLogs = parseBoolean(properties, "debug.routingLogs", false);
            config.allowRelay = parseBoolean(properties, "security.allowRelay", true);
            config.offlineDeliveryEnabled = parseBoolean(properties, "offlineDeliveryEnabled", true);
            config.offlineRetryIntervalSeconds = parseInt(properties.getProperty("offlineRetryIntervalSeconds"), 10);
            config.offlineMaxRetryCount = parseInt(properties.getProperty("offlineMaxRetryCount"), 0);
            config.offlineSaveToDisk = parseBoolean(properties, "offlineSaveToDisk", true);
        } catch (Exception e) {
            // Keep defaults if the config cannot be read.
        }

        return config;
    }

    public void save() {
        try {
            Files.write(CONFIG_PATH, Arrays.asList(
                    "myId=" + nullToEmpty(myId),
                    "myPort=" + myPort,
                    "bootstrapPeer=" + nullToEmpty(bootstrapPeer),
                    "peers=" + nullToEmpty(bootstrapPeer),
                    "debug.showSystemLog=" + showSystemLog,
                    "debug.showRoute=" + showRoute,
                    "debug.showDeliveryStatus=" + showDeliveryStatus,
                    "debug.discoveryLogs=" + discoveryLogs,
                    "debug.pingLogs=" + pingLogs,
                    "debug.routingLogs=" + routingLogs,
                    "security.allowRelay=" + allowRelay,
                    "offlineDeliveryEnabled=" + offlineDeliveryEnabled,
                    "offlineRetryIntervalSeconds=" + offlineRetryIntervalSeconds,
                    "offlineMaxRetryCount=" + offlineMaxRetryCount,
                    "offlineSaveToDisk=" + offlineSaveToDisk), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Could not save config.properties", e);
        }
    }

    private static boolean parseBoolean(Properties properties, String key, boolean defaultValue) {
        return Boolean.parseBoolean(properties.getProperty(key, Boolean.toString(defaultValue)));
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private static String firstPeer(String peers) {
        if (peers == null || peers.isBlank()) {
            return "";
        }

        return peers.split(";", -1)[0].trim();
    }

    private static String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? nullToEmpty(second) : first.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
