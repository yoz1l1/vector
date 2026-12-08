package dev.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Private client HUD messages; nothing is sent to the server chat. */
public final class VectorHud {
    private static volatile String request = "";
    private static volatile String response = "";
    private static long visibleUntil;

    private VectorHud() {}

    public static void setRequest(String value) {
        request = value == null ? "" : value;
        visibleUntil = System.currentTimeMillis() + 15000;
    }

    public static void setResponse(String value) {
        response = value == null ? "" : value;
        visibleUntil = System.currentTimeMillis() + 20000;
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options == null || !client.options.hudHidden) return;
        if (System.currentTimeMillis() > visibleUntil || (request.isBlank() && response.isBlank())) return;
        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int maxWidth = Math.min(440, screenWidth - 24);
        String q = trim(client, "Ты: " + request, maxWidth);
        String a = trim(client, "VECTOR: " + response, maxWidth);
        int width = Math.max(client.textRenderer.getWidth(q), client.textRenderer.getWidth(a)) + 16;
        int x = (screenWidth - width) / 2;
        int y = screenHeight - 62;
        context.fill(x, y, x + width, y + 34, 0xB8202B36);
        context.drawText(client.textRenderer, Text.literal(q), x + 8, y + 6, 0xFFE7F2FA, false);
        context.drawText(client.textRenderer, Text.literal(a), x + 8, y + 20, 0xFF79DFFF, false);
    }

    private static String trim(MinecraftClient client, String value, int width) {
        if (client.textRenderer.getWidth(value) <= width) return value;
        String suffix = "...";
        while (!value.isEmpty() && client.textRenderer.getWidth(value + suffix) > width)
            value = value.substring(0, value.length() - 1);
        return value + suffix;
    }
}
