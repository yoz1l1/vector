package dev.vector;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Local Silero TTS client. Text and synthesized audio stay on the user's PC:
 * requests are sent only to the loopback companion service.
 */
public final class VoiceOutput {
    private static final String ENDPOINT = "http://127.0.0.1:23457";
    private static final List<String> VOICES = List.of("aidar", "baya", "kseniya", "eugene");
    private static volatile String lastError = "Сервер Silero не запущен.";
    private static volatile SourceDataLine activeLine;
    private static final Object PLAYBACK_LOCK = new Object();

    private VoiceOutput() {}

    public static List<String> getVoices() {
        return VOICES;
    }

    public static String getLastError() {
        return lastError;
    }

    public static String getVoiceLabel(String voice) {
        return switch (voice == null ? "" : voice) {
            case "aidar" -> "AIDAR · МУЖСКОЙ";
            case "baya" -> "BAYA · ЖЕНСКИЙ";
            case "kseniya" -> "KSENIYA · ЖЕНСКИЙ";
            case "eugene" -> "EUGENE · МУЖСКОЙ";
            default -> "AIDAR · МУЖСКОЙ";
        };
    }

    public static int getVoiceId(String voice) {
        return switch (voice == null ? "" : voice) {
            case "baya" -> 1;
            case "kseniya" -> 2;
            case "eugene" -> 3;
            default -> 0;
        };
    }

    public static void refreshVoices() {
        Thread worker = new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(ENDPOINT + "/ping").openConnection();
                connection.setConnectTimeout(1500);
                connection.setReadTimeout(1500);
                connection.setRequestMethod("GET");
                int status = connection.getResponseCode();
                if (status == 200) lastError = "";
                else lastError = "Silero ответил с ошибкой HTTP " + status + ".";
            } catch (Exception exception) {
                lastError = "Нет соединения с локальным Silero. Запусти VECTOR TTS Server.";
            } finally {
                if (connection != null) connection.disconnect();
            }
            if (!VOICES.contains(VectorConfig.ttsVoice)) {
                VectorConfig.ttsVoice = "aidar";
                VectorConfig.save();
            }
        }, "VECTOR-Silero-Check");
        worker.setDaemon(true);
        worker.start();
    }

    public static void speak(String text) {
        if (!VectorConfig.ttsEnabled) return;
        speakWithVoice(text, VectorConfig.ttsVoice);
    }

    public static void speakPreview(String text, String voice) {
        speakWithVoice(text, voice);
    }

    private static void speakWithVoice(String text, String requestedVoice) {
        if (text == null || text.isBlank()) return;
        String safeText = text.length() > 1200 ? text.substring(0, 1200) : text;
        String voice = VOICES.contains(requestedVoice) ? requestedVoice : "aidar";
        int voiceId = getVoiceId(voice);
        float volume = Math.max(0f, Math.min(1f, VectorConfig.ttsVolume));
        Thread worker = new Thread(() -> synthesizeAndPlay(safeText, voiceId, volume),
                "VECTOR-Silero-Speech");
        worker.setDaemon(true);
        worker.start();
    }

    private static void synthesizeAndPlay(String text, int voiceId, float volume) {
        HttpURLConnection connection = null;
        try {
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
            URL url = new URL(ENDPOINT + "/speak?text=" + encoded + "&id=" + voiceId + "&speed=100");
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(60000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "audio/wav");
            int status = connection.getResponseCode();
            if (status != 200) throw new IllegalStateException("Silero HTTP " + status);
            try (AudioInputStream audio = AudioSystem.getAudioInputStream(connection.getInputStream())) {
                javax.sound.sampled.AudioFormat format = audio.getFormat();
                DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
                SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
                synchronized (PLAYBACK_LOCK) {
                    stopLocked();
                    line.open(format);
                    applyVolume(line, volume);
                    activeLine = line;
                    line.start();
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = audio.read(buffer, 0, buffer.length)) != -1) {
                    synchronized (PLAYBACK_LOCK) {
                        if (activeLine != line || !line.isOpen()) break;
                    }
                    line.write(buffer, 0, read);
                }
                line.drain();
                synchronized (PLAYBACK_LOCK) {
                    if (activeLine == line) {
                        line.stop();
                        line.close();
                        activeLine = null;
                    }
                }
            }
            lastError = "";
        } catch (Exception exception) {
            lastError = "Silero TTS: " + (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void applyVolume(SourceDataLine line, float volume) {
        if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
            float min = gain.getMinimum();
            float max = gain.getMaximum();
            float db = volume <= 0.001f ? min : (float)(20.0 * Math.log10(volume));
            gain.setValue(Math.max(min, Math.min(max, db)));
        }
    }

    public static void stop() {
        synchronized (PLAYBACK_LOCK) {
            stopLocked();
        }
    }

    private static void stopLocked() {
        SourceDataLine line = activeLine;
        activeLine = null;
        if (line != null) {
            try { line.stop(); } catch (Exception ignored) {}
            try { line.flush(); } catch (Exception ignored) {}
            try { line.close(); } catch (Exception ignored) {}
        }
    }
}
