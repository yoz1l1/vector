package dev.vector;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Local Windows text-to-speech bridge using the voices installed in Windows.
 * Speech text is passed to a local PowerShell process only; no network request is made.
 */
public final class VoiceOutput {
    private static volatile List<String> voices = Collections.emptyList();
    private static volatile String lastError = "";
    private static volatile Process activeSpeech;
    private static final Object SPEECH_LOCK = new Object();

    private VoiceOutput() {}

    public static List<String> getVoices() {
        return voices;
    }

    public static String getLastError() {
        return lastError;
    }

    public static void refreshVoices() {
        Thread worker = new Thread(() -> {
            try {
                String script = "$ErrorActionPreference='Stop'; "
                        + "[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false); "
                        + "Add-Type -AssemblyName System.Speech; "
                        + "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                        + "$s.GetInstalledVoices() | Where-Object { $_.Enabled } | ForEach-Object { $_.VoiceInfo.Name }; "
                        + "$s.Dispose()";
                String output = runPowerShell(script, 20);
                List<String> found = new ArrayList<>();
                for (String line : output.split("\\R")) {
                    String name = line.trim();
                    if (!name.isEmpty() && !name.startsWith("WARNING:")) found.add(name);
                }
                voices = List.copyOf(found);
                lastError = found.isEmpty() ? "В Windows не найдены установленные голоса." : "";
                if (!VectorConfig.ttsVoice.isBlank() && !found.contains(VectorConfig.ttsVoice)) {
                    VectorConfig.ttsVoice = "";
                    VectorConfig.save();
                }
            } catch (Exception exception) {
                voices = Collections.emptyList();
                lastError = "Не удалось получить системные голоса: " + message(exception);
            }
        }, "VECTOR-TTS-Voices");
        worker.setDaemon(true);
        worker.start();
    }

    public static void speak(String text) {
        if (!VectorConfig.ttsEnabled || text == null || text.isBlank()) return;
        String safeText = text.length() > 1200 ? text.substring(0, 1200) : text;
        String selectedVoice = VectorConfig.ttsVoice == null ? "" : VectorConfig.ttsVoice;
        int volume = Math.max(0, Math.min(100, Math.round(VectorConfig.ttsVolume * 100f)));
        Thread worker = new Thread(() -> {
            try {
                String script = "$ErrorActionPreference='Stop'; "
                        + "Add-Type -AssemblyName System.Speech; "
                        + "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                        + "$s.Volume=" + volume + "; "
                        + (selectedVoice.isBlank() ? "" : "$s.SelectVoice('" + psQuote(selectedVoice) + "'); ")
                        + "$s.Speak('" + psQuote(safeText) + "'); $s.Dispose()";
                Process process;
                synchronized (SPEECH_LOCK) {
                    stopLocked();
                    process = startPowerShell(script);
                    activeSpeech = process;
                }
                if (!process.waitFor(90, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    throw new IllegalStateException("Озвучка превысила лимит времени.");
                }
                String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                if (process.exitValue() != 0) {
                    throw new IllegalStateException(output.isBlank()
                            ? "Windows не смогла озвучить текст." : output);
                }
                lastError = "";
            } catch (Exception exception) {
                lastError = "Ошибка TTS: " + message(exception);
            } finally {
                synchronized (SPEECH_LOCK) {
                    if (activeSpeech != null && !activeSpeech.isAlive()) activeSpeech = null;
                }
            }
        }, "VECTOR-TTS-Speech");
        worker.setDaemon(true);
        worker.start();
    }

    public static void stop() {
        synchronized (SPEECH_LOCK) {
            stopLocked();
        }
    }

    private static void stopLocked() {
        Process process = activeSpeech;
        if (process != null && process.isAlive()) process.destroyForcibly();
        activeSpeech = null;
    }

    private static String runPowerShell(String script, int timeoutSeconds) throws Exception {
        Process process = startPowerShell(script);
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("PowerShell не ответил вовремя.");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (process.exitValue() != 0) {
            throw new IllegalStateException(output.isBlank() ? "System.Speech недоступен." : output);
        }
        return output;
    }

    private static Process startPowerShell(String script) throws Exception {
        String encoded = java.util.Base64.getEncoder().encodeToString(
                script.getBytes(StandardCharsets.UTF_16LE));
        return new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
                .redirectErrorStream(true).start();
    }

    private static String psQuote(String value) {
        return value.replace("'", "''");
    }

    private static String message(Exception exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}
