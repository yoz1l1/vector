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

        int sw = context.getScaledWindowWidth();
        int sh = context.getScaledWindowHeight();
        int panelWidth = Math.min(318, sw - 20);
        if (panelWidth < 150) return;
        int textWidth = panelWidth - 24;
        List<net.minecraft.text.OrderedText> req = request.isBlank()
                ? new ArrayList<>() : client.textRenderer.wrapLines(Text.literal(request), textWidth);
        List<net.minecraft.text.OrderedText> res = response.isBlank()
                ? new ArrayList<>() : client.textRenderer.wrapLines(Text.literal(response), textWidth);

        int maxTextLines = 4;
        int total = req.size() + res.size();
        int shown = Math.min(total, maxTextLines);
        int lineHeight = 10;
        int panelHeight = 27 + shown * lineHeight;
        int x = sw - panelWidth - 12;
        int y = Math.max(8, sh - panelHeight - 54);
        float fade = MathHelper.clamp((visibleUntil - now) / 550.0f, 0.0f, 1.0f);
        int a = MathHelper.clamp((int)(232 * fade), 0, 232);
        int edge = MathHelper.clamp((int)(245 * fade), 0, 245);
        int text = MathHelper.clamp((int)(255 * fade), 0, 255);

        context.fill(x - 1, y - 1, x + panelWidth + 1, y + panelHeight + 1, (edge << 24) | 0x0038BFE8);
        context.fill(x, y, x + panelWidth, y + panelHeight, (a << 24) | 0x000B1420);
        context.fill(x + 1, y + 1, x + panelWidth - 1, y + 2, (edge << 24) | 0x0075E6FF);
        context.fill(x + 7, y + 7, x + 9, y + panelHeight - 7, (edge << 24) | 0x0038CFFF);

        context.drawText(client.textRenderer, Text.literal("V E C T O R"), x + 15, y + 6,
                (text << 24) | 0x007DEBFF, true);
        context.drawText(client.textRenderer, Text.literal("VOICE LINK  /  ACTIVE"), x + panelWidth - 112, y + 7,
                (Math.min(text, 175) << 24) | 0x008DA7B8, false);

        int skip = Math.max(0, total - maxTextLines);
        int lineY = y + 19;
        int reqSkip = Math.min(skip, req.size());
        for (int i = reqSkip; i < req.size() && lineY < y + panelHeight - 3; i++) {
            context.drawText(client.textRenderer, req.get(i), x + 15, lineY,
                    (Math.min(text, 165) << 24) | 0x00AFC2D1, false);
            lineY += lineHeight;
        }
        int resSkip = Math.max(0, skip - req.size());
        for (int i = resSkip; i < res.size() && lineY < y + panelHeight - 3; i++) {
            context.drawText(client.textRenderer, res.get(i), x + 15, lineY,
                    (text << 24) | 0x00F2FAFF, false);
            lineY += lineHeight;
        }
    }
}
}
