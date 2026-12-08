package dev.vector;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class VectorClient implements ClientModInitializer {
    private static KeyBinding pushToTalkKey;
    private static boolean recording;

    @Override
    public void onInitializeClient() {
        pushToTalkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.vector.push_to_talk",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "category.vector"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // The key state is tracked here. Audio capture will be connected in a later step.
            recording = pushToTalkKey.isPressed();
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (recording) {
                String label = "VECTOR • RECORDING";
                int x = 10;
                int y = 10;
                int width = clientTextWidth(label) + 12;
                drawContext.fill(x, y, x + width, y + 18, 0xCC8B2020);
                drawContext.drawText(
                        net.minecraft.client.MinecraftClient.getInstance().textRenderer,
                        Text.literal(label),
                        x + 6,
                        y + 5,
                        0xFFFFFFFF,
                        false
                );
            }
        });
    }

    private static int clientTextWidth(String text) {
        return net.minecraft.client.MinecraftClient.getInstance()
                .textRenderer.getWidth(text);
    }
}
