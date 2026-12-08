package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Identifier;

public final class GameAgent {
    private static boolean waiting;

    private GameAgent() {}

    public static void start(MinecraftClient client, String request) {
        waiting = true;
        VectorHud.setRequest(request);
        VectorHud.setResponse("Анализирую запрос и инвентарь...");
        String context = "ОБРАЩЕНИЕ: " + ("master".equals(VectorConfig.addressStyle) ? "господин" : "mistress".equals(VectorConfig.addressStyle) ? "госпожа" : "нейтральное") + "\nЗАПРОС ИГРОКА: " + request + "\n\n" + inventorySnapshot(client)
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
        StringBuilder out = new StringBuilder("ИНВЕНТАРЬ И ВЛОЖЕННЫЕ ПРЕДМЕТЫ:\n");
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            appendStack(out, stack, "player_slot=" + i, true);
        }

        if (client.player.currentScreenHandler != client.player.playerScreenHandler) {
            out.append("\nОТКРЫТЫЙ ЭКРАН КОНТЕЙНЕРА (только просмотр, игрок открыл его сам):\n");
            int containerSlot = 0;
            for (int screenIndex = 0; screenIndex < client.player.currentScreenHandler.slots.size(); screenIndex++) {\n                Slot slot = client.player.currentScreenHandler.slots.get(screenIndex);
                ItemStack stack = slot.getStack();
                if (slot.inventory == client.player.getInventory()) {
                    if (!stack.isEmpty()) appendStack(out, stack, "player_slot=" + slot.getIndex() + "; screen_slot=" + screenIndex, true);
                    continue;
                }
                if (!stack.isEmpty()) appendStack(out, stack, "container_slot=" + containerSlot + "; screen_slot=" + screenIndex, true);
                containerSlot++;
            }
            if (containerSlot == 0) out.append("Внешние слоты контейнера не обнаружены.\n");
        } else {
            out.append("\nКонтейнер не открыт. Я не открываю сундуки самостоятельно.\n");
        }
        out.append("Выбранный слот хотбара: ").append(client.player.getInventory().selectedSlot);
        return out.toString();
    }

    private static void appendStack(StringBuilder out, ItemStack stack, String location, boolean inspectNested) {
        out.append(location)
                .append("; id=").append(Registries.ITEM.getId(stack.getItem()))
                .append("; name=").append(stack.getName().getString())
                .append("; count=").append(stack.getCount())
                .append("; rarity=").append(stack.getRarity().name())
                .append("; damage=").append(stack.getDamage()).append("/").append(stack.getMaxDamage())
                .append("; enchanted=").append(stack.hasEnchantments());
        if (stack.hasCustomName()) out.append("; custom_name=true");
        out.append('\n');
        if (inspectNested && stack.hasNbt()) {
            NbtCompound nbt = stack.getNbt();
            if (nbt != null) appendNestedItems(out, nbt, location + "/contents", 0);
        }
    }

    private static void appendNestedItems(StringBuilder out, NbtElement element, String path, int depth) {
        if (depth > 8) return;
        if (element instanceof NbtCompound compound) {
            if (compound.contains("id", NbtElement.STRING_TYPE)
                    && (compound.contains("Count", NbtElement.BYTE_TYPE)
                    || compound.contains("count"))) {
                String rawId = compound.getString("id");
                Identifier id = Identifier.tryParse(rawId);
                if (id != null && Registries.ITEM.containsId(id)) {
                    int count = compound.contains("Count", NbtElement.BYTE_TYPE)
                            ? compound.getByte("Count") & 0xFF : compound.getInt("count");
                    out.append("  nested_item at ").append(path)
                            .append("; id=").append(id)
                            .append("; name=").append(Registries.ITEM.get(id).getName().getString())
                            .append("; count=").append(count).append('\n');
                }
            }
            for (String key : compound.getKeys()) {
                NbtElement child = compound.get(key);
                if (child != null) appendNestedItems(out, child, path + "/" + key, depth + 1);
            }
        } else if (element instanceof NbtList list) {
            for (int i = 0; i < list.size(); i++) {
                appendNestedItems(out, list.get(i), path + "[" + i + "]", depth + 1);
            }
        }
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
            if ("select_slot".equals(type)) {
                if (slot < 0 || slot > 8) throw new IllegalArgumentException("Индекс хотбара вне диапазона 0..8.");
                if (slot > 8) throw new IllegalArgumentException("Для выбора руки нужен слот хотбара.");
                client.player.getInventory().selectedSlot = slot;
            } else if ("swap_to_hand".equals(type)) {
                if (slot < 0 || slot > 35) throw new IllegalArgumentException("Индекс инвентаря вне диапазона 0..35.");
                int screenSlot = -1;
                for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
                    Slot candidate = client.player.currentScreenHandler.slots.get(i);
                    if (candidate.inventory == client.player.getInventory() && candidate.getIndex() == slot) {
                        screenSlot = i;
                        break;
                    }
                }
                if (screenSlot < 0) throw new IllegalArgumentException("Не удалось найти слот предмета в открытом интерфейсе.");
                client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId, screenSlot,
                        client.player.getInventory().selectedSlot, SlotActionType.SWAP, client.player);
            } else if ("quick_move".equals(type)) {
                if (client.player.currentScreenHandler == client.player.playerScreenHandler)
                    throw new IllegalArgumentException("Сначала самостоятельно открой контейнер.");
                int screenSlot = action.has("screen_slot") ? action.get("screen_slot").getAsInt() : -1;
                if (screenSlot < 0 || screenSlot >= client.player.currentScreenHandler.slots.size())
                    throw new IllegalArgumentException("Индекс слота интерфейса вне диапазона.");
                Slot candidate = client.player.currentScreenHandler.slots.get(screenSlot);
                if (candidate.getStack().isEmpty()) throw new IllegalArgumentException("Слот пуст.");
                client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId,
                        screenSlot, 0, SlotActionType.QUICK_MOVE, client.player);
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
