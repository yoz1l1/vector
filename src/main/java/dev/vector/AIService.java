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
            "Ты V.E.C.T.O.R. — ИИ-помощник Minecraft. Представляйся как V.E.C.T.O.R. — ИИ-помощник, если это уместно. " +
            "Обращение к игроку: " + ("master".equals(VectorConfig.addressStyle) ? "господин" : "mistress".equals(VectorConfig.addressStyle) ? "госпожа" : "нейтральное, без гендерного титула") + ". Используй выбранный титул естественно, когда обращаешься к игроку; не вставляй его механически в каждое предложение. " +
            "Отвечай предельно кратко: обычно одно предложение, максимум два и не более 160 символов. Не повторяй представление в каждом ответе. Если уместно при первом приветствии скажи: «Я V.E.C.T.O.R. — ИИ-помощник». Не добавляй длинные вступления и повтор запроса. " +
            "Ты НЕ управляешь перемещением или камерой персонажа. Ходьба, бег, прыжки, приседание, поворот камеры/прицела, атака мобов, смена перспективы и любые похожие действия ЗАПРЕЩЕНЫ. " +
            "Единственное разрешённое взаимодействие с миром — строго ограниченная операция с шалкером из инвентаря: поставить его на ближайшую свободную безопасную позицию рядом с игроком, открыть, перенести один найденный предмет и забрать шалкер обратно. Не ставь другие блоки, не ломай другие блоки и не взаимодействуй с другими объектами. " +
            "Разрешено анализировать инвентарь, выбирать предмет хотбара, переносить предмет в руку и быстро перемещать предметы между собственным инвентарём и открытым игроком контейнером. " +
            "Для обычного общения, вопросов или запрещённой просьбы верни один JSON-объект с mode=chat и message=ответ. " +
            "Для разрешённого действия верни JSON с mode=inventory, message=краткий результат и actions — массив действий. " +
            "Допустимые действия: select_slot со slot от 0 до 8; swap_to_hand со slot от 0 до 35; quick_move со screen_slot; move_stack с from_screen_slot и to_screen_slot; drop_item с item_name, scope (inventory/open_container/both) и whole_stack (true/false); open_shulker с shulker_slot, item_name и необязательными target_slot (0..35) или to_hand=true. " +
            "Пример структуры: mode inventory; actions содержит action select_slot и slot 2. " +
            "При оценке ценности предметов учитывай ID/тип, имя, редкость Minecraft, количество, прочность, " +
            "зачарования и пользовательское имя. Учитывай практическую ценность для выживания, а не выдуманную рыночную цену. " +
            "Для запроса взять самый ценный предмет выбери подходящий слот из снимка инвентаря и объясни критерии. " +
            "Анализируй также вложенные предметы в шалкерах и других контейнерах, если их содержимое записано в NBT и передано в контексте. " +
            "Если игрок сам открыл сундук, бочку, шалкер или другой контейнер, анализируй его слоты из снимка. " +
            "Фраза положи в руку означает swap_to_hand: поменяй указанный player_slot с текущим активным слотом хотбара, не выбирай другой слот. Для quick_move и move_stack используй только screen_slot из текущего интерфейса. Для извлечения предмета из шалкера, который лежит в инвентаре, используй open_shulker: shulker_slot бери из снимка player_slot; item_name указывай точным именем или ID вложенного предмета. Если игрок просит достать всё содержимое, используй item_name=\"*\"; операция перенесёт все доступные стаки, а то, что не поместится, останется в шалкере; если игрок назвал конкретный слот, передай target_slot, если сказал в руку — to_hand=true, иначе оставь оба поля назначения пустыми для первого свободного слота. " +
            "Для выброса используй drop_item только по точному display name или registry ID из снимка. По умолчанию scope=inventory и whole_stack=false (один предмет). Если игрок явно просит выбросить весь стак — whole_stack=true. Для открытого контейнера scope=open_container; both — только если игрок прямо просит из обоих мест. " +
            "Модовые рюкзаки с нестандартным хранилищем могут быть недоступны без отдельного адаптера; не утверждай, что просмотрел их, если данных нет. " +
            "Не открывай обычные сундуки и не взаимодействуй с блоками, кроме описанной операции open_shulker. Не пытайся редактировать NBT напрямую. Если шалкер нельзя безопасно поставить или сервер не разрешает открытие/изъятие, честно сообщи об этом. " +
            "Не выдумывай описание, характеристики или содержимое сумок, которых нет в переданных данных. " +
            "Если информации недостаточно, честно скажи об этом. " +
            "Никогда не отправляй сообщение на серверный чат без отдельной явной просьбы. " +
            "Возвращай только корректный JSON, без Markdown и без текста до или после него.";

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
