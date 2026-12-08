package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

import java.util.ArrayDeque;
import java.util.Queue;

/** Executes only a small, validated set of ordinary in-game controls. */
public final class GameAgent {
    private static final Queue<Step> STEPS = new ArrayDeque<>();
    private static Step current;
    private static int remaining;
    private static String lastPlanMessage = "";

    private record Step(String action, int ticks, float yaw, float pitch) {}

    private GameAgent() {}

    public static void acceptPlan(MinecraftClient client, String raw) {
        String jsonText = raw.trim();
        if (jsonText.startsWith("```")) {
            jsonText = jsonText.replaceFirst("^\\`\\`\\`(?:json)?\\s*", "");
            jsonText = jsonText.replaceFirst("\\s*\\`\\`\\`$", "");
        }
        JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
        JsonArray steps = root.getAsJsonArray("steps");
        if (steps == null || steps.size() > 12) throw new IllegalArgumentException("ожидался список до 12 шагов");
        STEPS.clear();
        releaseKeys(client);
        for (JsonElement element : steps) {
            JsonObject item = element.getAsJsonObject();
            String action = item.get("action").getAsString().toLowerCase();
            if (!action.matches("forward|back|left|right|jump|sneak|sprint|use|attack|look|wait|stop"))
                throw new IllegalArgumentException("неподдерживаемое действие: " + action);
            int ticks = item.has("ticks") ? item.get("ticks").getAsInt() : 1;
            if (ticks < 1 || ticks > 100) throw new IllegalArgumentException("длительность шага вне диапазона");
            float yaw = item.has("yaw") ? item.get("yaw").getAsFloat() : 0;
            float pitch = item.has("pitch") ? item.get("pitch").getAsFloat() : 0;
            STEPS.add(new Step(action, ticks, yaw, Math.max(-90, Math.min(90, pitch))));
        }
        lastPlanMessage = root.has("message") ? root.get("message").getAsString() : "Выполняю план";
        VectorHud.setResponse(lastPlanMessage.isBlank() ? "Выполняю план..." : lastPlanMessage);
        current = null;
        remaining = 0;
        if (STEPS.isEmpty()) VectorHud.setResponse(lastPlanMessage.isBlank() ? "Для этой задачи нет доступных игровых действий." : lastPlanMessage);
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.options == null) return;
        if (current == null || remaining <= 0) {
            releaseKeys(client);
            current = STEPS.poll();
            if (current == null) return;
            remaining = current.ticks();
            apply(client, current);
        }
        if (--remaining <= 0) releaseKeys(client);
        if (current != null && remaining <= 0 && STEPS.isEmpty()) {
            current = null;
            VectorHud.setResponse((lastPlanMessage.isBlank() ? "План выполнен." : lastPlanMessage) + " • Готово");
        }
    }

    private static void apply(MinecraftClient client, Step step) {
        switch (step.action()) {
            case "forward" -> set(client.options.forwardKey, true);
            case "back" -> set(client.options.backKey, true);
            case "left" -> set(client.options.leftKey, true);
            case "right" -> set(client.options.rightKey, true);
            case "jump" -> set(client.options.jumpKey, true);
            case "sneak" -> set(client.options.sneakKey, true);
            case "sprint" -> { set(client.options.forwardKey, true); set(client.options.sprintKey, true); }
            case "use" -> set(client.options.useKey, true);
            case "attack" -> set(client.options.attackKey, true);
            case "look" -> {
                client.player.setYaw(step.yaw());
                client.player.setPitch(step.pitch());
            }
            case "wait", "stop" -> { }
        }
    }

    private static void set(KeyBinding key, boolean pressed) { key.setPressed(pressed); }

    private static void releaseKeys(MinecraftClient client) {
        if (client.options == null) return;
        set(client.options.forwardKey, false);
        set(client.options.backKey, false);
        set(client.options.leftKey, false);
        set(client.options.rightKey, false);
        set(client.options.jumpKey, false);
        set(client.options.sneakKey, false);
        set(client.options.sprintKey, false);
        set(client.options.useKey, false);
        set(client.options.attackKey, false);
    }
}
