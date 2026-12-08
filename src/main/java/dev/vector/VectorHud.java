package dev.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.List;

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
        visibleUntil = System.currentTimeMillis() + 30000;
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options == null || client.options.hudHidden) return;
        if (System.currentTimeMillis() > visibleUntil || (request.isBlank() && response.isBlank())) return;

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int maxWidth = Math.min(440, screenWidth - 24);
        int innerWidth = maxWidth - 20;
        List<net.minecraft.text.OrderedText> requestLines =
                client.textRenderer.wrapLines(Text.literal("Вы: " + request), innerWidth);
        List<net.minecraft.text.OrderedText> responseLines =
                client.textRenderer.wrapLines(Text.literal("V.E.C.T.O.R.: " + response), innerWidth);

        int lineHeight = 11;
        int availableHeight = Math.max(55, screenHeight - 36);
        int maxLines = Math.max(3, (availableHeight - 24) / lineHeight);
        int totalLines = requestLines.size() + responseLines.size();
        int shownLines = Math.min(totalLines, maxLines);
        int panelHeight = shownLines * lineHeight + 20;
        int x = (screenWidth - maxWidth) / 2;
        int y = Math.max(8, screenHeight - panelHeight - 58);

        context.fill(x, y, x + maxWidth, y + panelHeight, 0xE51A2633);
        context.fill(x, y, x + maxWidth, y + 2, 0xFF55D8FF);
        context.drawText(client.textRenderer, Text.literal("V.E.C.T.O.R.  /  ASSISTANT"),
                x + 10, y + 8, 0xFF7EDFFF, false);

        int drawY = y + 22;
        int remaining = maxLines;
        for (net.minecraft.text.OrderedText line : requestLines) {
            if (remaining-- <= 0) break;
            context.drawText(client.textRenderer, line, x + 10, drawY, 0xFFCAD7E2, false);
            drawY += lineHeight;
        }
        for (net.minecraft.text.OrderedText line : responseLines) {
            if (remaining-- <= 0) break;
            context.drawText(client.textRenderer, line, x + 10, drawY, 0xFFFFFFFF, false);
            drawY += lineHeight;
        }
        if (totalLines > maxLines) {
            context.drawText(client.textRenderer, Text.literal("Ответ слишком велик для экрана — сократите запрос."),
                    x + 10, y + panelHeight - 11, 0xFFFFC477, false);
        }
    }
}
