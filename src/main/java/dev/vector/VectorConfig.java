package dev.vector;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class VectorConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file;

    public static boolean voiceEnabled = true;
    public static boolean showHud = true;
    public static boolean notifications = true;
    public static String language = "ru";
    public static String assistantName = "V.E.C.T.O.R.";
    /** master, mistress, or neutral */
    public static String addressStyle = "neutral";
    public static boolean aiEnabled = false;
    public static String aiProvider = "groq";
    public static String aiApiKey = "";
    public static String aiModel = "openai/gpt-oss-120b";

    private VectorConfig() {}

    public static void load(Path configDir) {
        file = configDir.resolve("vector").resolve("config.json");
        if (!Files.exists(file)) {
            save();
            return;
        }
        try {
            JsonObject json = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
            if (json == null) return;
            voiceEnabled = getBoolean(json, "voiceEnabled", true);
            showHud = getBoolean(json, "showHud", true);
            notifications = getBoolean(json, "notifications", true);
            language = getString(json, "language", "ru");
            assistantName = getString(json, "assistantName", "V.E.C.T.O.R.");
            addressStyle = getString(json, "addressStyle", "neutral");
            aiEnabled = getBoolean(json, "aiEnabled", false);
            aiProvider = getString(json, "aiProvider", "groq");
            aiApiKey = getString(json, "aiApiKey", "");
            aiModel = getString(json, "aiModel", "openai/gpt-oss-120b");
        } catch (Exception exception) {
            System.err.println("[VECTOR] Не удалось прочитать config.json: " + exception.getMessage());
        }
    }

    public static void save() {
        if (file == null) return;
        JsonObject json = new JsonObject();
        json.addProperty("voiceEnabled", voiceEnabled);
        json.addProperty("showHud", showHud);
        json.addProperty("notifications", notifications);
        json.addProperty("language", language);
        json.addProperty("assistantName", assistantName);
        json.addProperty("addressStyle", addressStyle);
        json.addProperty("aiEnabled", aiEnabled);
        json.addProperty("aiProvider", aiProvider);
        json.addProperty("aiApiKey", aiApiKey);
        json.addProperty("aiModel", aiModel);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(json), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            System.err.println("[VECTOR] Не удалось сохранить config.json: " + exception.getMessage());
        }
    }

    private static boolean getBoolean(JsonObject json, String key, boolean fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive()
                ? json.get(key).getAsBoolean() : fallback;
    }

    private static String getString(JsonObject json, String key, String fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive()
                ? json.get(key).getAsString() : fallback;
    }
}
