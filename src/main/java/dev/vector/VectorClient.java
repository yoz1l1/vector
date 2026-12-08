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

    @Override
    public void onInitializeClient() {
        VectorConfig.load(FabricLoader.getInstance().getConfigDir());

        pushToTalkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.push_to_talk",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "category.vector"
        ));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.open_menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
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

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> voiceInput.close());

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            VectorHud.render(drawContext);
            if (recording && VectorConfig.showHud) {
                long now = System.currentTimeMillis();
                String label = "V.E.C.T.O.R.  /  ЗАПИСЬ ГОЛОСА";
                int x = 10, y = 10;
                int width = MinecraftClient.getInstance().textRenderer.getWidth(label) + 42;
                int pulse = (int)(95 + 65 * (0.5 + 0.5 * Math.sin(now / 170.0)));
                drawContext.fill(x - 1, y - 1, x + width + 1, y + 23, 0xFF274A60);
                drawContext.fill(x, y, x + width, y + 22, 0xE5101F2D);
                drawContext.fill(x, y, x + 3, y + 22, (pulse << 24) | 0x00FF6B8A);
                drawContext.fill(x + 10, y + 7, x + 14, y + 11, 0xFFFF6B8A);
                drawContext.drawText(MinecraftClient.getInstance().textRenderer,
                        Text.literal(label), x + 20, y + 7, 0xFFFFFFFF, false);
                for (int i = 0; i < 5; i++) {
                    int bar = 3 + (int)(Math.abs(Math.sin(now / 110.0 + i * 0.9)) * 8);
                    drawContext.fill(x + width - 18 + i * 3, y + 18 - bar, x + width - 16 + i * 3, y + 18, 0xFF70DFFF);
                }
            }
        });
    }
}
