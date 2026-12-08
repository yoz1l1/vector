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

        // Fixed, explicit allow-list of server menu commands. Never pass arbitrary
        // recognized speech through as a slash command.
        String normalized = command.replaceAll("[!?.]+$", "").trim();
        String serverCommand = switch (normalized) {
            case "открой паспорт", "открой мне паспорт", "паспорт" -> "pass";
            case "открой медкарту", "открой мед карту", "медкарта", "мед карта" -> "medcard";
            case "открой вызовы", "открой вызов", "вызовы", "вызов" -> "calls";
            default -> null;
        };
        if (serverCommand != null) {
            client.player.networkHandler.sendChatCommand(serverCommand);
            feedback(client, switch (serverCommand) {
                case "pass" -> "Открываю паспорт.";
                case "medcard" -> "Открываю медицинскую карту.";
                default -> "Открываю вызовы.";
            });
            return true;
        }

        String message = extractChatMessage(spokenText.trim());
        if (message != null) {
            if (message.isBlank()) {
                feedback(client, "Не расслышал текст для чата.");
            } else if (message.startsWith("/")) {
                feedback(client, "Произвольные slash-команды запрещены. Доступны только паспорт, медкарта и вызовы.");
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
