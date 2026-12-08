package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Sends recognized text (never microphone audio) to the selected AI provider. */
public final class AIService {
    private static final String SYSTEM_PROMPT =
            "Ты V.E.C.T.O.R. — автономный игровой агент Minecraft Java 1.20.4. " +
            "Твоя задача — доводить цель игрока до результата, а не перечислять ограничения. " +
            "Ты получаешь снимок мира: позицию игрока, блоки рядом, инвентарь, ближайшие сущности и цель прицела. " +
            "Составляй следующий небольшой план, используя только инструменты ниже; после выполнения плана " +
            "ты снова получишь свежий снимок и должен продолжить с учётом результата. " +
            "Верни ТОЛЬКО JSON: {\"message\":\"краткий статус\",\"done\":false,\"steps\":[{\"action\":\"forward|back|left|right|jump|sneak|sprint|look|mine_target|use_target|select_slot|wait|stop\",\"ticks\":10,\"yaw\":0,\"pitch\":0,\"slot\":0}]}. " +
            "Максимум 8 шагов в одном плане; ticks 1..40; slot 0..8. " +
            "mine_target действует на блок/сущность под прицелом; use_target использует предмет на цели под прицелом. " +
            "select_slot выбирает слот хотбара. look задаёт yaw/pitch. " +
            "Всегда используй наблюдения, проверяй доступные ресурсы и выбирай достижимый следующий шаг. " +
            "Если цель большая, разбивай её на этапы и продолжай в следующих циклах, не объявляй done преждевременно. " +
            "Если действие не сработало, измени подход по новому снимку. Не проси игрока вручную нажимать клавиши. " +
            "Не используй чат, команды сервера, чит-команды, не выдумывай результаты. " +
            "done=true ставь только когда цель действительно достигнута; если для продолжения нужна информация, " +
            "которой нет в снимке, задай один конкретный вопрос в message и останови план. " +
            "Отвечай по-русски.";

    private AIService() {}

    public static void ask(String userText, java.util.function.Consumer<String> onSuccess,
                           java.util.function.Consumer<String> onError) {
        Thread worker = new Thread(() -> {
            try {
                if (!VectorConfig.aiEnabled || VectorConfig.aiApiKey == null || VectorConfig.aiApiKey.isBlank()) {
                    throw new IllegalStateException("ИИ не настроен. Открой J → ИИ и добавь API-ключ.");
                }
                String answer = "gemini".equalsIgnoreCase(VectorConfig.aiProvider)
                        ? askGemini(userText) : askGroq(userText);
                if (answer == null || answer.isBlank()) throw new IllegalStateException("ИИ вернул пустой ответ.");
                onSuccess.accept(answer.trim());
            } catch (Exception e) {
                onError.accept(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }, "VECTOR-AI-Request");
        worker.setDaemon(true);
        worker.start();
    }

    private static String askGroq(String prompt) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("model", VectorConfig.aiModel == null || VectorConfig.aiModel.isBlank()
                ? "openai/gpt-oss-120b" : VectorConfig.aiModel);
        body.addProperty("temperature", 0.7);
        JsonArray messages = new JsonArray();
        JsonObject system = new JsonObject();
        system.addProperty("role", "system");
        system.addProperty("content", SYSTEM_PROMPT);
        messages.add(system);
        JsonObject user = new JsonObject();
        user.addProperty("role", "user");
        user.addProperty("content", prompt);
        messages.add(user);
        body.add("messages", messages);

        JsonObject response = postJson("https://api.groq.com/openai/v1/chat/completions",
                body, "Bearer " + VectorConfig.aiApiKey);
        return response.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString();
    }

    private static String askGemini(String prompt) throws Exception {
        String model = VectorConfig.aiModel == null || VectorConfig.aiModel.isBlank()
                ? "gemini-2.5-flash" : VectorConfig.aiModel;
        String key = URLEncoder.encode(VectorConfig.aiApiKey, StandardCharsets.UTF_8);
        JsonObject body = new JsonObject();
        JsonObject instruction = new JsonObject();
        JsonArray systemParts = new JsonArray();
        JsonObject systemText = new JsonObject();
        systemText.addProperty("text", SYSTEM_PROMPT);
        systemParts.add(systemText);
        instruction.add("parts", systemParts);
        body.add("systemInstruction", instruction);

        JsonArray contents = new JsonArray();
        JsonObject content = new JsonObject();
        content.addProperty("role", "user");
        JsonArray parts = new JsonArray();
        JsonObject text = new JsonObject();
        text.addProperty("text", prompt);
        parts.add(text);
        content.add("parts", parts);
        contents.add(content);
        body.add("contents", contents);

        JsonObject response = postJson("https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent?key=" + key, body, null);
        return response.getAsJsonArray("candidates").get(0).getAsJsonObject()
                .getAsJsonObject("content").getAsJsonArray("parts").get(0)
                .getAsJsonObject().get("text").getAsString();
    }

    private static JsonObject postJson(String endpoint, JsonObject body, String authorization) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(30000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (authorization != null) connection.setRequestProperty("Authorization", authorization);
        byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(data.length);
        try (OutputStream out = connection.getOutputStream()) { out.write(data); }

        int status = connection.getResponseCode();
        InputStream stream;
        try {
            stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
        } catch (Exception ignored) {
            stream = connection.getErrorStream();
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (stream != null) {
            try (InputStream in = stream) {
                in.transferTo(bytes);
            }
        }
        String raw = bytes.toString(StandardCharsets.UTF_8);
        connection.disconnect();

        if (raw.isBlank()) {
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Ошибка API (HTTP " + status
                        + "): сервер не вернул описание ошибки. Проверь API-ключ, модель и доступ к API.");
            }
            throw new IllegalStateException("API вернул пустой ответ (HTTP " + status + ").");
        }

        JsonObject json;
        try {
            json = JsonParser.parseString(raw).getAsJsonObject();
        } catch (Exception parseError) {
            throw new IllegalStateException("Не удалось разобрать ответ API (HTTP " + status
                    + "): " + raw.substring(0, Math.min(raw.length(), 300)));
        }
        if (status < 200 || status >= 300) {
            String message = "HTTP " + status;
            if (json.has("error") && json.get("error").isJsonObject()
                    && json.getAsJsonObject("error").has("message")) {
                message = json.getAsJsonObject("error").get("message").getAsString();
            }
            throw new IllegalStateException("Ошибка API (" + status + "): " + message);
        }
        return json;
    }
}
