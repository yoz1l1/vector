package dev.vector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;

public final class VectorClient implements ClientModInitializer {
    private static KeyBinding pushToTalkKey;
    private static KeyBinding menuKey;
    private static boolean recording;
    private VoiceInput voiceInput;

    public static void rebindPushToTalk(int keyCode) {
        VectorConfig.pushToTalkKey = keyCode;
        if (pushToTalkKey != null) {
            pushToTalkKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(keyCode));
            KeyBinding.updateKeysByCode();
        }
        VectorConfig.save();
    }

    public static void rebindMenu(int keyCode) {
        VectorConfig.menuKey = keyCode;
        if (menuKey != null) {
            menuKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(keyCode));
            KeyBinding.updateKeysByCode();
        }
        VectorConfig.save();
    }

    @Override
    public void onInitializeClient() {
        VectorConfig.load(FabricLoader.getInstance().getConfigDir());
        VoiceOutput.refreshVoices();

        pushToTalkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.push_to_talk",
                InputUtil.Type.KEYSYM,
                VectorConfig.pushToTalkKey,
                "category.vector"
        ));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.open_menu",
                InputUtil.Type.KEYSYM,
                VectorConfig.menuKey,
                "category.vector"
        ));

        Path modelPath = FabricLoader.getInstance().getConfigDir()
                .resolve("vector").resolve("vosk-model-ru");
        voiceInput = new VoiceInput(modelPath,
                text -> MinecraftClient.getInstance().execute(() -> {
                    recording = false;
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        GameAgent.start(client, text);
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
                    recording = false;
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        VectorHud.setResponse("Ошибка распознавания: " + error);
                    }
                }));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            GameAgent.tick(client);
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new VectorScreen());
                else if (client.currentScreen instanceof VectorScreen) client.setScreen(null);
            }

            boolean pressed = VectorConfig.voiceEnabled && client.currentScreen == null && pushToTalkKey.isPressed();
            if (pressed && !recording) {
                recording = true;
                voiceInput.start();
                VectorHud.playVoiceStart();
            } else if (!pressed && recording) {
                recording = false;
                voiceInput.stop();
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> { voiceInput.close(); VoiceOutput.stop(); });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            VectorHud.render(drawContext);
            if (recording && VectorConfig.showHud) {
                long now = System.currentTimeMillis();
                String keyName = org.lwjgl.glfw.GLFW.glfwGetKeyName(VectorConfig.pushToTalkKey, 0);
                String label = "REC  •  " + (keyName == null ? "KEY" : keyName.toUpperCase(java.util.Locale.ROOT));
                int width = MinecraftClient.getInstance().textRenderer.getWidth(label) + 24;
                int x = (drawContext.getScaledWindowWidth() - width) / 2, y = 18;
                int pulse = (int)(145 + 70 * (0.5 + 0.5 * Math.sin(now / 170.0)));
                drawRounded(drawContext, x, y, width, 18, 0xD914202C);
                drawRounded(drawContext, x, y, width, 2, (pulse << 24) | 0x00FF6B8A);
                drawContext.fill(x + 8, y + 7, x + 12, y + 11, 0xFFFF6B8A);
                drawContext.drawText(MinecraftClient.getInstance().textRenderer,
                        Text.literal(label), x + 17, y + 5, 0xFFEAF4FA, false);
            }
        });
    }

    private static void drawRounded(net.minecraft.client.gui.DrawContext context, int x, int y,
                                    int width, int height, int color) {
        int radius = Math.min(7, height / 2);
        context.fill(x + radius, y, x + width - radius, y + height, color);
        for (int row = 0; row < radius; row++) {
            int inset = radius - 1 - (int)Math.floor(Math.sqrt(radius * radius - (radius - row - 0.5) * (radius - row - 0.5)));
            context.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            context.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }
    }
}
