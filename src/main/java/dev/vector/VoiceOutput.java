package dev.vector;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;
import java.io.ByteArrayInputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Google Cloud Text-to-Speech client. Only assistant reply text is sent to Google. */
public final class VoiceOutput {
    private static final String ENDPOINT = "https://texttospeech.googleapis.com/v1/text:synthesize";
    private static final List<String> VOICES = List.of(
            "ru-RU-Wavenet-A", "ru-RU-Wavenet-B", "ru-RU-Wavenet-C", "ru-RU-Wavenet-D");
    private static final AtomicLong GENERATION = new AtomicLong();
    private static volatile String lastError = "Укажи Google Cloud TTS API-ключ.";
    private static volatile SourceDataLine activeLine;
    private static final Object PLAYBACK_LOCK = new Object();

    private VoiceOutput() {}

    public static List<String> getVoices() { return VOICES; }
    public static String getLastError() { return lastError; }

    public static String getVoiceLabel(String voice) {
        return switch (voice == null ? "" : voice) {
            case "ru-RU-Wavenet-A" -> "АННА · ЖЕНСКИЙ";
            case "ru-RU-Wavenet-B" -> "АЛЕКСАНДР · МУЖСКОЙ";
            case "ru-RU-Wavenet-C" -> "МАРИЯ · ЖЕНСКИЙ";
            case "ru-RU-Wavenet-D" -> "ДМИТРИЙ · МУЖСКОЙ";
            default -> "АННА · ЖЕНСКИЙ";
        };
    }

    public static void refreshVoices() {
        lastError = VectorConfig.googleTtsApiKey == null || VectorConfig.googleTtsApiKey.isBlank()
                ? "Добавь Google Cloud TTS API-ключ."
                : "Ключ сохранён. Нажми «ТЕСТ ГОЛОСА».";
        if (!VOICES.contains(VectorConfig.ttsVoice)) {
            VectorConfig.ttsVoice = VOICES.get(0);
            VectorConfig.save();
        }
    }

    public static void speak(String text) {
        if (VectorConfig.ttsEnabled) speakWithVoice(text, VectorConfig.ttsVoice);
    }

    public static void speakPreview(String text, String voice) {
        speakWithVoice(text, voice);
    }

    private static void speakWithVoice(String text, String requestedVoice) {
        if (text == null || text.isBlank()) return;
        if (VectorConfig.googleTtsApiKey == null || VectorConfig.googleTtsApiKey.isBlank()) {
            lastError = "Не задан Google Cloud TTS API-ключ.";
            return;
        }
        String voice = VOICES.contains(requestedVoice) ? requestedVoice : VOICES.get(0);
        float volume = Math.max(0f, Math.min(1f, VectorConfig.ttsVolume));
        long generation = GENERATION.incrementAndGet();
        Thread worker = new Thread(() -> synthesizeAndPlay(text, voice, volume, generation), "VECTOR-Google-TTS");
        worker.setDaemon(true);
        worker.start();
    }

    private static void synthesizeAndPlay(String text, String voice, float volume, long generation) {
        try {
            for (String part : splitText(text, 4400)) {
                if (generation != GENERATION.get()) return;
                byte[] audio = synthesize(part, voice);
                if (generation != GENERATION.get()) return;
                playAudio(audio, volume, generation);
            }
            if (generation == GENERATION.get()) lastError = "";
        } catch (Exception exception) {
            if (generation == GENERATION.get()) {
                lastError = "Google TTS: " + (exception.getMessage() == null
                        ? exception.getClass().getSimpleName() : exception.getMessage());
            }
        }
    }

    private static byte[] synthesize(String text, String voice) throws Exception {
        String key = URLEncoder.encode(VectorConfig.googleTtsApiKey.trim(), StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) new URL(ENDPOINT + "?key=" + key).openConnection();
        try {
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(60000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");

            JsonObject root = new JsonObject();
            JsonObject input = new JsonObject();
            input.addProperty("text", text);
            JsonObject voiceConfig = new JsonObject();
            voiceConfig.addProperty("languageCode", "ru-RU");
            voiceConfig.addProperty("name", voice);
            JsonObject audioConfig = new JsonObject();
            audioConfig.addProperty("audioEncoding", "LINEAR16");
            audioConfig.addProperty("speakingRate", 1.0);
            root.add("input", input);
            root.add("voice", voiceConfig);
            root.add("audioConfig", audioConfig);

            byte[] payload = root.toString().getBytes(StandardCharsets.UTF_8);
            try (var output = connection.getOutputStream()) { output.write(payload); }
            int status = connection.getResponseCode();
            var stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            String response;
            try (var in = stream) { response = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
            if (status < 200 || status >= 300) {
                String message = "HTTP " + status;
                try {
                    JsonObject error = JsonParser.parseString(response).getAsJsonObject();
                    if (error.has("error") && error.getAsJsonObject("error").has("message"))
                        message += ": " + error.getAsJsonObject("error").get("message").getAsString();
                } catch (Exception ignored) {}
                throw new IllegalStateException(message);
            }
            JsonObject result = JsonParser.parseString(response).getAsJsonObject();
            if (!result.has("audioContent")) throw new IllegalStateException("Google не вернул аудио.");
            return java.util.Base64.getDecoder().decode(result.get("audioContent").getAsString());
        } finally {
            connection.disconnect();
        }
    }

    private static List<String> splitText(String text, int maxUtf8Bytes) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int bytes = 0;
        for (int offset = 0; offset < text.length();) {
            int cp = text.codePointAt(offset);
            String unit = new String(Character.toChars(cp));
            int unitBytes = unit.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + unitBytes > maxUtf8Bytes && current.length() > 0) {
                int split = Math.max(current.lastIndexOf(" "), current.lastIndexOf("\n"));
                if (split > current.length() / 2) {
                    String tail = current.substring(split + 1);
                    String head = current.substring(0, split).trim();
                    if (!head.isEmpty()) parts.add(head);
                    current.setLength(0);
                    current.append(tail);
                    bytes = tail.getBytes(StandardCharsets.UTF_8).length;
                } else {
                    parts.add(current.toString().trim());
                    current.setLength(0);
                    bytes = 0;
                }
            }
            current.append(unit);
            bytes += unitBytes;
            offset += Character.charCount(cp);
        }
        if (!current.toString().isBlank()) parts.add(current.toString().trim());
        return parts;
    }

    private static void playAudio(byte[] bytes, float volume, long generation) throws Exception {
        try (AudioInputStream audio = AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes))) {
            javax.sound.sampled.AudioFormat format = audio.getFormat();
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
            synchronized (PLAYBACK_LOCK) {
                if (generation != GENERATION.get()) return;
                stopLineLocked();
                line.open(format);
                applyVolume(line, volume);
                activeLine = line;
                line.start();
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = audio.read(buffer, 0, buffer.length)) != -1) {
                synchronized (PLAYBACK_LOCK) {
                    if (generation != GENERATION.get() || activeLine != line || !line.isOpen()) break;
                }
                line.write(buffer, 0, read);
            }
            synchronized (PLAYBACK_LOCK) {
                if (activeLine == line) {
                    line.drain();
                    line.stop();
                    line.close();
                    activeLine = null;
                }
            }
        }
    }

    private static void applyVolume(SourceDataLine line, float volume) {
        if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
            float min = gain.getMinimum(), max = gain.getMaximum();
            float db = volume <= 0.001f ? min : (float) (20.0 * Math.log10(volume));
            gain.setValue(Math.max(min, Math.min(max, db)));
        }
    }

    public static void stop() {
        GENERATION.incrementAndGet();
        synchronized (PLAYBACK_LOCK) { stopLineLocked(); }
    }

    private static void stopLineLocked() {
        SourceDataLine line = activeLine;
        activeLine = null;
        if (line != null) {
            try { line.stop(); } catch (Exception ignored) {}
            try { line.flush(); } catch (Exception ignored) {}
            try { line.close(); } catch (Exception ignored) {}
        }
    }
}
