package dev.vector;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.Hand;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Identifier;

public final class GameAgent {
    private static boolean waiting;
    private static PendingShulkerTransfer pendingShulker;
    private static PendingBagTransfer pendingBag;

    private static final class PendingBagTransfer {
        final String itemName; final int targetSlot; final boolean toHand; int ticks;
        PendingBagTransfer(String itemName, int targetSlot, boolean toHand) { this.itemName=itemName; this.targetSlot=targetSlot; this.toHand=toHand; }
    }

    private static final class PendingShulkerTransfer {
        final BlockPos pos;
        final BlockHitResult placeHit;
        final String itemName;
        final int targetSlot;
        final boolean toHand;
        int ticks;
        boolean opened;
        boolean breaking;
        String completionMessage = "Готово. Предмет перемещён, шалкер убран.";

        PendingShulkerTransfer(BlockPos pos, BlockHitResult placeHit, String itemName,
                               int targetSlot, boolean toHand) {
            this.pos = pos;
            this.placeHit = placeHit;
            this.itemName = itemName;
            this.targetSlot = targetSlot;
            this.toHand = toHand;
        }
    }

    private GameAgent() {}

    public static void start(MinecraftClient client, String request) {
        waiting = true;
        VectorHud.setRequest(request);
        VectorHud.setResponse("Анализирую запрос и инвентарь...");
        String context = "ПОЛ ИГРОКА: " + ("female".equalsIgnoreCase(VectorConfig.voiceGender) ? "женский" : "мужской") + "\nЗАПРОС ИГРОКА: " + request + "\n\n" + inventorySnapshot(client)
                + "\n\nОпредели: это обычный разговор или разрешённое действие с инвентарём. "
                + "Если разговор — ответь в режиме chat. Если действие — выполни только допустимое действие.";
        AIService.ask(context,
                answer -> MinecraftClient.getInstance().execute(() -> {
                    waiting = false;
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.player == null) return;
                    try {
                        acceptResponse(mc, answer);
                    } catch (Exception ex) {
                        VectorHud.setResponse("Не удалось обработать ответ: " + ex.getMessage());
                    }
                }),
                error -> MinecraftClient.getInstance().execute(() -> {
                    waiting = false;
                    VectorHud.setResponse("Ошибка ИИ: " + error);
                }));
    }

    private static String inventorySnapshot(MinecraftClient client) {
        if (client.player == null) return "Инвентарь недоступен.";
        StringBuilder out = new StringBuilder("ИНВЕНТАРЬ И ВЛОЖЕННЫЕ ПРЕДМЕТЫ:\n");
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            appendStack(out, stack, "player_slot=" + i, true);
        }

        if (client.player.currentScreenHandler != client.player.playerScreenHandler) {
            out.append("\nОТКРЫТЫЙ ЭКРАН КОНТЕЙНЕРА (только просмотр, игрок открыл его сам):\n");
            int containerSlot = 0;
            for (int screenIndex = 0; screenIndex < client.player.currentScreenHandler.slots.size(); screenIndex++) {
                Slot slot = client.player.currentScreenHandler.slots.get(screenIndex);
                ItemStack stack = slot.getStack();
                if (slot.inventory == client.player.getInventory()) {
                    if (!stack.isEmpty()) appendStack(out, stack, "player_slot=" + slot.getIndex() + "; screen_slot=" + screenIndex, true);
                    continue;
                }
                if (!stack.isEmpty()) appendStack(out, stack, "container_slot=" + containerSlot + "; screen_slot=" + screenIndex, true);
                containerSlot++;
            }
            if (containerSlot == 0) out.append("Внешние слоты контейнера не обнаружены.\n");
        } else {
            out.append("\nКонтейнер не открыт. Я не открываю сундуки самостоятельно.\n");
        }
        out.append("Выбранный слот хотбара: ").append(client.player.getInventory().selectedSlot);
        return out.toString();
    }

    private static void appendStack(StringBuilder out, ItemStack stack, String location, boolean inspectNested) {
        out.append(location)
                .append("; id=").append(Registries.ITEM.getId(stack.getItem()))
                .append("; name=").append(stack.getName().getString())
                .append("; count=").append(stack.getCount())
                .append("; rarity=").append(stack.getRarity().name())
                .append("; damage=").append(stack.getDamage()).append("/").append(stack.getMaxDamage())
                .append("; enchanted=").append(stack.hasEnchantments());
        if (stack.hasCustomName()) out.append("; custom_name=true");
        out.append('\n');
        if (stack.hasNbt()) {
            NbtCompound nbt = stack.getNbt();
            if (nbt != null) {
                NbtCompound publicValues = nbt.getCompound("PublicBukkitValues");
                if (publicValues.contains("bags:bag-name")) out.append("; bag_name=").append(publicValues.getString("bags:bag-name"));
                if (publicValues.contains("bags:bag-size")) out.append("; bag_size=").append(publicValues.getInt("bags:bag-size"));
                out.append('\n');
                if (inspectNested) appendNestedItems(out, nbt, location + "/contents", 0);
            }
        } else out.append('\n');
    }

    private static void appendNestedItems(StringBuilder out, NbtElement element, String path, int depth) {
        if (depth > 8) return;
        if (element instanceof NbtCompound compound) {
            if (compound.contains("id", NbtElement.STRING_TYPE)
                    && (compound.contains("Count", NbtElement.BYTE_TYPE)
                    || compound.contains("count"))) {
                String rawId = compound.getString("id");
                Identifier id = Identifier.tryParse(rawId);
                if (id != null && Registries.ITEM.containsId(id)) {
                    int count = compound.contains("Count", NbtElement.BYTE_TYPE)
                            ? compound.getByte("Count") & 0xFF : compound.getInt("count");
                    out.append("  nested_item at ").append(path)
                            .append("; id=").append(id)
                            .append("; name=").append(Registries.ITEM.get(id).getName().getString())
                            .append("; count=").append(count).append('\n');
                }
            }
            for (String key : compound.getKeys()) {
                NbtElement child = compound.get(key);
                if (child != null) appendNestedItems(out, child, path + "/" + key, depth + 1);
            }
        } else if (element instanceof NbtList list) {
            for (int i = 0; i < list.size(); i++) {
                appendNestedItems(out, list.get(i), path + "[" + i + "]", depth + 1);
            }
        }
    }

    private static void acceptResponse(MinecraftClient client, String raw) {
        String json = raw.trim();
        if (json.startsWith("```")) {
            json = json.replaceFirst("^\\\\`\\\\`\\\\`(?:json)?\\\\s*", "");
            json = json.replaceFirst("\\\\s*\\\\`\\\\`\\\\`$", "");
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String mode = root.has("mode") ? root.get("mode").getAsString() : "chat";
        String message = root.has("message") ? root.get("message").getAsString() : "Готово.";
        if (message.length() > 200) {
            int cut = message.lastIndexOf(' ', 197);
            if (cut < 120) cut = 197;
            message = message.substring(0, cut).trim() + "…";
        }
        if ("chat".equalsIgnoreCase(mode)) {
            VectorHud.setResponse(message);
            return;
        }
        if (!"inventory".equalsIgnoreCase(mode)) {
            VectorHud.setResponse("Этот тип действий запрещён. Я работаю только с инвентарём и общением.");
            return;
        }
        JsonArray actions = root.getAsJsonArray("actions");
        if (actions == null || actions.size() > 4) throw new IllegalArgumentException("Некорректный список действий.");
        for (JsonElement element : actions) {
            JsonObject action = element.getAsJsonObject();
            String type = action.get("action").getAsString();
            int slot = action.has("slot") ? action.get("slot").getAsInt() : -1;
            if ("open_bag".equals(type)) {
                int bagSlot = action.get("bag_slot").getAsInt();
                String itemName = action.get("item_name").getAsString();
                boolean toHand = action.has("to_hand") && action.get("to_hand").getAsBoolean();
                int targetSlot = action.has("target_slot") ? action.get("target_slot").getAsInt() : -1;
                beginBagTransfer(client, bagSlot, itemName, targetSlot, toHand);
                return;
            } else if ("select_slot".equals(type)) {
                if (slot < 0 || slot > 8) throw new IllegalArgumentException("Индекс хотбара вне диапазона 0..8.");
                if (slot > 8) throw new IllegalArgumentException("Для выбора руки нужен слот хотбара.");
                client.player.getInventory().selectedSlot = slot;
            } else if ("swap_to_hand".equals(type)) {
                if (slot < 0 || slot > 35) throw new IllegalArgumentException("Индекс инвентаря вне диапазона 0..35.");
                int screenSlot = -1;
                for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
                    Slot candidate = client.player.currentScreenHandler.slots.get(i);
                    if (candidate.inventory == client.player.getInventory() && candidate.getIndex() == slot) {
                        screenSlot = i;
                        break;
                    }
                }
                if (screenSlot < 0) throw new IllegalArgumentException("Не удалось найти слот предмета в открытом интерфейсе.");
                client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId, screenSlot,
                        client.player.getInventory().selectedSlot, SlotActionType.SWAP, client.player);
            } else if ("quick_move".equals(type)) {
                requireOpenContainer(client);
                int screenSlot = requireScreenSlot(client, action.get("screen_slot").getAsInt());
                if (client.player.currentScreenHandler.slots.get(screenSlot).getStack().isEmpty())
                    throw new IllegalArgumentException("Слот пуст.");
                click(client, screenSlot, 0, SlotActionType.QUICK_MOVE);
            } else if ("move_stack".equals(type)) {
                requireOpenContainer(client);
                int from = requireScreenSlot(client, action.get("from_screen_slot").getAsInt());
                int to = requireScreenSlot(client, action.get("to_screen_slot").getAsInt());
                if (from == to) throw new IllegalArgumentException("Исходный и целевой слоты совпадают.");
                if (client.player.currentScreenHandler.slots.get(from).getStack().isEmpty())
                    throw new IllegalArgumentException("Исходный слот пуст.");
                click(client, from, 0, SlotActionType.PICKUP);
                click(client, to, 0, SlotActionType.PICKUP);
                if (!client.player.currentScreenHandler.getCursorStack().isEmpty())
                    click(client, from, 0, SlotActionType.PICKUP);
            } else if ("drop_item".equals(type)) {
                String requestedName = action.get("item_name").getAsString().trim();
                if (requestedName.isEmpty()) throw new IllegalArgumentException("Не указано название предмета.");
                String scope = action.has("scope") ? action.get("scope").getAsString() : "inventory";
                boolean wholeStack = action.has("whole_stack") && action.get("whole_stack").getAsBoolean();
                int dropped = dropNamedItems(client, requestedName, scope, wholeStack);
                if (dropped == 0) throw new IllegalArgumentException("Предмет с таким точным названием не найден в выбранной области.");
            } else {
                throw new IllegalArgumentException("Действие запрещено: " + type);
            }
        }
        VectorHud.setResponse(message);
    }


    private static void requireOpenContainer(MinecraftClient client) {
        if (client.player.currentScreenHandler == client.player.playerScreenHandler)
            throw new IllegalArgumentException("Сначала самостоятельно открой контейнер.");
    }

    private static int requireScreenSlot(MinecraftClient client, int index) {
        if (index < 0 || index >= client.player.currentScreenHandler.slots.size())
            throw new IllegalArgumentException("Индекс слота интерфейса вне диапазона.");
        return index;
    }

    private static void click(MinecraftClient client, int slot, int button, SlotActionType type) {
        client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId,
                slot, button, type, client.player);
    }

    private static int dropNamedItems(MinecraftClient client, String requestedName,
                                      String scope, boolean wholeStack) {
        boolean includeInventory = "inventory".equals(scope) || "both".equals(scope);
        boolean includeContainer = "open_container".equals(scope) || "both".equals(scope);
        if (!includeInventory && !includeContainer)
            throw new IllegalArgumentException("Недопустимая область выброса.");
        if (includeContainer) requireOpenContainer(client);
        String wanted = requestedName.toLowerCase(java.util.Locale.ROOT);
        int dropped = 0;
        for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
            Slot slot = client.player.currentScreenHandler.slots.get(i);
            boolean playerSlot = slot.inventory == client.player.getInventory();
            if ((playerSlot && !includeInventory) || (!playerSlot && !includeContainer)) continue;
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            String display = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
            String id = Registries.ITEM.getId(stack.getItem()).toString().toLowerCase(java.util.Locale.ROOT);
            if (!wanted.equals(display) && !wanted.equals(id)) continue;
            click(client, i, wholeStack ? 1 : 0, SlotActionType.THROW);
            dropped++;
        }
        return dropped;
    }


    private static boolean isServerBag(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !"minecraft:iron_horse_armor".equals(Registries.ITEM.getId(stack.getItem()).toString())
                || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains("PublicBukkitValues")) return false;
        NbtCompound values = nbt.getCompound("PublicBukkitValues");
        return values.contains("bags:bag-size") && values.getInt("bags:bag-size") > 0
                && values.contains("bags:bag-storage");
    }

    private static void beginBagTransfer(MinecraftClient client, int inventorySlot,
                                         String itemName, int targetSlot, boolean toHand) {
        if (pendingBag != null || pendingShulker != null)
            throw new IllegalArgumentException("VECTOR уже выполняет операцию с контейнером.");
        if (client.player.currentScreenHandler != client.player.playerScreenHandler)
            throw new IllegalArgumentException("Сначала закрой открытый интерфейс.");
        if (inventorySlot < 0 || inventorySlot > 35)
            throw new IllegalArgumentException("Слот сумки должен быть в диапазоне 0..35.");
        if (itemName == null || itemName.isBlank())
            throw new IllegalArgumentException("Не указано название предмета для извлечения.");
        ItemStack bag = client.player.getInventory().getStack(inventorySlot);
        if (!isServerBag(bag))
            throw new IllegalArgumentException("В выбранном слоте нет поддерживаемой сумки bags (iron_horse_armor).");
        int sourceScreenSlot = findPlayerScreenSlot(client, inventorySlot);
        if (sourceScreenSlot < 0) throw new IllegalArgumentException("Не удалось найти слот сумки.");
        int hotbar = client.player.getInventory().selectedSlot;
        if (inventorySlot != hotbar) click(client, sourceScreenSlot, hotbar, SlotActionType.SWAP);
        net.minecraft.util.ActionResult result = client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
        if (!result.isAccepted()) {
            if (inventorySlot != hotbar) click(client, sourceScreenSlot, hotbar, SlotActionType.SWAP);
            throw new IllegalArgumentException("Сервер отклонил использование сумки.");
        }
        pendingBag = new PendingBagTransfer(itemName.trim(), targetSlot, toHand);
        VectorHud.setResponse("Открываю сумку через правый клик...");
    }

    private static void finishBagTransfer(MinecraftClient client) {
        PendingBagTransfer task = pendingBag;
        if (task == null) return;
        if (client.player.currentScreenHandler == client.player.playerScreenHandler) {
            if (++task.ticks > 40) {
                pendingBag = null;
                VectorHud.setResponse("Сервер не открыл интерфейс сумки. Предмет не изменён.");
            }
            return;
        }
        int sourceScreenSlot = -1;
        if ("*".equals(task.itemName) || "all".equalsIgnoreCase(task.itemName)
                || "всё".equalsIgnoreCase(task.itemName) || "все".equalsIgnoreCase(task.itemName)) {
            int moved = 0;
            for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
                Slot slot = client.player.currentScreenHandler.slots.get(i);
                if (slot.inventory == client.player.getInventory() || slot.getStack().isEmpty()) continue;
                click(client, i, 0, SlotActionType.QUICK_MOVE);
                if (slot.getStack().isEmpty()) moved++;
            }
            client.player.closeHandledScreen();
            pendingBag = null;
            VectorHud.setResponse("Перенос из сумки завершён. Обработано слотов: " + moved + ".");
            return;
        }
        String wanted = task.itemName.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
            Slot slot = client.player.currentScreenHandler.slots.get(i);
            if (slot.inventory == client.player.getInventory() || slot.getStack().isEmpty()) continue;
            ItemStack stack = slot.getStack();
            String display = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
            String id = Registries.ITEM.getId(stack.getItem()).toString().toLowerCase(java.util.Locale.ROOT);
            if (wanted.equals(display) || wanted.equals(id)) { sourceScreenSlot = i; break; }
        }
        if (sourceScreenSlot < 0) {
            client.player.closeHandledScreen(); pendingBag = null;
            VectorHud.setResponse("Предмет с таким точным именем не найден в открытой сумке.");
            return;
        }
        if (task.toHand) {
            int hotbar = client.player.getInventory().selectedSlot;
            boolean occupied = !client.player.getInventory().getStack(hotbar).isEmpty();
            int spare = -1;
            if (occupied) {
                for (int i=0;i<36;i++) if (i != hotbar && client.player.getInventory().getStack(i).isEmpty()) { spare=i; break; }
                if (spare < 0) {
                    client.player.closeHandledScreen(); pendingBag=null;
                    VectorHud.setResponse("Нет свободного места, чтобы сохранить предмет из активной руки.");
                    return;
                }
            }
            click(client, sourceScreenSlot, hotbar, SlotActionType.SWAP);
            if (occupied) {
                int spareScreen = findPlayerScreenSlot(client, spare);
                if (spareScreen >= 0) {
                    click(client, sourceScreenSlot, 0, SlotActionType.PICKUP);
                    click(client, spareScreen, 0, SlotActionType.PICKUP);
                }
            }
        } else {
            int destination = task.targetSlot;
            if (destination < 0) {
                destination = -1;
                for (int i=0;i<36;i++) if (client.player.getInventory().getStack(i).isEmpty()) { destination=i; break; }
            }
            int destinationScreen = destination < 0 ? -1 : findPlayerScreenSlot(client, destination);
            if (destination < 0 || destination > 35 || destinationScreen < 0
                    || !client.player.currentScreenHandler.slots.get(destinationScreen).getStack().isEmpty()) {
                client.player.closeHandledScreen(); pendingBag=null;
                VectorHud.setResponse("Нет свободного или доступного целевого слота в инвентаре.");
                return;
            }
            click(client, sourceScreenSlot, 0, SlotActionType.PICKUP);
            click(client, destinationScreen, 0, SlotActionType.PICKUP);
        }
        client.player.closeHandledScreen();
        pendingBag = null;
        VectorHud.setResponse("Предмет извлечён из сумки. Сама сумка осталась в инвентаре.");
    }

    private static void beginShulkerTransfer(MinecraftClient client, int inventorySlot,
                                             String itemName, int targetSlot, boolean toHand) {
        if (pendingShulker != null) throw new IllegalArgumentException("VECTOR уже выполняет операцию с шалкером.");
        if (client.player.currentScreenHandler != client.player.playerScreenHandler)
            throw new IllegalArgumentException("Сначала закрой открытый интерфейс.");
        if (inventorySlot < 0 || inventorySlot > 35)
            throw new IllegalArgumentException("Слот шалкера должен быть в диапазоне 0..35.");
        if (itemName == null || itemName.isBlank())
            throw new IllegalArgumentException("Не указано название предмета для извлечения.");

        ItemStack shulker = client.player.getInventory().getStack(inventorySlot);
        if (shulker.isEmpty() || !(shulker.getItem() instanceof net.minecraft.item.BlockItem blockItem)
                || !(blockItem.getBlock() instanceof ShulkerBoxBlock))
            throw new IllegalArgumentException("В указанном слоте нет шалкера.");

        BlockPos placePos = findSafeShulkerPosition(client);
        if (placePos == null)
            throw new IllegalArgumentException("Рядом нет свободного и безопасного места для установки шалкера.");

        int screenSlot = findPlayerScreenSlot(client, inventorySlot);
        if (screenSlot < 0) throw new IllegalArgumentException("Не удалось найти слот шалкера в интерфейсе игрока.");
        int hotbar = client.player.getInventory().selectedSlot;
        client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId,
                screenSlot, hotbar, SlotActionType.SWAP, client.player);

        BlockPos support = placePos.down();
        BlockHitResult placeHit = new BlockHitResult(
                new Vec3d(support.getX() + 0.5, support.getY() + 1.0, support.getZ() + 0.5),
                Direction.UP, support, false);
        net.minecraft.util.ActionResult result =
                client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, placeHit);
        if (!result.isAccepted()) {
            // Restore the original hotbar arrangement if placement was rejected.
            client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId,
                    screenSlot, hotbar, SlotActionType.SWAP, client.player);
            throw new IllegalArgumentException("Игра или сервер отклонили установку шалкера.");
        }

        pendingShulker = new PendingShulkerTransfer(placePos, placeHit, itemName.trim(),
                targetSlot, toHand);
        VectorHud.setResponse("Ставлю шалкер и открываю его...");
    }

    private static BlockPos findSafeShulkerPosition(MinecraftClient client) {
        BlockPos feet = client.player.getBlockPos();
        for (Direction direction : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            BlockPos candidate = feet.offset(direction);
            BlockPos support = candidate.down();
            if (!client.world.isAir(candidate)) continue;
            if (client.world.getBlockState(support).getCollisionShape(client.world, support).isEmpty()) continue;
            if (client.player.getBoundingBox().intersects(new Box(candidate))) continue;
            Vec3d center = Vec3d.ofCenter(candidate);
            if (client.player.getPos().squaredDistanceTo(center) > 20.25) continue;
            return candidate;
        }
        return null;
    }

    private static int findPlayerScreenSlot(MinecraftClient client, int inventorySlot) {
        for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
            Slot candidate = client.player.currentScreenHandler.slots.get(i);
            if (candidate.inventory == client.player.getInventory() && candidate.getIndex() == inventorySlot)
                return i;
        }
        return -1;
    }

    private static void finishShulkerTransfer(MinecraftClient client) {
        PendingShulkerTransfer task = pendingShulker;
        if (task == null) return;

        if (!task.opened) {
            if (!(client.world.getBlockState(task.pos).getBlock() instanceof ShulkerBoxBlock)) {
                if (++task.ticks > 40) {
                    pendingShulker = null;
                    VectorHud.setResponse("Не удалось подтвердить установку шалкера. Проверь инвентарь.");
                }
                return;
            }
            BlockHitResult openHit = new BlockHitResult(
                    new Vec3d(task.pos.getX() + 0.5, task.pos.getY() + 1.0, task.pos.getZ() + 0.5),
                    Direction.UP, task.pos, false);
            client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, openHit);
            task.opened = true;
            task.ticks = 0;
            return;
        }

        if (client.player.currentScreenHandler == client.player.playerScreenHandler) {
            if (++task.ticks > 40) {
                startReturningShulker(client, task, "Сервер не открыл шалкер; возвращаю его в инвентарь.");
            }
            return;
        }

        if ("*".equals(task.itemName) || "all".equalsIgnoreCase(task.itemName)
                || "всё".equalsIgnoreCase(task.itemName) || "все".equalsIgnoreCase(task.itemName)) {
            int movedStacks = 0;
            boolean leftovers = false;
            for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
                Slot slot = client.player.currentScreenHandler.slots.get(i);
                if (slot.inventory == client.player.getInventory() || slot.getStack().isEmpty()) continue;
                click(client, i, 0, SlotActionType.QUICK_MOVE);
                if (slot.getStack().isEmpty()) movedStacks++;
                else leftovers = true;
            }
            String result = leftovers
                    ? "Часть предметов перенесена (" + movedStacks + " слотов); оставшиеся не поместились и остались в шалкере."
                    : "Все доступные предметы из шалкера перенесены в инвентарь.";
            startReturningShulker(client, task, result);
            return;
        }

        int sourceScreenSlot = -1;
        String wanted = task.itemName.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < client.player.currentScreenHandler.slots.size(); i++) {
            Slot slot = client.player.currentScreenHandler.slots.get(i);
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            String display = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
            String id = Registries.ITEM.getId(stack.getItem()).toString().toLowerCase(java.util.Locale.ROOT);
            if (wanted.equals(display) || wanted.equals(id)) {
                sourceScreenSlot = i;
                break;
            }
        }
        if (sourceScreenSlot < 0) {
            startReturningShulker(client, task, "Предмет с таким точным названием не найден; шалкер возвращён.");
            return;
        }

        if (task.toHand) {
            int activeSlot = client.player.getInventory().selectedSlot;
            boolean handOccupied = !client.player.getInventory().getStack(activeSlot).isEmpty();
            int spareInventorySlot = -1;
            if (handOccupied) {
                for (int i = 0; i < 36; i++) {
                    if (i != activeSlot && client.player.getInventory().getStack(i).isEmpty()) {
                        spareInventorySlot = i;
                        break;
                    }
                }
                if (spareInventorySlot < 0) {
                    startReturningShulker(client, task, "Нет свободного слота, чтобы сохранить предмет из активной руки; шалкер возвращён без изменений.");
                    return;
                }
            }
            click(client, sourceScreenSlot, activeSlot, SlotActionType.SWAP);
            if (handOccupied) {
                int spareScreenSlot = findPlayerScreenSlot(client, spareInventorySlot);
                click(client, sourceScreenSlot, 0, SlotActionType.PICKUP);
                click(client, spareScreenSlot, 0, SlotActionType.PICKUP);
            }
        } else {
            int destinationInventorySlot = task.targetSlot;
            if (destinationInventorySlot < 0) {
                destinationInventorySlot = -1;
                for (int i = 0; i < 36; i++) {
                    if (client.player.getInventory().getStack(i).isEmpty()) {
                        destinationInventorySlot = i;
                        break;
                    }
                }
            }
            if (destinationInventorySlot < 0 || destinationInventorySlot > 35) {
                startReturningShulker(client, task, "Не найден свободный слот; шалкер возвращён без изменений.");
                return;
            }
            int destinationScreenSlot = findPlayerScreenSlot(client, destinationInventorySlot);
            if (destinationScreenSlot < 0 || !client.player.currentScreenHandler.slots.get(destinationScreenSlot).getStack().isEmpty()) {
                startReturningShulker(client, task, "Целевой слот занят или недоступен; шалкер возвращён без изменений.");
                return;
            }
            click(client, sourceScreenSlot, 0, SlotActionType.PICKUP);
            click(client, destinationScreenSlot, 0, SlotActionType.PICKUP);
        }

        startReturningShulker(client, task, "Предмет перемещён. Возвращаю шалкер в инвентарь...");
    }

    private static void startReturningShulker(MinecraftClient client, PendingShulkerTransfer task, String message) {
        client.player.closeHandledScreen();
        task.breaking = true;
        task.ticks = 0;
        task.completionMessage = message.startsWith("Предмет перемещён")
                ? "Готово. Предмет перемещён, шалкер убран."
                : message;
        client.interactionManager.attackBlock(task.pos, Direction.UP);
        VectorHud.setResponse(message);
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.interactionManager == null) return;
        if (pendingBag != null) {
            finishBagTransfer(client);
            return;
        }
        if (pendingShulker == null || client.world == null) return;
        PendingShulkerTransfer task = pendingShulker;
        if (!task.breaking) {
            finishShulkerTransfer(client);
            return;
        }
        if (client.world.isAir(task.pos)) {
            pendingShulker = null;
            VectorHud.setResponse(task.completionMessage);
            return;
        }
        if (client.player.getPos().squaredDistanceTo(Vec3d.ofCenter(task.pos)) > 25.0) {
            pendingShulker = null;
            VectorHud.setResponse("Предмет перенесён, но игрок отошёл. Шалкер оставлен на месте.");
            return;
        }
        client.interactionManager.updateBlockBreakingProgress(task.pos, Direction.UP);
        if (++task.ticks > 240) {
            pendingShulker = null;
            VectorHud.setResponse("Предмет перенесён, но сервер не позволил забрать шалкер. Он остался на месте.");
        }
    }

    public static void cancel(MinecraftClient client) {
        waiting = false;
        // An in-progress container operation is not interrupted mid-click.
    }
}
