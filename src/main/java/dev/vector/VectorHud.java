package dev.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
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
    private static volatile String providerNotice = "";
    private static volatile long responseToken;

    private VectorHud() {}

    public static void setRequest(String value) {
        request = value == null ? "" : value;
        response = "";
        providerNotice = "";
        shownAt = System.currentTimeMillis();
        visibleUntil = shownAt + 5000L;
    }

    public static void setResponse(String value) {
        response = value == null ? "" : value;
        if (shownAt == 0L) shownAt = System.currentTimeMillis();
        long token = ++responseToken;
        visibleUntil = VectorConfig.ttsEnabled ? Long.MAX_VALUE : System.currentTimeMillis() + 5000L;
        if (!response.isBlank() && !response.startsWith("Анализирую")) {
            if (VectorConfig.voiceSounds) playVoiceSound();
            if (VectorConfig.ttsEnabled) {
                VoiceOutput.speak(response, () -> {
                    if (responseToken == token) {
                        request = "";
                        response = "";
                        visibleUntil = 0L;
                        shownAt = 0L;
                    }
                });
            }
        }
    }

    public static void playVoiceStart() {
        if (!VectorConfig.voiceSounds || MinecraftClient.getInstance().player == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        Identifier startEvent = switch (VectorConfig.voiceStartSound) {
            case "ping" -> Identifier.of("minecraft", "entity.experience_orb.pickup");
            case "soft" -> Identifier.of("minecraft", "block.note_block.hat");
            default -> Identifier.of("minecraft", "block.amethyst_block.chime");
        };
        client.getSoundManager().play(new PositionedSoundInstance(startEvent,
                SoundCategory.MASTER, VectorConfig.soundVolume, 1.35f, Random.create(), false, 0,
                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true));
    }

    private static void playVoiceSound() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        Identifier event = switch (VectorConfig.responseSound) {
            case "ping" -> Identifier.of("minecraft", "entity.experience_orb.pickup");
            case "soft" -> Identifier.of("minecraft", "block.note_block.hat");
            default -> Identifier.of("minecraft", "block.amethyst_block.chime");
        };
        client.getSoundManager().play(new PositionedSoundInstance(event, SoundCategory.MASTER,
                VectorConfig.soundVolume, 1.0f, Random.create(), false, 0,
                net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true));
    }

    public static void setProviderNotice(String value) { providerNotice = value == null ? "" : value; }

    public static void clear() {
        responseToken++;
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

        List<net.minecraft.text.OrderedText> requestLines = request.isBlank()
                ? new ArrayList<>() : client.textRenderer.wrapLines(Text.literal("Вы: " + request), innerWidth);
        List<net.minecraft.text.OrderedText> responseLines = response.isBlank()
                ? new ArrayList<>() : client.textRenderer.wrapLines(Text.literal("V.E.C.T.O.R.: " + response), innerWidth);
        int lineHeight = 11;
        int maxPanelHeight = Math.max(42, Math.min(150, screenHeight - 28));
        int maxLines = Math.max(1, (maxPanelHeight - 30) / lineHeight);
        int totalLines = requestLines.size() + responseLines.size();
        int visibleLines = Math.min(totalLines, maxLines);
        int skipped = Math.max(0, totalLines - maxLines);
        int panelHeight = visibleLines * lineHeight + 28;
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
        context.drawText(client.textRenderer, Text.literal(providerNotice.isBlank() ? "V.E.C.T.O.R.  /  ИИ-ПОМОЩНИК" : providerNotice), x + 10, y + 7, accent, false);
        int drawY = y + 20;
        int requestSkip = Math.min(skipped, requestLines.size());
        for (int i = requestSkip; i < requestLines.size() && drawY < y + panelHeight - 4; i++) {
            context.drawText(client.textRenderer, requestLines.get(i), x + 10, drawY, secondary, false);
            drawY += lineHeight;
        }
        int responseSkip = Math.max(0, skipped - requestLines.size());
        for (int i = responseSkip; i < responseLines.size() && drawY < y + panelHeight - 4; i++) {
            context.drawText(client.textRenderer, responseLines.get(i), x + 10, drawY, primary, false);
            drawY += lineHeight;
        }
    }
}
