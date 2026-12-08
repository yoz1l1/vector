package dev.vector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        VectorHud.setRequest(text);
                        VectorHud.setResponse("Думаю над задачей...");
                        AIService.ask(text,
                                answer -> MinecraftClient.getInstance().execute(() -> {
                                    MinecraftClient mc = MinecraftClient.getInstance();
                                    if (mc.player != null) {
                                        try {
                                            GameAgent.acceptPlan(mc, answer);
                                        } catch (Exception ex) {
                                            VectorHud.setResponse("Не удалось разобрать план: " + ex.getMessage());
                                        }
                                    }
                                }),
                                error -> MinecraftClient.getInstance().execute(() -> {
                                    VectorHud.setResponse("Ошибка ИИ: " + error);
                                }));
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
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
            } else if (!pressed && recording) {
                recording = false;
                voiceInput.stop();
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            VectorHud.render(drawContext);
            if (recording && VectorConfig.showHud) {
                String label = "VECTOR • RECORDING";
                int x = 10;
                int y = 10;
                int width = MinecraftClient.getInstance().textRenderer.getWidth(label) + 12;
                drawContext.fill(x, y, x + width, y + 18, 0xCC123C58);
                drawContext.drawText(MinecraftClient.getInstance().textRenderer,
                        Text.literal(label), x + 6, y + 5, 0xFFFFFFFF, false);
            }
        });
    }
}
