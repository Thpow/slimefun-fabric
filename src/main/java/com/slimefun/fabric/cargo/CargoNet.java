package com.slimefun.fabric.cargo;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Cargo network (Slimefun4 CargoNet port). A CARGO_MANAGER regulates a BFS
 * network discovered through CARGO_NODE connectors (upstream
 * {@code Network#discoverNeighbors} scans distances 1..RANGE+1 along axes); CARGO_NODE_INPUT /
 * CARGO_NODE_OUTPUT(+ADVANCED) are termini. Each input node's attached
 * container is polled every CARGO_TICK ticks and one stack is routed to
 * same-channel output nodes honoring whitelist/blacklist filters and
 * round-robin distribution.
 */
public final class CargoNet {

    private static final int RANGE = 5;
    private static final int CARGO_TICK = 10; // cargo-ticker-delay 0 -> every Slimefun tick
    private static int tickCounter = 0;

    private CargoNet() {}

    public static void register() {
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            String id = com.slimefun.fabric.SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id != null && "CARGO_MANAGER".equals(id)) {
                // SF4 CargoManager BlockUseHandler: toggles the network visualizer.
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                String key = level.dimension().identifier().toString()
                        + ";" + hit.getBlockPos().getX() + ";" + hit.getBlockPos().getY()
                        + ";" + hit.getBlockPos().getZ();
                CompoundTag state = st.machineState("cargo:" + key);
                // Upstream stores "visualizer"="disabled"; absence means enabled.
                boolean nowDisabled = !state.getBooleanOr("visualizer", false);
                state.putBoolean("visualizer", nowDisabled);
                st.touchMachines();
                player.sendSystemMessage(Component.literal(
                        "Cargo Net Visualizer: " + (nowDisabled ? "✘" : "✔")));
                return net.minecraft.world.InteractionResult.FAIL;
            }
            if (id != null && ("CARGO_NODE_INPUT".equals(id)
                    || "CARGO_NODE_OUTPUT".equals(id) || "CARGO_NODE_OUTPUT_ADVANCED".equals(id))) {
                String key = level.dimension().identifier().toString()
                        + ";" + hit.getBlockPos().getX() + ";" + hit.getBlockPos().getY()
                        + ";" + hit.getBlockPos().getZ();
                CargoNodeMenu.open(player, key, id);
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
            if (!level.isClientSide()) {
                String key = level.dimension().identifier().toString()
                        + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                Electric.dropStateItems(level, pos, st.machineState("cargo:" + key));
                st.clearMachineState("cargo:" + key);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tickCounter < CARGO_TICK) {
                return;
            }
            tickCounter = 0;
            SlimefunStorage storage = SlimefunStorage.get(server);
            for (Map.Entry<String, String> e : storage.blockMap().entrySet()) {
                if ("CARGO_MANAGER".equals(e.getValue())
                        && !com.slimefun.fabric.SlimefunCommands.tickSkipped(e.getKey())) {
                    tickManager(storage, server, e.getKey());
                }
            }
        });
    }

    // ---------------- discovery ----------------

    private static BlockPos parsePos(String key) {
        String[] p = key.split(";");
        return new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    private static String dimOf(String key) {
        return key.substring(0, key.indexOf(';'));
    }

    /** BFS from the manager; connectors and regulators propagate, termini don't. */
    private static Set<String> discover(SlimefunStorage storage, String managerKey) {
        Map<String, String> blocks = storage.blockMap();
        String dim = dimOf(managerKey);
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        seen.add(managerKey);
        queue.add(managerKey);
        while (!queue.isEmpty()) {
            if (seen.size() >= 200) {
                break; // networks.max-size
            }
            String cur = queue.poll();
            String id = blocks.get(cur);
            boolean propagates = "CARGO_MANAGER".equals(id) || "CARGO_NODE".equals(id);
            if (!propagates) {
                continue;
            }
            BlockPos base = parsePos(cur);
            for (Direction dir : Direction.values()) {
                for (int i = 1; i <= RANGE + 1; i++) {
                    BlockPos np = base.relative(dir, i);
                    String nk = dim + ";" + np.getX() + ";" + np.getY() + ";" + np.getZ();
                    String nid = blocks.get(nk);
                    if (nid != null && isCargoId(nid) && seen.add(nk)) {
                        queue.add(nk);
                    }
                }
            }
        }
        return seen;
    }

    private static boolean isCargoId(String id) {
        return "CARGO_MANAGER".equals(id) || "CARGO_NODE".equals(id)
                || "CARGO_NODE_INPUT".equals(id) || "CARGO_NODE_OUTPUT".equals(id)
                || "CARGO_NODE_OUTPUT_ADVANCED".equals(id);
    }

    // ---------------- node helpers ----------------

    /** The container block a node faces (wall head -> block behind facing). */
    private static BlockPos attached(ServerLevel level, BlockPos nodePos) {
        BlockState st = level.getBlockState(nodePos);
        if (st.is(Blocks.PLAYER_WALL_HEAD)
                && st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return nodePos.relative(st.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
        }
        return null;
    }

    private static CompoundTag nodeState(SlimefunStorage storage, String nodeKey) {
        return storage.machineState("cargo:" + nodeKey);
    }

    static int channel(SlimefunStorage storage, String nodeKey) {
        return nodeState(storage, nodeKey).getIntOr("channel", 0);
    }

    /** Basic outputs have no filter. Filtered nodes default to upstream's empty whitelist. */
    private static boolean passesFilter(SlimefunStorage storage, String nodeKey, ItemStack stack) {
        if ("CARGO_NODE_OUTPUT".equals(storage.blockMap().get(nodeKey))) return true;
        CompoundTag state = nodeState(storage, nodeKey);
        ListTag filter = state.getListOrEmpty("filter");
        boolean strict = state.getBooleanOr("filter_lore", true);
        String type = state.getStringOr("filter_type", "whitelist");
        boolean match = false;
        for (Tag t : filter) {
            ItemStack f = Electric.decodeStack(t.asCompound().orElse(new CompoundTag()));
            if (f.isEmpty()) {
                continue;
            }
            if (!ItemStack.isSameItem(f, stack)) continue;
            String id = SlimefunItems.idOf(f);
            if (!java.util.Objects.equals(id, SlimefunItems.idOf(stack))) continue;
            if (id != null || vanillaFilterMetaMatches(f, stack, strict)) {
                match = true;
                break;
            }
        }
        return "whitelist".equals(type) ? match : !match;
    }

    /**
     * Upstream SlimefunUtils.equalsItemMeta: custom name is always significant,
     * lore only when the node requests it, custom model data must match, and
     * potions compare their base potion type while ignoring custom effects.
     */
    private static boolean vanillaFilterMetaMatches(ItemStack filter, ItemStack stack, boolean checkLore) {
        var name = net.minecraft.core.component.DataComponents.CUSTOM_NAME;
        var lore = net.minecraft.core.component.DataComponents.LORE;
        var model = net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA;
        var potion = net.minecraft.core.component.DataComponents.POTION_CONTENTS;
        if (!java.util.Objects.equals(filter.get(name), stack.get(name))
                || (checkLore && !java.util.Objects.equals(filter.get(lore), stack.get(lore)))
                || !java.util.Objects.equals(filter.get(model), stack.get(model))) {
            return false;
        }
        var filterPotion = filter.get(potion);
        var stackPotion = stack.get(potion);
        if (filterPotion == null || stackPotion == null) {
            return filterPotion == stackPotion;
        }
        return java.util.Objects.equals(filterPotion.potion(), stackPotion.potion());
    }

    // ---------------- transfer ----------------

    /** Runs one cargo cycle for the network rooted at {@code managerKey}. */
    public static void tickManager(SlimefunStorage storage,
            net.minecraft.server.MinecraftServer server, String managerKey) {
        ServerLevel level = server.getLevel(
                net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.Identifier.parse(dimOf(managerKey))));
        if (level == null) {
            return;
        }
        Set<String> net = discover(storage, managerKey);
        // SF4 HologramOwner on CargoManager: floating status text.
        long managers = net.stream()
                .filter(n -> "CARGO_MANAGER".equals(storage.blockMap().get(n))).count();
        String status;
        if (managers > 1) {
            status = "Found multiple Cargo Managers";
        } else if (net.size() <= 1) {
            status = "No Cargo Nodes found";
        } else {
            status = "Status: Connected";
        }
        com.slimefun.fabric.Holograms.setText(level, parsePos(managerKey), managerKey,
                Component.literal(status));

        // NetworkVisualizer: blue dust particles at every node when enabled.
        if (!storage.machineState("cargo:" + managerKey).getBooleanOr("visualizer", false)) {
            for (String node : net) {
                BlockPos np = parsePos(node);
                level.sendParticles(
                        new net.minecraft.core.particles.DustParticleOptions(
                                0xFF2222FF, 0.6f),
                        np.getX() + 0.5, np.getY() + 0.55, np.getZ() + 0.5,
                        3, 0.25, 0.25, 0.25, 0.0);
            }
        }

        List<String> inputs = new ArrayList<>();
        Map<Integer, List<String>> outputs = new HashMap<>();
        for (String node : net) {
            String id = storage.blockMap().get(node);
            if ("CARGO_NODE_INPUT".equals(id)) {
                int ch = channel(storage, node);
                if (ch >= 0 && ch < 16) {
                    inputs.add(node);
                }
            } else if ("CARGO_NODE_OUTPUT".equals(id) || "CARGO_NODE_OUTPUT_ADVANCED".equals(id)) {
                int ch = channel(storage, node);
                if (ch >= 0 && ch < 16) {
                    outputs.computeIfAbsent(ch, k -> new ArrayList<>()).add(node);
                }
            }
        }
        for (String input : inputs) {
            route(storage, level, input, outputs.getOrDefault(channel(storage, input), List.of()));
        }
    }

    private static void route(SlimefunStorage storage, ServerLevel level,
            String inputKey, List<String> destinations) {
        if (destinations.isEmpty()) {
            return;
        }
        BlockPos inPos = parsePos(inputKey);
        BlockPos attachedPos = attached(level, inPos);
        // A CrafterSmartPort exposes its OUTPUT side (slots 36-47) to withdrawals.
        boolean srcIsPort = attachedPos != null
                && "CRAFTER_SMART_PORT".equals(SlimefunBlocks.idAt(level, attachedPos));
        Container src = attachedPos == null ? null : containerAt(storage, level, attachedPos);
        if (src == null) {
            return;
        }
        // Withdraw the first filter-passing stack. Vanilla inventories only expose
        // their output slots: furnaces slot 2 and brewing stands slots 0-2.
        int srcSlot = -1;
        ItemStack moving = ItemStack.EMPTY;
        int[] withdrawRange = srcIsPort
                ? new int[] { 36, src.getContainerSize() }
                : outputSlotRange(src);
        for (int i = withdrawRange[0]; i < Math.min(withdrawRange[1], src.getContainerSize()); i++) {
            ItemStack s = src.getItem(i);
            if (!s.isEmpty() && passesFilter(storage, inputKey, s)) {
                srcSlot = i;
                moving = s.copy();
                break;
            }
        }
        if (moving.isEmpty()) {
            return;
        }
        // SF4 CargoUtils.withdraw removes the stack up front; leftovers are
        // re-inserted (or dropped) at the end of the route.
        src.setItem(srcSlot, ItemStack.EMPTY);

        CompoundTag state = nodeState(storage, inputKey);
        boolean roundRobin = state.getBooleanOr("round_robin", false);
        boolean smartFill = state.getBooleanOr("smart_fill", false);

        List<String> ordered = new ArrayList<>(destinations);
        if (roundRobin) {
            int idx = state.getIntOr("rr_index", 0) % ordered.size();
            Deque<String> dq = new ArrayDeque<>(ordered);
            for (int i = 0; i < idx; i++) {
                dq.addLast(dq.pollFirst());
            }
            ordered = new ArrayList<>(dq);
        }

        int rrIndex = state.getIntOr("rr_index", 0) % ordered.size();
        int index = roundRobin ? rrIndex : 0;
        for (int i = 0; i < ordered.size() && !moving.isEmpty(); i++, index++) {
            String out = ordered.get(i);
            if (!passesFilter(storage, out, moving)) {
                continue;
            }
            BlockPos outPos = attached(level, parsePos(out));
            if (outPos == null) {
                continue;
            }
            String attachedId = SlimefunBlocks.idAt(level, outPos);
            if ("CRAFTER_SMART_PORT".equals(attachedId)) {
                // Smart port input side: slots 0-35 with the per-item amount limit.
                Container port = containerAt(storage, level, outPos);
                if (port != null) {
                    moving = insertPort(storage, level, outPos, port, moving);
                }
            } else {
                Container dst = containerAt(storage, level, outPos);
                if (dst != null) {
                    moving = insert(dst, moving, smartFill);
                }
            }

            if (moving.isEmpty()) {
                if (roundRobin) {
                    // Upstream advances round-robin only when the complete stack was
                    // inserted, not on partial insertion. The index counted skipped
                    // destinations as it walked the rotated list.
                    state.putInt("rr_index", (index + 1) % destinations.size());
                    storage.touchMachines();
                }
                break;
            }
        }

        // SF4 CargoNetworkTask.insertItem first restores the exact previous slot.
        // If another transfer occupied that slot, overflow merges anywhere in the
        // source inventory; the remainder drops above the input target because
        // networks.delete-excess-items defaults to false.
        if (!moving.isEmpty()) {
            if (src.getItem(srcSlot).isEmpty()) {
                src.setItem(srcSlot, moving);
            } else {
                ItemStack rest = addAnywhere(src, moving);
                if (!rest.isEmpty()) {
                    net.minecraft.world.level.block.Block.popResource(level, attachedPos.above(), rest);
                }
            }
        }
        src.setChanged();
    }

    /** cargo_supported_storage_blocks.json + shulker boxes + shelves/copper chests. */
    private static boolean isSupportedStorage(BlockState state) {
        var b = state.getBlock();
        if (b instanceof net.minecraft.world.level.block.ShulkerBoxBlock) {
            return true;
        }
        String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (key.equals("ender_chest")) {
            return false;
        }
        return key.equals("chest") || key.endsWith("_chest") || key.endsWith("_shelf")
                || switch (key) {
                    case "barrel", "furnace", "dispenser", "dropper", "hopper",
                            "brewing_stand", "blast_furnace", "smoker" -> true;
                    default -> false;
                };
    }

    /** The container at a block position — a smart port gets its state-backed view. */
    private static Container containerAt(SlimefunStorage storage, ServerLevel level, BlockPos pos) {
        String sfId = SlimefunBlocks.idAt(level, pos);
        String key = level.dimension().identifier().toString() + ";" + pos.getX()
                + ";" + pos.getY() + ";" + pos.getZ();
        if ("CRAFTER_SMART_PORT".equals(sfId)) {
            return new com.slimefun.fabric.electric.AutoCrafters.PortContainer(storage, key);
        }
        if (sfId != null && Electric.machine(sfId) != null && !sfId.startsWith("GPS_TRANSMITTER")) {
            // Cargo uses the machine's item-transport inventory independently of
            // hopper protection: inputs are slots 0-1, outputs slots 2-7.
            return new com.slimefun.fabric.electric.MachineContainer(storage, key);
        }
        // SlimefunTag.CARGO_SUPPORTED_STORAGE_BLOCKS: whitelisted containers only.
        if (!isSupportedStorage(level.getBlockState(pos))) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof Container c ? c : null;
    }

    /**
     * Insert into a smart port's input slots (0-35) honoring the per-item
     * amount limit: INPUT_SLOTS/ingredientCount stacks per item type.
     */
    private static ItemStack insertPort(SlimefunStorage storage, ServerLevel level,
            BlockPos portPos, Container port, ItemStack stack) {
        String key = level.dimension().identifier().toString() + ";" + portPos.getX()
                + ";" + portPos.getY() + ";" + portPos.getZ();
        int count = Math.max(1,
                storage.machineState(key).getIntOr("ingredient_count", 1));
        int limit = 36 / count * stack.getMaxStackSize();
        int existing = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack cur = port.getItem(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, stack)) {
                existing += cur.getCount();
            }
        }
        if (existing >= limit) {
            return stack;
        }
        ItemStack s = stack.copy();
        int room = limit - existing;
        for (int i = 0; i < 36 && !s.isEmpty() && room > 0; i++) {
            ItemStack cur = port.getItem(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, s)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(Math.min(s.getCount(), cur.getMaxStackSize() - cur.getCount()), room);
                cur.grow(move);
                s.shrink(move);
                room -= move;
                port.setItem(i, cur);
            }
        }
        for (int i = 0; i < 36 && !s.isEmpty() && room > 0; i++) {
            if (port.getItem(i).isEmpty()) {
                int move = Math.min(s.getCount(), Math.min(s.getMaxStackSize(), room));
                port.setItem(i, s.copyWithCount(move));
                s.shrink(move);
                room -= move;
            }
        }
        port.setChanged();
        return s;
    }

    /** SF4 CargoUtils.getOutputSlotRange plus Slimefun machine transport slots. */
    private static int[] outputSlotRange(Container inv) {
        if (inv instanceof com.slimefun.fabric.electric.MachineContainer) {
            return new int[] { 2, 8 };
        }
        if (inv instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) {
            return new int[] { 2, 3 };
        }
        if (inv instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity) {
            return new int[] { 0, 3 };
        }
        return new int[] { 0, inv.getContainerSize() };
    }

    /** SF4 CargoUtils.getInputSlotRange for Slimefun machines, furnaces, and brewing stands. */
    private static int[] inputSlotRange(Container inv, ItemStack item) {
        if (inv instanceof com.slimefun.fabric.electric.MachineContainer) {
            return new int[] { 0, 2 };
        }
        if (inv instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace) {
            if (!item.isEmpty() && furnace.canPlaceItem(1, item)) {
                // Upstream's lazy smeltable check is only Tag.LOGS.
                if (item.is(net.minecraft.tags.ItemTags.LOGS)) {
                    return new int[] { 0, 2 };
                }
                return new int[] { 1, 2 };
            }
            return new int[] { 0, 1 };
        }
        if (inv instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity) {
            if (item.is(net.minecraft.world.item.Items.POTION)
                    || item.is(net.minecraft.world.item.Items.SPLASH_POTION)
                    || item.is(net.minecraft.world.item.Items.LINGERING_POTION)) {
                return new int[] { 0, 3 };
            }
            if (item.is(net.minecraft.world.item.Items.BLAZE_POWDER)) {
                return new int[] { 4, 5 };
            }
            return new int[] { 3, 4 };
        }
        return new int[] { 0, inv.getContainerSize() };
    }

    private static boolean isShulkerBox(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                && blockItem.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock;
    }

    /**
     * SF4 CargoUtils.insertIntoVanillaInventory. The scan is slot-order based:
     * the first empty slot accepts the whole stack, while the first matching
     * partial stack receives one merge; overflow is returned immediately rather
     * than being spread through later matching slots.
     */
    private static ItemStack insert(Container dst, ItemStack stack, boolean smartFill) {
        if (dst instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity
                && isShulkerBox(stack)) {
            return stack;
        }
        ItemStack s = stack.copy();
        int[] range = inputSlotRange(dst, s);
        int end = Math.min(range[1], dst.getContainerSize());
        for (int slot = range[0]; slot < end; slot++) {
            ItemStack cur = dst.getItem(slot);
            if (cur.isEmpty()) {
                dst.setItem(slot, s.copy());
                dst.setChanged();
                return ItemStack.EMPTY;
            }

            int maxStackSize = cur.getMaxStackSize();
            int currentAmount = cur.getCount();
            if (!smartFill && currentAmount == maxStackSize) {
                continue;
            }
            if (!ItemStack.isSameItemSameComponents(cur, s)) {
                continue;
            }
            if (currentAmount < maxStackSize) {
                int amount = currentAmount + s.getCount();
                cur.setCount(Math.min(amount, maxStackSize));
                dst.setItem(slot, cur);
                dst.setChanged();
                if (amount > maxStackSize) {
                    s.setCount(amount - maxStackSize);
                    return s;
                }
                return ItemStack.EMPTY;
            }
            if (smartFill) {
                return s;
            }
        }
        return s;
    }

    /** Vanilla Inventory.addItem-style merge across the complete source inventory. */
    private static ItemStack addAnywhere(Container inv, ItemStack stack) {
        ItemStack s = stack.copy();
        for (int slot = 0; slot < inv.getContainerSize() && !s.isEmpty(); slot++) {
            ItemStack cur = inv.getItem(slot);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, s)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(s.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                s.shrink(move);
                inv.setItem(slot, cur);
            }
        }
        for (int slot = 0; slot < inv.getContainerSize() && !s.isEmpty(); slot++) {
            if (inv.getItem(slot).isEmpty()) {
                inv.setItem(slot, s.copy());
                s.setCount(0);
            }
        }
        return s;
    }
}
