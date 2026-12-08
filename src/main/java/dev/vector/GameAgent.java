package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.registry.Registry;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.Queue;

public final class GameAgent {
    private static final Queue<Step> STEPS = new ArrayDeque<>();
    private static Step current;
    private static int remaining;
    private static int replanDelay;
    private static int planningCycles;
    private static boolean active;
    private static boolean goalDone;
    private static boolean waitingForPlan;
    private static String goal = "";
    private static String lastStatus = "";

    private record Step(String action, int ticks, float yaw, float pitch, int slot) {}

    private GameAgent() {}

    public static void start(MinecraftClient client, String request) {
        cancel(client);
        goal = request;
        active = true;
        goalDone = false;
        planningCycles = 0;
        VectorHud.setRequest(request);
        VectorHud.setResponse("Изучаю ситуацию и составляю план...");
        requestNextPlan(client);
    }

    public static void cancel(MinecraftClient client) {
        releaseKeys(client);
        STEPS.clear();
        current = null;
        remaining = 0;
        active = false;
        waitingForPlan = false;
        goalDone = true;
    }

    private static void requestNextPlan(MinecraftClient client) {
        if (!active || waitingForPlan || planningCycles >= 50) {
            if (planningCycles >= 50) {
                active = false;
                VectorHud.setResponse("Остановился после 50 этапов, чтобы не зациклиться. Скажи, что продолжить.");
            }
            return;
        }
        waitingForPlan = true;
        planningCycles++;
        String context = "ЦЕЛЬ ИГРОКА: " + goal + "\n\nТЕКУЩЕЕ СОСТОЯНИЕ МИРА:\n" + snapshot(client)
                + "\n\nСоставь следующий план действий. Это этап " + planningCycles + " из 50.";
        AIService.ask(context,
                answer -> MinecraftClient.getInstance().execute(() -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    waitingForPlan = false;
                    if (!active || mc.player == null) return;
                    try {
                        acceptPlan(mc, answer);
                    } catch (Exception ex) {
                        active = false;
                        releaseKeys(mc);
                        VectorHud.setResponse("Не удалось разобрать план: " + ex.getMessage());
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
                    waitingForPlan = false;
                    active = false;
                    releaseKeys(MinecraftClient.getInstance());
                    VectorHud.setResponse("Ошибка ИИ: " + error);
                }));
    }

    private static String snapshot(MinecraftClient client) {
        if (client.player == null || client.world == null) return "Игровой мир недоступен.";
        StringBuilder out = new StringBuilder();
        var p = client.player;
        out.append("Позиция: ").append(p.getX()).append(", ").append(p.getY()).append(", ").append(p.getZ())
                .append("; yaw=").append(p.getYaw()).append("; pitch=").append(p.getPitch())
                .append("; здоровье=").append(p.getHealth()).append("; голод=").append(p.getHungerManager().getFoodLevel())
                .append("\nИнвентарь: ");
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack stack = p.getInventory().getStack(i);
            if (!stack.isEmpty()) out.append("[").append(i).append("] ").append(stack.getName().getString())
                    .append(" x").append(stack.getCount()).append("; ");
        }
        out.append("\nБлоки рядом: ");
        int listed = 0;
        BlockPos center = p.getBlockPos();
        for (BlockPos pos : BlockPos.iterateOutwards(center, 4, 2, 4)) {
            BlockState state = client.world.getBlockState(pos);
            if (state.isAir()) continue;
            Identifier id = Registry.BLOCK.getId(state.getBlock());
            out.append(id).append("@").append(pos.getX() - center.getX()).append(",")
                    .append(pos.getY() - center.getY()).append(",").append(pos.getZ() - center.getZ()).append("; ");
            if (++listed >= 65) break;
        }
        out.append("\nСущности рядом: ");
        for (Entity entity : client.world.getOtherEntities(p, p.getBoundingBox().expand(12))) {
            out.append(entity.getType().toString()).append(" на ")
                    .append(Math.round(entity.getX())).append(",").append(Math.round(entity.getY()))
                    .append(",").append(Math.round(entity.getZ())).append("; ");
        }
        out.append("\nЦель прицела: ");
        HitResult hit = client.crosshairTarget;
        if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit) {
            BlockPos pos = blockHit.getBlockPos();
            out.append(Registry.BLOCK.getId(client.world.getBlockState(pos).getBlock())).append(" @ ")
                    .append(pos.getX()).append(",").append(pos.getY()).append(",").append(pos.getZ());
        } else if (hit != null && hit.getType() == HitResult.Type.ENTITY) {
            out.append("сущность");
        } else out.append("нет цели");
        return out.toString();
    }

    public static void acceptPlan(MinecraftClient client, String raw) {
        String jsonText = raw.trim();
        if (jsonText.startsWith("```")) {
            jsonText = jsonText.replaceFirst("^\\`\\`\\`(?:json)?\\s*", "");
            jsonText = jsonText.replaceFirst("\\s*\\`\\`\\`$", "");
        }
        JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
        JsonArray steps = root.getAsJsonArray("steps");
        if (steps == null || steps.size() > 8) throw new IllegalArgumentException("план должен содержать не более 8 шагов");
        STEPS.clear();
        releaseKeys(client);
        for (JsonElement element : steps) {
            JsonObject item = element.getAsJsonObject();
            String action = item.get("action").getAsString().toLowerCase();
            if (!action.matches("forward|back|left|right|jump|sneak|sprint|look|mine_target|use_target|select_slot|wait|stop"))
                throw new IllegalArgumentException("неподдерживаемое действие: " + action);
            int ticks = item.has("ticks") ? item.get("ticks").getAsInt() : 1;
            if (ticks < 1 || ticks > 40) throw new IllegalArgumentException("длительность шага вне диапазона");
            float yaw = item.has("yaw") ? item.get("yaw").getAsFloat() : 0;
            float pitch = item.has("pitch") ? MathHelper.clamp(item.get("pitch").getAsFloat(), -90, 90) : 0;
            int slot = item.has("slot") ? item.get("slot").getAsInt() : 0;
            if (slot < 0 || slot > 8) throw new IllegalArgumentException("слот хотбара должен быть от 0 до 8");
            STEPS.add(new Step(action, ticks, yaw, pitch, slot));
        }
        lastStatus = root.has("message") ? root.get("message").getAsString() : "Выполняю следующий этап";
        goalDone = root.has("done") && root.get("done").getAsBoolean();
        VectorHud.setResponse(lastStatus.isBlank() ? "Выполняю следующий этап..." : lastStatus);
        current = null;
        remaining = 0;
        replanDelay = 0;
    }

    public static void tick(MinecraftClient client) {
        if (!active || client.player == null || client.options == null) return;
        if (current == null || remaining <= 0) {
            if (current != null) releaseKeys(client);
            current = STEPS.poll();
            if (current == null) {
                if (goalDone) {
                    active = false;
                    releaseKeys(client);
                    VectorHud.setResponse((lastStatus.isBlank() ? "Цель достигнута." : lastStatus) + " • Готово");
                    return;
                }
                if (!waitingForPlan && replanDelay-- <= 0) {
                    releaseKeys(client);
                    requestNextPlan(client);
                    replanDelay = 10;
                }
                return;
            }
            remaining = current.ticks();
            apply(client, current);
        }
        if (--remaining <= 0) releaseKeys(client);
    }

    private static void apply(MinecraftClient client, Step step) {
        switch (step.action()) {
            case "forward" -> set(client.options.forwardKey, true);
            case "back" -> set(client.options.backKey, true);
            case "left" -> set(client.options.leftKey, true);
            case "right" -> set(client.options.rightKey, true);
            case "jump" -> set(client.options.jumpKey, true);
            case "sneak" -> set(client.options.sneakKey, true);
            case "sprint" -> { set(client.options.forwardKey, true); set(client.options.sprintKey, true); }
            case "mine_target" -> set(client.options.attackKey, true);
            case "use_target" -> set(client.options.useKey, true);
            case "look" -> { client.player.setYaw(step.yaw()); client.player.setPitch(step.pitch()); }
            case "select_slot" -> client.player.getInventory().selectedSlot = step.slot();
            case "wait", "stop" -> { }
        }
    }

    private static void set(KeyBinding key, boolean pressed) { key.setPressed(pressed); }

    private static void releaseKeys(MinecraftClient client) {
        if (client.options == null) return;
        set(client.options.forwardKey, false);
        set(client.options.backKey, false);
        set(client.options.leftKey, false);
        set(client.options.rightKey, false);
        set(client.options.jumpKey, false);
        set(client.options.sneakKey, false);
        set(client.options.sprintKey, false);
        set(client.options.useKey, false);
        set(client.options.attackKey, false);
    }
}
