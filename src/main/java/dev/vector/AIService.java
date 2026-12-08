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

/** Sends recognized text (never microphone audio) to the configured AI providers. */
public final class AIService {
    private static final String SYSTEM_PROMPT =
            "Ты V.E.C.T.O.R. — ИИ-помощник Minecraft. Отвечай кратко: обычно одно предложение, максимум два и не более 160 символов. " +
            "Пол игрока для грамматических форм: " + ("female".equalsIgnoreCase(VectorConfig.voiceGender) ? "женский" : "мужской") + ". Не используй титулы и обращения вроде господин/госпожа. " +
            "Ты НЕ управляешь перемещением или камерой персонажа. Ходьба, бег, прыжки, приседание, поворот камеры/прицела, атака мобов, смена перспективы и любые похожие действия ЗАПРЕЩЕНЫ. " +
            "Разрешено анализировать инвентарь, выбирать предмет хотбара, переносить предмет в руку и перемещать предметы между собственным инвентарём и открытым игроком контейнером. " +
            "Для обычного общения, вопросов или запрещённой просьбы верни JSON с mode=chat и message=ответ. Для разрешённого действия верни JSON с mode=inventory, message и actions. " +
            "Допустимые действия: select_slot со slot 0..8; swap_to_hand со slot 0..35; quick_move со screen_slot; move_stack с from_screen_slot и to_screen_slot; drop_item с item_name, scope и whole_stack; open_bag с bag_slot, item_name и необязательными target_slot (0..35) или to_hand=true. " +
            "Для сумки на основе предмета используй open_bag: VECTOR должен активировать предмет сумки правым кликом из хотбара и дождаться открытия интерфейса сервером. Не ставь предмет сумки как блок и не редактируй NBT или bags:bag-storage напрямую. После открытия интерфейса ищи предмет в его слотах и перемещай его стандартными действиями контейнера. " +
            "Содержимое сумки можно считать подтверждённым только после открытия серверного интерфейса. Если сервер не открыл GUI, сообщи об этом и не выдумывай содержимое. " +
            "Для запроса достать всё из сумки укажи item_name=\"*\"; предметы перемещаются QUICK_MOVE, оставшиеся при нехватке места остаются в сумке. Для конкретного предмета используй точное имя или registry ID из открытого интерфейса. " +
            "Для шалкеров в инвентаре не используй автоматическую установку и ломание блока без отдельного разрешения пользователя. Анализируй вложенные NBT-данные только как справочную информацию. " +
            "Для фразы положи в руку используй toHand=true и сохрани прежний предмет из активной руки в свободный слот. " +
            "Для выброса используй drop_item только по точному display name или registry ID; по умолчанию scope=inventory и whole_stack=false. " +
            "Не отправляй сообщения в серверный чат без отдельной явной просьбы. Возвращай только корректный JSON без Markdown.";

    private AIService() {}

    public static void ask(String userText, java.util.function.Consumer<String> onSuccess,
                           java.util.function.Consumer<String> onError) {
        Thread worker = new Thread(() -> {
            try {
                if (!VectorConfig.aiEnabled) throw new IllegalStateException("ИИ отключён. Включи его в меню VECTOR.");
                String primary = "gemini".equalsIgnoreCase(VectorConfig.aiProvider) ? "gemini" : "groq";
                String secondary = "groq".equals(primary) ? "gemini" : "groq";
                if (apiKey(primary).isBlank() && !apiKey(secondary).isBlank()) primary = secondary;
                String answer;
                String used = primary;
                try {
                    answer = request(primary, userText);
                } catch (ApiException first) {
                    secondary = "groq".equals(primary) ? "gemini" : "groq";
                    String secondaryKey = apiKey(secondary);
                    if (VectorConfig.aiAutoFallback && first.isQuotaFailure() && !secondaryKey.isBlank()) {
                        answer = request(secondary, userText);
                        used = secondary;
                    } else {
                        throw first;
                    }
                }
                if (answer == null || answer.isBlank()) throw new IllegalStateException("ИИ вернул пустой ответ.");
                if (!used.equals(primary)) VectorHud.setProviderNotice("Лимит " + primary.toUpperCase() + " исчерпан — переключено на " + used.toUpperCase());
                onSuccess.accept(answer.trim());
            } catch (Exception e) {
                onError.accept(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }, "VECTOR-AI-Request");
        worker.setDaemon(true);
        worker.start();
    }

    private static String apiKey(String provider) {
        return "gemini".equals(provider) ? safe(VectorConfig.geminiApiKey) : safe(VectorConfig.groqApiKey);
    }

    private static String request(String provider, String prompt) throws Exception {
        String key = apiKey(provider);
        if (key.isBlank()) throw new IllegalStateException("Не задан API-ключ " + provider.toUpperCase() + ".");
        return "gemini".equals(provider) ? askGemini(prompt, key) : askGroq(prompt, key);
    }

    private static String safe(String value) { return value == null ? "" : value.trim(); }

    private static String askGroq(String prompt, String key) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("model", safe(VectorConfig.groqModel).isBlank() ? "openai/gpt-oss-120b" : VectorConfig.groqModel);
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
        JsonObject response = postJson("https://api.groq.com/openai/v1/chat/completions", body, "Bearer " + key);
        return response.getAsJsonArray("choices").get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString();
    }

    private static String askGemini(String prompt, String key) throws Exception {
        String model = safe(VectorConfig.geminiModel).isBlank() ? "gemini-2.5-flash" : VectorConfig.geminiModel;
        String encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8);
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
                + model + ":generateContent?key=" + encodedKey, body, null);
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
        InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (stream != null) try (InputStream in = stream) { in.transferTo(bytes); }
        String raw = bytes.toString(StandardCharsets.UTF_8);
        connection.disconnect();
        if (status < 200 || status >= 300) {
            String message = raw.isBlank() ? "сервер не вернул описание ошибки" : raw.substring(0, Math.min(raw.length(), 900));
            try {
                JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
                if (json.has("error")) {
                    if (json.get("error").isJsonObject() && json.getAsJsonObject("error").has("message"))
                        message = json.getAsJsonObject("error").get("message").getAsString();
                    else message = json.get("error").toString();
                }
            } catch (Exception ignored) {}
            throw new ApiException(status, message);
        }
        if (raw.isBlank()) throw new IllegalStateException("API вернул пустой ответ (HTTP " + status + ").");
        try { return JsonParser.parseString(raw).getAsJsonObject(); }
        catch (Exception e) { throw new IllegalStateException("Не удалось разобрать ответ API (HTTP " + status + ")."); }
    }

    private static final class ApiException extends Exception {
        private final int status;
        private final String detail;
        private ApiException(int status, String detail) {
            super("Ошибка API (HTTP " + status + "): " + detail);
            this.status = status;
            this.detail = detail == null ? "" : detail.toLowerCase(java.util.Locale.ROOT);
        }
        private boolean isQuotaFailure() {
            return status == 429 || detail.contains("resource_exhausted") || detail.contains("quota")
                    || detail.contains("rate limit") || detail.contains("rate_limit")
                    || detail.contains("too many requests");
        }
    }
}
