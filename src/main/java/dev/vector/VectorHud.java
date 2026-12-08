package dev.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/** Private client HUD messages; nothing is sent to the server chat. */
public final class VectorHud {
    private static volatile String request = "";
    private static volatile String response = "";
    private static volatile long visibleUntil;
    private static volatile long shownAt;

    private VectorHud() {}

    public static void setRequest(String value) {
        request = value == null ? "" : value;
        response = "";
        shownAt = System.currentTimeMillis();
        visibleUntil = shownAt + 5000L;
    }

    public static void setResponse(String value) {
        response = value == null ? "" : value;
        if (shownAt == 0L) shownAt = System.currentTimeMillis();
        visibleUntil = System.currentTimeMillis() + 5000L;
    }

    public static void clear() {
        request = "";
        response = "";
        shownAt = 0L;
        visibleUntil = 0L;
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options == null || client.options.hudHidden) return;

        long now = System.currentTimeMillis();
        if (now >= visibleUntil || (request.isBlank() && response.isBlank())) {
            clear();
            return;
        }

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int maxWidth = Math.min(460, screenWidth - 24);
        if (maxWidth < 160) return;
        int innerWidth = maxWidth - 22;

        List<net.minecraft.text.OrderedText> lines = new ArrayList<>();
        if (!request.isBlank()) {
            lines.addAll(client.textRenderer.wrapLines(Text.literal("Вы: " + request), innerWidth));
        }
        if (!response.isBlank()) {
            lines.addAll(client.textRenderer.wrapLines(Text.literal("V.E.C.T.O.R.: " + response), innerWidth));
        }

        int lineHeight = 11;
        int maxPanelHeight = Math.max(42, Math.min(150, screenHeight - 28));
        int maxLines = Math.max(1, (maxPanelHeight - 30) / lineHeight);
        if (lines.size() > maxLines) {
            // Keep the newest lines visible; the assistant is instructed to keep answers concise.
            lines = new ArrayList<>(lines.subList(lines.size() - maxLines, lines.size()));
        }

        int panelHeight = lines.size() * lineHeight + 28;
        int x = (screenWidth - maxWidth) / 2;
        int y = Math.max(8, screenHeight - panelHeight - 54);
        float fade = MathHelper.clamp((visibleUntil - now) / 650.0f, 0.0f, 1.0f);
        int alpha = MathHelper.clamp((int) (229 * fade), 0, 229);
        int bg = (alpha << 24) | 0x001A2633;
        int accent = (MathHelper.clamp((int) (255 * fade), 0, 255) << 24) | 0x0055D8FF;
        int primary = (MathHelper.clamp((int) (255 * fade), 0, 255) << 24) | 0x00FFFFFF;
        int secondary = (MathHelper.clamp((int) (210 * fade), 0, 255) << 24) | 0x00CAD7E2;

        context.fill(x, y, x + maxWidth, y + panelHeight, bg);
        context.fill(x, y, x + maxWidth, y + 2, accent);
        context.drawText(client.textRenderer, Text.literal("V.E.C.T.O.R.  /  ИИ-ПОМОЩНИК"),
                x + 10, y + 7, accent, false);

        int drawY = y + 20;
        for (net.minecraft.text.OrderedText line : lines) {
            boolean isResponse = !response.isBlank()
                    && lines.indexOf(line) >= 0;
            context.drawText(client.textRenderer, line, x + 10, drawY,
                    isResponse ? primary : secondary, false);
            drawY += lineHeight;
        }
    }
}
