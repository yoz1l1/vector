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
    private static boolean recording;
    private VoiceInput voiceInput;

    @Override
    public void onInitializeClient() {
        pushToTalkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.push_to_talk",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "category.vector"
        ));

        Path modelPath = FabricLoader.getInstance().getConfigDir()
                .resolve("vector").resolve("vosk-model-ru");
        voiceInput = new VoiceInput(modelPath,
                text -> MinecraftClient.getInstance().execute(() -> {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("§bVECTOR§7: §f" + text), false);
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("§cVECTOR: " + error), false);
                    }
                }));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean pressed = pushToTalkKey.isPressed();
            if (pressed && !recording) {
                recording = true;
                voiceInput.start();
            } else if (!pressed && recording) {
                recording = false;
                voiceInput.stop();
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (recording) {
                String label = "VECTOR • RECORDING";
                int x = 10;
                int y = 10;
                int width = MinecraftClient.getInstance().textRenderer.getWidth(label) + 12;
                drawContext.fill(x, y, x + width, y + 18, 0xCC8B2020);
                drawContext.drawText(MinecraftClient.getInstance().textRenderer,
                        Text.literal(label), x + 6, y + 5, 0xFFFFFFFF, false);
            }
        });
    }
}
