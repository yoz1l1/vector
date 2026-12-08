package dev.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.text.Text;

/**
 * Small, explicit allow-list of local game actions.
 * Arbitrary server commands are never forwarded from voice input.
 */
public final class GameActions {
    private GameActions() {}

    public static boolean tryHandle(MinecraftClient client, String spokenText) {
        if (client == null || client.player == null || spokenText == null) return false;
        String command = spokenText.trim().toLowerCase(java.util.Locale.ROOT);

        if (command.matches("^(открой|открывай) (инвентарь|инвентарь игрока)$")
                || command.equals("инвентарь")) {
            client.setScreen(new InventoryScreen(client.player));
            feedback(client, "Открываю инвентарь.");
            return true;
        }

        if (command.matches("^(закрой|закрывай) (инвентарь|окно)$")
                || command.equals("закрой меню")) {
            client.setScreen(null);
            feedback(client, "Закрываю окно.");
            return true;
        }

        if (command.matches("^(прыгни|прыгай|сделай прыжок)$")) {
            client.player.jump();
            feedback(client, "Прыжок.");
            return true;
        }

        String message = extractChatMessage(spokenText.trim());
        if (message != null) {
            if (message.isBlank()) {
                feedback(client, "Не расслышал текст для чата.");
            } else if (message.startsWith("/")) {
                feedback(client, "Голосовая отправка slash-команд отключена.");
            } else {
                client.player.networkHandler.sendChatMessage(message);
                feedback(client, "Отправлено в чат.");
            }
            return true;
        }

        return false;
    }

    private static String extractChatMessage(String text) {
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        String[] prefixes = {"напиши в чат ", "скажи в чат ", "отправь в чат "};
        for (String prefix : prefixes) {
            if (lower.startsWith(prefix)) return text.substring(prefix.length()).trim();
        }
        return null;
    }

    private static void feedback(MinecraftClient client, String message) {
        client.player.sendMessage(Text.literal("§bVECTOR§7: §f" + message), false);
    }
}
