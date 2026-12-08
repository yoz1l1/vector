package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;

public final class GameAgent {
    private static boolean waiting;

    private GameAgent() {}

    public static void start(MinecraftClient client, String request) {
        waiting = true;
        VectorHud.setRequest(request);
        VectorHud.setResponse("Анализирую запрос и инвентарь...");
        String context = "ЗАПРОС ИГРОКА: " + request + "\n\n" + inventorySnapshot(client)
                + "\n\nОпредели: это обычный разговор или разрешённое действие с инвентарём. "
                + "Если разговор — ответь в режиме chat. Если действие — выполни только допустимое действие.";
        AIService.ask(context,
                answer -> MinecraftClient.getInstance().execute(() -> {
                    waiting = false;
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.player == null) return;
                    try {
                        acceptResponse(mc, answer);
                    } catch (Exception ex) {
                        VectorHud.setResponse("Не удалось обработать ответ: " + ex.getMessage());
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
                    waiting = false;
                    VectorHud.setResponse("Ошибка ИИ: " + error);
                }));
    }

    private static String inventorySnapshot(MinecraftClient client) {
        if (client.player == null) return "Инвентарь недоступен.";
        StringBuilder out = new StringBuilder("ИНВЕНТАРЬ (индексы 0..35; 0..8 — хотбар):\n");
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            out.append("slot=").append(i)
                    .append("; id=").append(Registries.ITEM.getId(stack.getItem()))
                    .append("; name=").append(stack.getName().getString())
                    .append("; count=").append(stack.getCount())
                    .append("; rarity=").append(stack.getRarity().name())
                    .append("; damage=").append(stack.getDamage()).append("/").append(stack.getMaxDamage())
                    .append("; enchanted=").append(stack.hasEnchantments());
            if (stack.hasCustomName()) out.append("; custom_name=true");
            out.append('\n');
        }
        out.append("Выбранный слот хотбара: ").append(client.player.getInventory().selectedSlot);
        return out.toString();
    }

    private static void acceptResponse(MinecraftClient client, String raw) {
        String json = raw.trim();
        if (json.startsWith("```")) {
            json = json.replaceFirst("^\\\\`\\\\`\\\\`(?:json)?\\\\s*", "");
            json = json.replaceFirst("\\\\s*\\\\`\\\\`\\\\`$", "");
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String mode = root.has("mode") ? root.get("mode").getAsString() : "chat";
        String message = root.has("message") ? root.get("message").getAsString() : "Готово.";
        if ("chat".equalsIgnoreCase(mode)) {
            VectorHud.setResponse(message);
            return;
        }
        if (!"inventory".equalsIgnoreCase(mode)) {
            VectorHud.setResponse("Этот тип действий запрещён. Я работаю только с инвентарём и общением.");
            return;
        }
        JsonArray actions = root.getAsJsonArray("actions");
        if (actions == null || actions.size() > 4) throw new IllegalArgumentException("Некорректный список действий.");
        for (JsonElement element : actions) {
            JsonObject action = element.getAsJsonObject();
            String type = action.get("action").getAsString();
            int slot = action.has("slot") ? action.get("slot").getAsInt() : -1;
            if (slot < 0 || slot > 35) throw new IllegalArgumentException("Индекс слота вне диапазона 0..35.");
            if ("select_slot".equals(type)) {
                if (slot > 8) throw new IllegalArgumentException("Для выбора руки нужен слот хотбара.");
                client.player.getInventory().selectedSlot = slot;
            } else if ("swap_to_hand".equals(type)) {
                int screenSlot = slot < 9 ? 36 + slot : slot;
                client.interactionManager.clickSlot(0, screenSlot,
                        client.player.getInventory().selectedSlot, SlotActionType.SWAP, client.player);
            } else {
                throw new IllegalArgumentException("Действие запрещено: " + type);
            }
        }
        VectorHud.setResponse(message);
    }

    public static void tick(MinecraftClient client) {
        // Intentionally no player movement, camera, attack, or world-interaction controls.
    }

    public static void cancel(MinecraftClient client) {
        waiting = false;
    }
}
