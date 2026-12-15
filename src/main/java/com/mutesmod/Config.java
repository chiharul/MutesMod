package com.mutesmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class Config {
    public static final String DEFAULT_SERVER = "http://127.0.0.1:8080";

    public volatile String microphone = ""; // empty = system default
    public volatile boolean toggle = false;
    public volatile boolean autoSend = false;
    public volatile String prefix = "";
    public volatile String language = "en";
    public volatile String vocabulary = "Creeper, Nether, redstone";
    public volatile String server = DEFAULT_SERVER;
    // full paths, the server starts and stops with the game if both are set
    public String whisperExe = "";
    public String whisperModel = "";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
            .excludeFieldsWithModifiers(java.lang.reflect.Modifier.TRANSIENT, java.lang.reflect.Modifier.STATIC).create();
    private transient File file;

    public static Config load(File file) {
        Config config = null;
        if (file.isFile()) {
            try {
                config = GSON.fromJson(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), Config.class);
            } catch (Exception e) {
                MutesMod.LOG.warn("Could not read " + file + ", using defaults", e);
            }
        }
        if (config == null) config = new Config();
        if (config.microphone == null) config.microphone = "";
        if (config.prefix == null) config.prefix = "";
        if (config.language == null) config.language = "en";
        if (config.vocabulary == null) config.vocabulary = "";
        if (config.server == null) config.server = DEFAULT_SERVER;
        if (config.prefix.length() > 30) config.prefix = config.prefix.substring(0, 30);
        config.file = file;
        return config;
    }

    public void save() {
        try {
            Files.write(file.toPath(), GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            MutesMod.LOG.error("Could not save " + file, e);
        }
    }
}
