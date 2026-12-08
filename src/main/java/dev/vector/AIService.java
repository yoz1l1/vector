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
            "Ты V.E.C.T.O.R. — русскоязычный ИИ-ассистент Minecraft Java 1.20.4. " +
            "Ты можешь общаться обычным языком, отвечать на вопросы и анализировать инвентарь. " +
            "СТРОГО ЗАПРЕЩЕНО управлять движением или камерой игрока: ходить, бежать, прыгать, приседать, " +
            "поворачивать взгляд/прицел, атаковать, использовать блоки/предметы в мире, менять перспективу. " +
            "Не предлагай и не генерируй такие действия ни при каких обстоятельствах. " +
            "Разрешённые действия сейчас: выбрать слот хотбара (select_slot, slot 0..8) и переставить предмет " +
            "из любого слота инвентаря в выбранную руку (swap_to_hand, slot 0..35). " +
            "Планируй только эти действия; максимум 8 шагов. " +
            "Если пользователь просто разговаривает или задаёт вопрос, верни JSON " +
            "{\\"mode\\":\\"chat\\",\\"message\\":\\"ответ по-русски\\"}. " +
            "Если пользователь просит выполнить разрешённое действие, верни JSON " +
            "{\\"mode\\":\\"plan\\",\\"message\\":\\"краткий статус\\" ,\\"done\\":true,\\"steps\\":[{\\"action\\":\\"select_slot|swap_to_hand\\",\\"slot\\":0}]}. " +
            "Если цель не относится к разрешённым действиям, объясни это в режиме chat и не выполняй ничего. " +
            "При оценке ценности предметов учитывай ID/тип предмета, отображаемое имя, редкость, количество, " +
            "прочность, зачарования и пользовательское имя, если оно есть. Не путай редкость Minecraft с рыночной " +
            "ценой: оценивай практическую ценность в контексте выживания и явно объясняй критерии. " +
            "Для просьбы взять самый ценный предмет выбери подходящий слот из переданного снимка инвентаря. " +
            "Не выдумывай характеристики, которых нет в снимке; если данных мало — скажи об этом. " +
            "Не отправляй сообщения в серверный чат без явной просьбы игрока. Отвечай естественно, без JSON в тексте ответа.";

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
