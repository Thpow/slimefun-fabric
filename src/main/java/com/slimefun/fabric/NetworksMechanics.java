package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Networks addon mechanics (port of Sefiraat/Networks).
 *
 * <p>Implemented, verified against upstream:
 * <ul>
 *   <li>Six-face node graph rooted at the NTW_CONTROLLER
 *       ({@code NetworkNode.addAllChildren}); extra controllers flag the
 *       network unusable instead of being deleted.</li>
 *   <li>NTW_CELL: persistent 54-slot store openable in world (upstream
 *       {@code NetworkCell} BlockMenu).</li>
 *   <li>NTW_GRID / NTW_CRAFTING_GRID: aggregated contents view with paging,
 *       alphabetical/amount sort, text filter via chat input, an input slot,
 *       shift-click insert, left-click take 1, right-click take a stack,
 *       shift-click take to inventory ({@code AbstractGrid/NetworkGrid}).</li>
 *   <li>NTW_IMPORT: 9-slot buffer drained into the network each Slimefun tick
 *       ({@code NetworkImport}).</li>
 *   <li>NTW_EXPORT: test item + output slot; each tick a full stack of the
 *       test item is fetched into the output when empty ({@code NetworkExport}).</li>
 *   <li>NTW_TRASH (Network Purger): filter item; each tick a full stack of the
 *       matching item is voided ({@code NetworkPurger}).</li>
 *   <li>NTW_GREEDY_BLOCK: template + storage slot; insertions matching the
 *       template are swallowed whole and never fall through to cells
 *       ({@code NetworkGreedyBlock} + {@code NetworkRoot.addItemStack}).</li>
 *   <li>NTW_MONITOR: pick a face; the container on that face joins the network
 *       as external storage (upstream monitor/barrel role).</li>
 *   <li>NTW_VACUUM: sucks one item entity within range 2 into the network each
 *       tick ({@code NetworkVacuum}).</li>
 *   <li>NTW_CONTROLLER: floating status hologram.</li>
 * </ul>
 *
 * <p>Insertion order is greedy blocks, monitor containers (top-up of existing
 * stacks), then cells (merge then first empty). Extraction order is cells,
 * greedy blocks, then monitor containers — matching upstream
 * {@code NetworkRoot.getItemStack} (cells first, greedy before barrels).
 *
 * <p>Not implemented: network power/capacitors, grabber/pusher/vanilla
 * variants, wireless transmitters/receivers, control X/V, auto crafters,
 * recipe encoder, quantum storages, remotes, crayon/configurator/probe,
 * crafting-grid crafting.
 */
public final class NetworksMechanics implements ModInitializer {

    /** Upstream's controller setting defaults to 2000 and is bounded 10–5000. */
    public static final int DEFAULT_MAX_NODES = 2_000;
    public static final int MIN_MAX_NODES = 10;
    public static final int MAX_MAX_NODES = 5_000;
    /** Interactive scans use the house-style 200-block bound. */
    private static final int SCAN_CAP = 200;
    private static final int CELL_SIZE = 54;
    private static final String CELL_STATE_PREFIX = "networks:cell:";
    private static final String NODE_STATE_PREFIX = "networks:node:";
    private static final int IMPORT_SIZE = 9;
    // Node "items" indices match the menu slot the item is shown in.
    private static final int EXPORT_TEST = 11;
    private static final int EXPORT_OUTPUT = 15;
    private static final int PURGER_TEST = 13;
    private static final int GREEDY_TEMPLATE = 10;
    private static final int GREEDY_STORED = 16;
    private static final int VACUUM_RANGE = 2; // upstream vacuum_range default
    private static final int GRID_REFRESH = 20;

    /*
     * NodeType values from Sefiraat/Networks' NodeType enum, mapped only to
     * placeable IDs in the imported addons/networks.json. Crafting materials,
     * handheld tools, and remotes are intentionally excluded.
     */
    private static final Set<String> NETWORK_NODES = Set.of(
            "NTW_CONTROLLER",
            "NTW_BRIDGE",
            "NTW_MONITOR",
            "NTW_IMPORT",
            "NTW_EXPORT",
            "NTW_GRABBER",
            "NTW_PUSHER",
            "NTW_CONTROL_X",
            "NTW_CONTROL_V",
            "NTW_VACUUM",
            "NTW_VANILLA_GRABBER",
            "NTW_VANILLA_PUSHER",
            "NTW_NETWORK_WIRELESS_TRANSMITTER",
            "NTW_NETWORK_WIRELESS_RECEIVER",
            "NTW_TRASH",
            "NTW_GRID",
            "NTW_CRAFTING_GRID",
            "NTW_CELL",
            "NTW_GREEDY_BLOCK",
            "NTW_CAPACITOR_1",
            "NTW_CAPACITOR_2",
            "NTW_CAPACITOR_3",
            "NTW_CAPACITOR_4",
            "NTW_POWER_OUTLET_1",
            "NTW_POWER_OUTLET_2",
            "NTW_POWER_DISPLAY",
            "NTW_RECIPE_ENCODER",
            "NTW_AUTO_CRAFTER",
            "NTW_AUTO_CRAFTER_WITHHOLDING");

    /** sf id of a block being broken, captured in BEFORE for the AFTER handler. */
    private static final Map<UUID, String> BROKEN_NTW = new HashMap<>();

    public NetworksMechanics() {}

    // =====================================================================
    // Registration
    // =====================================================================

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(NetworksMechanics::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!level.isClientSide() && player != null) {
                String id = SlimefunBlocks.idAt(level, pos);
                if (id != null && NETWORK_NODES.contains(id)) {
                    BROKEN_NTW.put(player.getUUID(), id);
                }
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level.isClientSide() || player == null) {
                return;
            }
            String id = BROKEN_NTW.remove(player.getUUID());
            if (id == null) {
                return;
            }
            dropStored(level, pos, blockKey(level, pos), id);
        });
        ServerTickEvents.END_SERVER_TICK.register(NetworksMechanics::tick);
    }

    // =====================================================================
    // Right-click interactions
    // =====================================================================

    private static InteractionResult onUseBlock(Player player, Level level,
            net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()
                || !(level instanceof ServerLevel serverLevel)
                || !Addons.isEnabled("networks")) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (id == null || !NETWORK_NODES.contains(id)) {
            return InteractionResult.PASS;
        }
        String key = blockKey(level, hit.getBlockPos());
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        switch (id) {
            case "NTW_GRID" -> {
                GridMenu.open(player, serverLevel, key, "Network Grid");
                return InteractionResult.FAIL;
            }
            case "NTW_CRAFTING_GRID" -> {
                GridMenu.open(player, serverLevel, key, "Network Crafting Grid");
                return InteractionResult.FAIL;
            }
            case "NTW_CELL" -> {
                openCell(player, storage, key);
                return InteractionResult.FAIL;
            }
            case "NTW_IMPORT" -> {
                openImporter(player, storage, key);
                return InteractionResult.FAIL;
            }
            case "NTW_EXPORT" -> {
                if (player.isShiftKeyDown()) {
                    // Sneak-right-click clears the configured export item.
                    writeNodeSlot(storage, key, EXPORT_TEST, ItemStack.EMPTY);
                    player.sendSystemMessage(Component.literal("Export item cleared."));
                } else {
                    openExporter(player, storage, key);
                }
                return InteractionResult.FAIL;
            }
            case "NTW_TRASH" -> {
                if (player.isShiftKeyDown()) {
                    writeNodeSlot(storage, key, PURGER_TEST, ItemStack.EMPTY);
                    player.sendSystemMessage(Component.literal("Purge item cleared."));
                } else {
                    openPurger(player, storage, key);
                }
                return InteractionResult.FAIL;
            }
            case "NTW_MONITOR" -> {
                openMonitor(player, serverLevel, storage, key);
                return InteractionResult.FAIL;
            }
            case "NTW_GREEDY_BLOCK" -> {
                openGreedy(player, storage, key);
                return InteractionResult.FAIL;
            }
            default -> {
                return InteractionResult.PASS;
            }
        }
    }

    // =====================================================================
    // Break cleanup: drop stored items, wipe node/cell state
    // =====================================================================

    private static void dropStored(Level level, BlockPos pos, String key, String id) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if ("NTW_CELL".equals(id)) {
            for (ItemStack stack : readCell(storage, key)) {
                if (!stack.isEmpty()) {
                    Block.popResource(level, pos, stack);
                }
            }
            storage.clearMachineState(CELL_STATE_PREFIX + key);
        }
        CompoundTag state = storage.machineState(NODE_STATE_PREFIX + key);
        for (Tag t : state.getListOrEmpty("items")) {
            ItemStack stack = Electric.decodeStack(t.asCompound().orElse(new CompoundTag()));
            if (!stack.isEmpty()) {
                Block.popResource(level, pos, stack);
            }
        }
        storage.clearMachineState(NODE_STATE_PREFIX + key);
    }

    // =====================================================================
    // Per-Slimefun-tick node processing
    // =====================================================================

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % Electric.TICK_INTERVAL != 0
                || !Addons.isEnabled("networks")) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (Map.Entry<String, String> e : blocks.entrySet()) {
            String id = e.getValue();
            switch (id) {
                case "NTW_CONTROLLER", "NTW_IMPORT", "NTW_EXPORT", "NTW_VACUUM",
                        "NTW_TRASH", "NTW_GRID", "NTW_CRAFTING_GRID" -> {
                }
                default -> {
                    continue;
                }
            }
            if (SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(e.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, e.getKey());
            BlockPos pos = parseKey(e.getKey());
            if (level == null || pos == null || !level.isLoaded(pos)) {
                continue;
            }
            Scan scan = scanNetwork(blocks, dimensionOf(e.getKey()), pos);
            switch (id) {
                case "NTW_CONTROLLER" -> tickController(level, e.getKey(), pos, scan);
                case "NTW_IMPORT" -> tickImport(storage, level, e.getKey(), scan);
                case "NTW_EXPORT" -> tickExport(storage, level, e.getKey(), scan);
                case "NTW_VACUUM" -> tickVacuum(storage, level, pos, scan);
                case "NTW_TRASH" -> tickPurger(storage, level, e.getKey(), pos, scan);
                case "NTW_GRID", "NTW_CRAFTING_GRID" -> drainGridInput(storage, level, e.getKey(), scan);
                default -> {
                }
            }
        }
    }

    /** Floating status text, mirroring the cargo manager readout. */
    private static void tickController(ServerLevel level, String key, BlockPos pos, Scan scan) {
        String status;
        if (scan.controllers() > 1) {
            status = "Found multiple Controllers";
        } else if (scan.overburdened()) {
            status = "Network overburdened (200+ nodes)";
        } else if (scan.nodes().size() <= 1) {
            status = "No Network Objects found";
        } else {
            status = "Status: Connected";
        }
        // The unprefixed machine state is wiped by SlimefunBlocks on break,
        // which also discards the hologram entity.
        Holograms.setText(level, pos, key, Component.literal(status));
    }

    /** Upstream NetworkImport: every buffer slot is pushed into the network. */
    private static void tickImport(SlimefunStorage storage, ServerLevel level, String key, Scan scan) {
        if (!scan.usable()) {
            return;
        }
        for (int i = 0; i < IMPORT_SIZE; i++) {
            ItemStack stack = nodeSlot(storage, key, i);
            if (stack.isEmpty()) {
                continue;
            }
            writeNodeSlot(storage, key, i, networkInsert(storage, level, scan, stack));
        }
    }

    /** Upstream NetworkExport: fill the empty output with a stack of the test item. */
    private static void tickExport(SlimefunStorage storage, ServerLevel level, String key, Scan scan) {
        ItemStack test = nodeSlot(storage, key, EXPORT_TEST);
        if (test.isEmpty() || !nodeSlot(storage, key, EXPORT_OUTPUT).isEmpty() || !scan.usable()) {
            return;
        }
        ItemStack fetched = networkExtract(storage, level, scan, test, test.getMaxStackSize());
        if (!fetched.isEmpty()) {
            writeNodeSlot(storage, key, EXPORT_OUTPUT, fetched);
        }
    }

    /** Upstream NetworkVacuum: first pickup-able item entity in range joins the network. */
    private static void tickVacuum(SlimefunStorage storage, ServerLevel level, BlockPos pos, Scan scan) {
        if (!scan.usable()) {
            return;
        }
        AABB box = new AABB(pos).inflate(VACUUM_RANGE);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            ItemStack stack = entity.getItem();
            if (stack.isEmpty() || !entity.isAlive() || entity.hasPickUpDelay()) {
                continue;
            }
            ItemStack remainder = networkInsert(storage, level, scan, stack);
            if (remainder.isEmpty()) {
                entity.discard();
            } else if (remainder.getCount() < stack.getCount()) {
                entity.setItem(remainder);
            }
            return; // upstream vacuums a single item entity per tick
        }
    }

    /** Upstream NetworkPurger: a stack of the filter item is pulled and voided. */
    private static void tickPurger(SlimefunStorage storage, ServerLevel level,
            String key, BlockPos pos, Scan scan) {
        ItemStack test = nodeSlot(storage, key, PURGER_TEST);
        if (test.isEmpty() || !scan.usable()) {
            return;
        }
        ItemStack retrieved = networkExtract(storage, level, scan, test, test.getMaxStackSize());
        if (!retrieved.isEmpty()) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                    8, 0.2, 0.2, 0.2, 0.01);
        }
    }

    /** Upstream AbstractGrid.tick: the grid input slot drains into the network. */
    private static void drainGridInput(SlimefunStorage storage, ServerLevel level,
            String key, Scan scan) {
        ItemStack input = nodeSlot(storage, key, 0);
        if (input.isEmpty() || !scan.usable()) {
            return;
        }
        writeNodeSlot(storage, key, 0, networkInsert(storage, level, scan, input));
    }

    // =====================================================================
    // Network scanning & item ops
    // =====================================================================

    /**
     * Bounded BFS from any network block (upstream NetworkNode.addAllChildren,
     * six faces). The network is usable when exactly one controller is found;
     * upstream deletes extras, here the scan is flagged instead.
     */
    private record Scan(Set<String> nodes, List<String> cells, List<String> monitors,
            List<String> greedies, int controllers, boolean overburdened) {
        boolean usable() {
            return controllers == 1 && !overburdened;
        }
    }

    private static Scan scanNetwork(Map<String, String> blocks, String dim, BlockPos start) {
        ArrayDeque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        List<String> cells = new ArrayList<>();
        List<String> monitors = new ArrayList<>();
        List<String> greedies = new ArrayList<>();
        int controllers = 0;
        boolean overburdened = false;
        String startKey = key(dim, start);
        String startId = blocks.get(startKey);
        if (startId != null && NETWORK_NODES.contains(startId)) {
            queue.add(startKey);
            visited.add(startKey);
        }
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            String currentId = blocks.get(current);
            if ("NTW_CONTROLLER".equals(currentId)) {
                controllers++;
            } else if ("NTW_CELL".equals(currentId)) {
                cells.add(current);
            } else if ("NTW_MONITOR".equals(currentId)) {
                monitors.add(current);
            } else if ("NTW_GREEDY_BLOCK".equals(currentId)) {
                greedies.add(current);
            }
            BlockPos pos = parseKey(current);
            if (pos == null) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                String neighborKey = key(dim, pos.relative(direction));
                String neighborId = blocks.get(neighborKey);
                if (neighborId == null || !NETWORK_NODES.contains(neighborId)
                        || visited.contains(neighborKey)) {
                    continue;
                }
                if (visited.size() >= SCAN_CAP) {
                    overburdened = true;
                    queue.clear();
                    break;
                }
                visited.add(neighborKey);
                queue.addLast(neighborKey);
            }
        }
        return new Scan(visited, cells, monitors, greedies, controllers, overburdened);
    }

    /**
     * Upstream NetworkRoot.addItemStack: matching greedy blocks swallow the
     * whole stack (overflow is lost, never forwarded), monitor-attached
     * containers top up existing stacks (the barrel pass), then cells merge
     * into matching stacks before filling the first empty slot.
     */
    private static ItemStack networkInsert(SlimefunStorage storage, ServerLevel level,
            Scan scan, ItemStack offered) {
        if (!scan.usable() || offered.isEmpty()) {
            return offered.copy();
        }
        ItemStack remaining = offered.copy();
        for (String greedyKey : scan.greedies()) {
            ItemStack template = nodeSlot(storage, greedyKey, GREEDY_TEMPLATE);
            if (template.isEmpty() || !ItemStack.isSameItemSameComponents(template, remaining)) {
                continue;
            }
            ItemStack stored = nodeSlot(storage, greedyKey, GREEDY_STORED);
            if (stored.isEmpty()) {
                writeNodeSlot(storage, greedyKey, GREEDY_STORED, remaining.copy());
            } else if (ItemStack.isSameItemSameComponents(stored, remaining)) {
                int moved = Math.min(remaining.getCount(),
                        stored.getMaxStackSize() - stored.getCount());
                if (moved > 0) {
                    stored.grow(moved);
                    writeNodeSlot(storage, greedyKey, GREEDY_STORED, stored);
                }
            }
            // Upstream: "it doesn't matter if the item moved or not, we will
            // not bring it in" — a matched greedy block consumes the request.
            return ItemStack.EMPTY;
        }
        for (Container container : monitorContainers(storage, level, scan)) {
            remaining = containerMerge(container, remaining);
            if (remaining.isEmpty()) {
                return remaining;
            }
        }
        return insertCells(storage, scan.cells(), remaining);
    }

    /**
     * Upstream NetworkRoot.getItemStack order: cells, then (auto-crafter
     * outputs — not ported), then greedy blocks, then monitored containers.
     */
    private static ItemStack networkExtract(SlimefunStorage storage, ServerLevel level,
            Scan scan, ItemStack requested, int amount) {
        if (!scan.usable() || requested.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = extractCells(storage, scan.cells(), requested, amount);
        int remaining = amount - extracted.getCount();
        for (String greedyKey : scan.greedies()) {
            if (remaining <= 0) {
                break;
            }
            ItemStack stored = nodeSlot(storage, greedyKey, GREEDY_STORED);
            if (stored.isEmpty() || !ItemStack.isSameItemSameComponents(stored, requested)) {
                continue;
            }
            int moved = Math.min(remaining, stored.getCount());
            stored.shrink(moved);
            writeNodeSlot(storage, greedyKey, GREEDY_STORED, stored);
            if (extracted.isEmpty()) {
                extracted = stored.copyWithCount(moved);
            } else {
                extracted.grow(moved);
            }
            remaining -= moved;
        }
        for (Container container : monitorContainers(storage, level, scan)) {
            if (remaining <= 0) {
                break;
            }
            for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                ItemStack slot = container.getItem(i);
                if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, requested)) {
                    continue;
                }
                int moved = Math.min(remaining, slot.getCount());
                slot.shrink(moved);
                container.setItem(i, slot);
                if (extracted.isEmpty()) {
                    extracted = slot.copyWithCount(moved);
                } else {
                    extracted.grow(moved);
                }
                remaining -= moved;
            }
            container.setChanged();
        }
        return extracted;
    }

    /** Aggregated contents: cells + greedy stores + monitor containers. */
    private static List<StoredItem> networkContents(SlimefunStorage storage,
            ServerLevel level, Scan scan) {
        Map<String, StoredItem> contents = new HashMap<>();
        for (String cellKey : scan.cells()) {
            for (ItemStack stack : readCell(storage, cellKey)) {
                accumulate(contents, stack);
            }
        }
        for (String greedyKey : scan.greedies()) {
            accumulate(contents, nodeSlot(storage, greedyKey, GREEDY_STORED));
        }
        for (Container container : monitorContainers(storage, level, scan)) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                accumulate(contents, container.getItem(i));
            }
        }
        return List.copyOf(contents.values());
    }

    /**
     * The container a monitor points at (upstream NetworkDirectional's selected
     * face). Network blocks are skipped so a cell cannot be double-counted.
     */
    private static List<Container> monitorContainers(SlimefunStorage storage,
            ServerLevel level, Scan scan) {
        List<Container> out = new ArrayList<>();
        for (String monitorKey : scan.monitors()) {
            String dirName = nodeState(storage, monitorKey).getStringOr("direction", "");
            Direction direction = Direction.byName(dirName);
            BlockPos pos = parseKey(monitorKey);
            if (direction == null || pos == null) {
                continue;
            }
            BlockPos target = pos.relative(direction);
            if (NETWORK_NODES.contains(storage.blockMap()
                    .get(key(dimensionOf(monitorKey), target)))) {
                continue;
            }
            if (!level.isLoaded(target)) {
                continue;
            }
            BlockState state = level.getBlockState(target);
            if (state.getBlock() instanceof ChestBlock chest) {
                Container combined = ChestBlock.getContainer(chest, state, level, target, true);
                if (combined != null) {
                    out.add(combined);
                }
            } else if (level.getBlockEntity(target) instanceof Container container) {
                out.add(container);
            }
        }
        return out;
    }

    /** Merge into existing matching stacks only — upstream's barrel pass. */
    private static ItemStack containerMerge(Container container, ItemStack offered) {
        ItemStack remaining = offered.copy();
        for (int i = 0; i < container.getContainerSize() && !remaining.isEmpty(); i++) {
            ItemStack current = container.getItem(i);
            if (!current.isEmpty()
                    && ItemStack.isSameItemSameComponents(current, remaining)
                    && current.getCount() < current.getMaxStackSize()) {
                int moved = Math.min(remaining.getCount(),
                        current.getMaxStackSize() - current.getCount());
                current.grow(moved);
                remaining.shrink(moved);
                container.setItem(i, current);
            }
        }
        container.setChanged();
        return remaining;
    }

    private static ItemStack insertCells(SlimefunStorage storage,
            List<String> cellKeys, ItemStack offered) {
        ItemStack remaining = offered.copy();
        for (String cellKey : cellKeys) {
            ItemStack[] slots = readCell(storage, cellKey);
            boolean changed = false;
            for (ItemStack slot : slots) {
                if (remaining.isEmpty()) {
                    break;
                }
                if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, remaining)) {
                    continue;
                }
                int moved = Math.min(remaining.getCount(),
                        slot.getMaxStackSize() - slot.getCount());
                if (moved > 0) {
                    slot.grow(moved);
                    remaining.shrink(moved);
                    changed = true;
                }
            }
            for (int i = 0; i < slots.length && !remaining.isEmpty(); i++) {
                if (!slots[i].isEmpty()) {
                    continue;
                }
                int moved = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                slots[i] = remaining.copyWithCount(moved);
                remaining.shrink(moved);
                changed = true;
            }
            if (changed) {
                writeCell(storage, cellKey, slots);
            }
        }
        return remaining;
    }

    private static ItemStack extractCells(SlimefunStorage storage,
            List<String> cellKeys, ItemStack requested, int amount) {
        ItemStack extracted = requested.copyWithCount(0);
        int remaining = amount;
        for (String cellKey : cellKeys) {
            ItemStack[] slots = readCell(storage, cellKey);
            boolean changed = false;
            for (ItemStack slot : slots) {
                if (remaining <= 0) {
                    break;
                }
                if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, requested)) {
                    continue;
                }
                int moved = Math.min(remaining, slot.getCount());
                if (extracted.isEmpty()) {
                    extracted = slot.copyWithCount(moved);
                } else {
                    extracted.grow(moved);
                }
                slot.shrink(moved);
                remaining -= moved;
                changed = true;
            }
            if (changed) {
                writeCell(storage, cellKey, slots);
            }
            if (remaining <= 0) {
                break;
            }
        }
        return extracted;
    }

    private static void accumulate(Map<String, StoredItem> contents, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack key = stack.copyWithCount(1);
        String fingerprint = ItemStack.OPTIONAL_CODEC
                .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, key)
                .result()
                .map(Tag::toString)
                .orElse("");
        contents.merge(fingerprint, new StoredItem(key, stack.getCount()), (left, right) -> {
            long sum = (long) left.amount() + right.amount();
            return new StoredItem(left.stack(), (int) Math.min(Integer.MAX_VALUE, sum));
        });
    }

    // =====================================================================
    // Node state helpers ("items" = indexed slot list)
    // =====================================================================

    private static CompoundTag nodeState(SlimefunStorage storage, String nodeKey) {
        return storage.machineState(NODE_STATE_PREFIX + nodeKey);
    }

    private static ItemStack nodeSlot(SlimefunStorage storage, String nodeKey, int index) {
        ListTag items = nodeState(storage, nodeKey).getListOrEmpty("items");
        return index < items.size()
                ? Electric.decodeStack(items.getCompoundOrEmpty(index))
                : ItemStack.EMPTY;
    }

    private static void writeNodeSlot(SlimefunStorage storage, String nodeKey,
            int index, ItemStack stack) {
        CompoundTag state = nodeState(storage, nodeKey);
        ListTag items = state.getListOrEmpty("items");
        while (items.size() <= index) {
            items.add(new CompoundTag());
        }
        items.set(index, Electric.encodeStack(stack));
        state.put("items", items);
        storage.touchMachines();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        try {
            ResourceKey<Level> rk = ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.parse(key.substring(0, key.indexOf(';'))));
            return server.getLevel(rk);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String blockKey(Level level, BlockPos pos) {
        return level.dimension().identifier().toString()
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static ItemStack icon(ItemStack stack, String name, String... lore) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Component.literal(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
        return stack;
    }

    // =====================================================================
    // Menus
    // =====================================================================

    private static void openCell(Player player, SlimefunStorage storage, String key) {
        CellContainer container = new CellContainer(storage, key);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inv, container, 6),
                Component.literal("Network Cell")));
    }

    private static void openImporter(Player player, SlimefunStorage storage, String key) {
        SlotView view = new SlotView(storage, key, 0, IMPORT_SIZE);
        Set<Integer> all = new HashSet<>();
        for (int i = 0; i < IMPORT_SIZE; i++) {
            all.add(i);
        }
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x1, syncId, inv,
                        view, IMPORT_SIZE, all, null),
                Component.literal("Network Importer")));
    }

    private static void openExporter(Player player, SlimefunStorage storage, String key) {
        SimpleContainer icons = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.black()));
        }
        for (int i : new int[] {1, 2, 3, 10, 12, 19, 20, 21}) {
            icons.setItem(i, icon(new ItemStack(Items.STAINED_GLASS_PANE.green()),
                    "Export Item Matching"));
        }
        for (int i : new int[] {5, 6, 7, 14, 16, 23, 24, 25}) {
            icons.setItem(i, icon(new ItemStack(Items.STAINED_GLASS_PANE.orange()),
                    "Output Slot"));
        }
        icons.setItem(EXPORT_TEST, ItemStack.EMPTY);
        icons.setItem(EXPORT_OUTPUT, ItemStack.EMPTY);
        IconLayer container = new IconLayer(new SlotView(storage, key, 0, 27), icons);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x3, syncId, inv,
                        container, 27, Set.of(11, 15), null),
                Component.literal("Network Exporter")));
    }

    private static void openPurger(Player player, SlimefunStorage storage, String key) {
        SimpleContainer icons = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.black()));
        }
        for (int i : new int[] {3, 4, 5, 12, 14, 21, 22, 23}) {
            icons.setItem(i, icon(new ItemStack(Items.STAINED_GLASS_PANE.red()),
                    "Purge Item Matching"));
        }
        icons.setItem(PURGER_TEST, ItemStack.EMPTY);
        IconLayer container = new IconLayer(new SlotView(storage, key, 0, 27), icons);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x3, syncId, inv,
                        container, 27, Set.of(13), null),
                Component.literal("Network Purger")));
    }

    private static void openGreedy(Player player, SlimefunStorage storage, String key) {
        SimpleContainer icons = new SimpleContainer(27);
        for (int i : new int[] {3, 4, 5, 12, 13, 14, 21, 22, 23}) {
            icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }
        for (int i : new int[] {0, 1, 2, 9, 11, 18, 19, 20}) {
            icons.setItem(i, icon(new ItemStack(Items.STAINED_GLASS_PANE.green()),
                    "Store items matching"));
        }
        for (int i : new int[] {6, 7, 8, 15, 17, 24, 25, 26}) {
            icons.setItem(i, icon(new ItemStack(Items.STAINED_GLASS_PANE.orange()),
                    "Storage"));
        }
        IconLayer container = new IconLayer(new SlotView(storage, key, 0, 27), icons);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x3, syncId, inv,
                        container, 27, Set.of(10, 16), null),
                Component.literal("Network Greedy Block")));
    }

    /**
     * Upstream NetworkDirectional face picker compressed to a 27-slot menu:
     * compass layout with UP/DOWN on the middle row and a status icon.
     */
    private static void openMonitor(Player player, ServerLevel level,
            SlimefunStorage storage, String key) {
        Map<Integer, Direction> buttons = Map.of(
                4, Direction.NORTH,
                22, Direction.SOUTH,
                12, Direction.WEST,
                14, Direction.EAST,
                10, Direction.UP,
                16, Direction.DOWN);
        IconLayer container = new IconLayer(new SimpleContainer(27), new SimpleContainer(27));
        buildMonitorIcons(container.icons(), storage, level, key, buttons);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x3, syncId, inv,
                        container, 27, Set.of(), (slotId, button, type, pl) -> {
                    Direction dir = buttons.get(slotId);
                    if (dir != null) {
                        nodeState(storage, key).putString("direction", dir.getSerializedName());
                        storage.touchMachines();
                        buildMonitorIcons(container.icons(), storage, level, key, buttons);
                    }
                }),
                Component.literal("Network Monitor")));
    }

    private static void buildMonitorIcons(SimpleContainer icons, SlimefunStorage storage,
            ServerLevel level, String key, Map<Integer, Direction> buttons) {
        Direction current = Direction.byName(
                nodeState(storage, key).getStringOr("direction", ""));
        BlockPos pos = parseKey(key);
        for (int i = 0; i < 27; i++) {
            icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }
        for (Map.Entry<Integer, Direction> e : buttons.entrySet()) {
            Direction dir = e.getValue();
            boolean selected = dir == current;
            ItemStack icon;
            if (pos != null) {
                BlockState target = level.getBlockState(pos.relative(dir));
                icon = !target.isAir()
                        ? new ItemStack(target.getBlock().asItem())
                        : new ItemStack(selected
                                ? Items.STAINED_GLASS_PANE.lime()
                                : Items.STAINED_GLASS_PANE.red());
            } else {
                icon = new ItemStack(selected
                        ? Items.STAINED_GLASS_PANE.lime()
                        : Items.STAINED_GLASS_PANE.red());
            }
            icons.setItem(e.getKey(), icon(icon,
                    (selected ? "» " : "") + "Direction " + dir.getSerializedName().toUpperCase(Locale.ROOT),
                    "Left Click: Set direction",
                    selected ? "Currently selected" : ""));
        }
        icons.setItem(13, icon(new ItemStack(Items.PAPER),
                "Selected: " + (current == null ? "none"
                        : current.getSerializedName().toUpperCase(Locale.ROOT)),
                "The container on this face joins", "the network's storage."));
    }

    // =====================================================================
    // Generic menu + containers
    // =====================================================================

    /** Click handler for decorative button slots. */
    private interface ButtonHandler {
        void click(int slot, int button, ContainerInput type, Player player);
    }

    /** A slot the player cannot interact with (borders and icons). */
    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    /**
     * A small chest menu mixing functional slots (backed by a Container) with
     * decorative icons/buttons. Clicks on non-functional slots are swallowed
     * and resynced so no ghost item stays on the cursor.
     */
    private static final class NodeMenu extends AbstractContainerMenu {
        private final int size;
        private final Set<Integer> functional;
        private final ButtonHandler buttons;

        NodeMenu(MenuType<?> type, int syncId, Inventory playerInv, Container container,
                int size, Set<Integer> functional, ButtonHandler buttons) {
            super(type, syncId);
            this.size = size;
            this.functional = functional;
            this.buttons = buttons;
            for (int i = 0; i < size; i++) {
                addSlot(functional.contains(i)
                        ? new Slot(container, i, 0, 0)
                        : new DecoSlot(container, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col, 0, 0));
            }
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (slotId >= 0 && slotId < size && !functional.contains(slotId)) {
                if (buttons != null) {
                    buttons.click(slotId, button, type, player);
                }
                this.sendAllDataToRemote();
                return;
            }
            super.clicked(slotId, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = getSlot(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack copy = slot.getItem().copy();
            if (index < size) {
                if (!moveItemStackTo(slot.getItem(), size, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                boolean moved = false;
                for (int target : functional) {
                    if (moveItemStackTo(slot.getItem(), target, target + 1, false)) {
                        moved = true;
                        break;
                    }
                }
                if (!moved) {
                    return ItemStack.EMPTY;
                }
            }
            if (slot.getItem().isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return copy;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    /** Functional slots delegate to {@code backing}; others show icons. */
    private static final class IconLayer implements Container {
        private final Container backing;
        private final SimpleContainer icons;

        IconLayer(Container backing, SimpleContainer icons) {
            this.backing = backing;
            this.icons = icons;
        }

        SimpleContainer icons() {
            return icons;
        }

        @Override
        public int getContainerSize() {
            return backing.getContainerSize();
        }

        @Override
        public boolean isEmpty() {
            return backing.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            ItemStack icon = icons.getItem(slot);
            return icon.isEmpty() ? backing.getItem(slot) : icon;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return backing.removeItem(slot, amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return backing.removeItemNoUpdate(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            backing.setItem(slot, stack);
        }

        @Override
        public void setChanged() {
            backing.setChanged();
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }

        @Override
        public void clearContent() {}
    }

    /**
     * Live indexed view over a node state's "items" list. Reads decode a single
     * slot; writes re-read the list, apply the change, and write back so a
     * tick-side mutation between reads is not clobbered.
     */
    private static final class SlotView implements Container {
        private final SlimefunStorage storage;
        private final String key;
        private final int offset;
        private final int size;

        SlotView(SlimefunStorage storage, String key, int offset, int size) {
            this.storage = storage;
            this.key = key;
            this.offset = offset;
            this.size = size;
        }

        @Override
        public int getContainerSize() {
            return size;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < size; i++) {
                if (!getItem(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot < 0 || slot >= size
                    ? ItemStack.EMPTY
                    : nodeSlot(storage, key, offset + slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            writeNodeSlot(storage, key, offset + slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            writeNodeSlot(storage, key, offset + slot, ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < size) {
                writeNodeSlot(storage, key, offset + slot, stack);
            }
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < size; i++) {
                setItem(i, ItemStack.EMPTY);
            }
        }
    }

    /**
     * Live view over a cell's persisted 54 slots. getItem serves a cached
     * array; every mutation re-reads the state first so network-side writes
     * (importers, the grid) between menu reads are merged, not clobbered.
     */
    private static final class CellContainer implements Container {
        private final SlimefunStorage storage;
        private final String key;
        private ItemStack[] slots;

        CellContainer(SlimefunStorage storage, String key) {
            this.storage = storage;
            this.key = key;
            this.slots = readCell(storage, key);
        }

        private void reload() {
            slots = readCell(storage, key);
        }

        private void apply(int slot, ItemStack stack) {
            reload();
            slots[slot] = stack;
            writeCell(storage, key, slots);
        }

        @Override
        public int getContainerSize() {
            return CELL_SIZE;
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack s : slots) {
                if (!s.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot < 0 || slot >= CELL_SIZE ? ItemStack.EMPTY : slots[slot];
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            apply(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            apply(slot, ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < CELL_SIZE) {
                apply(slot, stack);
            }
        }

        @Override
        public void setChanged() {
            writeCell(storage, key, slots);
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }

        @Override
        public void clearContent() {
            java.util.Arrays.fill(slots, ItemStack.EMPTY);
            writeCell(storage, key, slots);
        }
    }

    // =====================================================================
    // Network Grid (AbstractGrid/NetworkGrid port)
    // =====================================================================

    private static final class GridMenu extends AbstractContainerMenu {

        private static final int[] DISPLAY = {
            0, 1, 2, 3, 4, 5, 6, 7,
            9, 10, 11, 12, 13, 14, 15, 16,
            18, 19, 20, 21, 22, 23, 24, 25,
            27, 28, 29, 30, 31, 32, 33, 34,
            36, 37, 38, 39, 40, 41, 42, 43,
            45, 46, 47, 48, 49, 50, 51, 52
        };
        private static final int INPUT = 8;
        private static final int SORT = 26;
        private static final int FILTER = 35;
        private static final int PREV = 44;
        private static final int NEXT = 53;
        private static final int BORDER = 17;

        private final SlimefunStorage storage;
        private final ServerLevel level;
        private final String nodeKey;
        private final String dim;
        private final BlockPos pos;
        private final GridView view;
        private List<StoredItem> entries = List.of();
        private ItemStack[] displayStacks = new ItemStack[DISPLAY.length];
        private int page;
        private int poll;
        private boolean sortByCount;
        private String filter;

        private GridMenu(int syncId, Inventory playerInv, SlimefunStorage storage,
                ServerLevel level, String nodeKey) {
            super(MenuType.GENERIC_9x6, syncId);
            this.storage = storage;
            this.level = level;
            this.nodeKey = nodeKey;
            this.dim = dimensionOf(nodeKey);
            this.pos = parseKey(nodeKey);
            this.view = new GridView();
            for (int i = 0; i < 54; i++) {
                addSlot(i == INPUT ? new Slot(view, i, 0, 0) : new DecoSlot(view, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col, 0, 0));
            }
            refresh();
        }

        private static int displayIndex(int slotId) {
            for (int i = 0; i < DISPLAY.length; i++) {
                if (DISPLAY[i] == slotId) {
                    return i;
                }
            }
            return -1;
        }

        private Scan scan() {
            return scanNetwork(storage.blockMap(), dim, pos);
        }

        private void refresh() {
            Scan scan = scan();
            if (scan.usable()) {
                ItemStack input = nodeSlot(storage, nodeKey, 0);
                if (!input.isEmpty()) {
                    writeNodeSlot(storage, nodeKey, 0,
                            networkInsert(storage, level, scan, input));
                }
            }
            List<StoredItem> all = scan.usable()
                    ? networkContents(storage, level, scan)
                    : List.of();
            var stream = all.stream();
            if (filter != null) {
                stream = stream.filter(e -> e.stack().getHoverName().getString()
                        .toLowerCase(Locale.ROOT).contains(filter));
            }
            entries = stream.sorted(sortByCount
                    ? Comparator.comparingInt(StoredItem::amount).reversed()
                    : Comparator.comparing(e -> e.stack().getHoverName().getString(),
                            String.CASE_INSENSITIVE_ORDER))
                    .toList();
            int maxPage = Math.max(0, (entries.size() - 1) / DISPLAY.length);
            if (page > maxPage) {
                page = maxPage;
            }
            displayStacks = new ItemStack[DISPLAY.length];
            int start = page * DISPLAY.length;
            for (int i = 0; i < DISPLAY.length; i++) {
                displayStacks[i] = start + i < entries.size()
                        ? displayStack(entries.get(start + i))
                        : ItemStack.EMPTY;
            }
        }

        private static ItemStack displayStack(StoredItem entry) {
            ItemStack show = entry.stack().copy();
            show.setCount((int) Math.min(entry.amount(), entry.stack().getMaxStackSize()));
            List<Component> lore = new ArrayList<>(
                    show.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            lore.add(Component.literal(""));
            lore.add(Component.literal("Amount: " + entry.amount()));
            lore.add(Component.literal("Left: take 1  Right: take a stack"));
            lore.add(Component.literal("Shift+Right: stack to inventory"));
            show.set(DataComponents.LORE, new ItemLore(lore));
            return show;
        }

        @Override
        public void broadcastChanges() {
            if (++poll >= GRID_REFRESH) {
                poll = 0;
                refresh();
            }
            super.broadcastChanges();
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            int di = displayIndex(slotId);
            if (di >= 0) {
                onDisplayClick(di, button, type, player);
                refresh();
                this.sendAllDataToRemote();
                return;
            }
            if (slotId >= 0 && slotId < 54) {
                switch (slotId) {
                    case INPUT -> {
                        super.clicked(slotId, button, type, player);
                        refresh();
                        this.sendAllDataToRemote();
                        return;
                    }
                    case SORT -> sortByCount = !sortByCount;
                    case FILTER -> {
                        if (button == 1) {
                            filter = null;
                        } else if (player instanceof ServerPlayer sp) {
                            sp.sendSystemMessage(Component.literal(
                                    "Type what you would like to filter this grid to"));
                            ChatInput.await(sp, message -> {
                                filter = message.isBlank()
                                        ? null
                                        : message.toLowerCase(Locale.ROOT);
                                page = 0;
                                refresh();
                                GridMenu.this.broadcastChanges();
                            });
                        }
                    }
                    case PREV -> {
                        if (page > 0) {
                            page--;
                        }
                    }
                    case NEXT -> page++;
                    default -> {
                    }
                }
                refresh();
                this.sendAllDataToRemote();
                return;
            }
            super.clicked(slotId, button, type, player);
        }

        /**
         * Upstream retrieveItem: left = 1 to cursor, right = a stack to cursor
         * (empty cursor only), shift = to the player's inventory.
         */
        private void onDisplayClick(int index, int button, ContainerInput type, Player player) {
            int entryIndex = page * DISPLAY.length + index;
            if (entryIndex >= entries.size()) {
                return;
            }
            StoredItem entry = entries.get(entryIndex);
            ItemStack template = entry.stack();
            Scan scan = scan();
            if (!scan.usable()) {
                return;
            }
            if (type == ContainerInput.QUICK_MOVE) {
                int want = button == 1 ? template.getMaxStackSize() : 1;
                ItemStack got = networkExtract(storage, level, scan, template, want);
                if (!got.isEmpty()) {
                    ItemStack leftover = got.copy();
                    moveItemStackTo(leftover, 54, slots.size(), true);
                    if (!leftover.isEmpty()) {
                        networkInsert(storage, level, scan, leftover);
                    }
                }
                return;
            }
            if (type != ContainerInput.PICKUP) {
                return;
            }
            ItemStack cursor = getCarried();
            if (button == 0) {
                if (cursor.isEmpty()) {
                    ItemStack got = networkExtract(storage, level, scan, template, 1);
                    if (!got.isEmpty()) {
                        setCarried(got);
                    }
                } else if (ItemStack.isSameItemSameComponents(cursor, template)
                        && cursor.getCount() < cursor.getMaxStackSize()) {
                    ItemStack got = networkExtract(storage, level, scan, template, 1);
                    if (!got.isEmpty()) {
                        cursor.grow(1);
                        setCarried(cursor);
                    }
                }
            } else if (button == 1 && cursor.isEmpty()) {
                ItemStack got = networkExtract(storage, level, scan,
                        template, template.getMaxStackSize());
                if (!got.isEmpty()) {
                    setCarried(got);
                }
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = getSlot(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            if (index == INPUT) {
                ItemStack copy = slot.getItem().copy();
                if (!moveItemStackTo(slot.getItem(), 54, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
                if (slot.getItem().isEmpty()) {
                    slot.setByPlayer(ItemStack.EMPTY);
                } else {
                    slot.setChanged();
                }
                return copy;
            }
            if (index >= 54) {
                ItemStack input = slot.getItem().copy();
                Scan scan = scan();
                if (!scan.usable()) {
                    return ItemStack.EMPTY;
                }
                ItemStack remainder = networkInsert(storage, level, scan, input);
                if (remainder.getCount() >= input.getCount()) {
                    return ItemStack.EMPTY;
                }
                slot.container.setItem(slot.getContainerSlot(), remainder);
                slot.setChanged();
                refresh();
                return input;
            }
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        static void open(Player player, ServerLevel level, String key, String title) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            player.openMenu(new SimpleMenuProvider(
                    (syncId, inv, p) -> new GridMenu(syncId, inv, storage, level, key),
                    Component.literal(title)));
        }

        /** Live view over the aggregated network contents + grid input slot. */
        private final class GridView implements Container {
            @Override
            public int getContainerSize() {
                return 54;
            }

            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public ItemStack getItem(int slot) {
                if (slot == INPUT) {
                    return nodeSlot(storage, nodeKey, 0);
                }
                if (slot == BORDER) {
                    return new ItemStack(Items.STAINED_GLASS_PANE.lightGray());
                }
                if (slot == SORT) {
                    return icon(new ItemStack(Items.STAINED_GLASS_PANE.blue()),
                            "Change Sort Order",
                            "Sorting: " + (sortByCount ? "Amount" : "A-Z"));
                }
                if (slot == FILTER) {
                    return icon(new ItemStack(Items.NAME_TAG),
                            "Set Filter (Right Click to Clear)",
                            filter == null ? "No filter set" : "Filter: " + filter);
                }
                if (slot == PREV) {
                    return icon(new ItemStack(Items.STAINED_GLASS_PANE.red()),
                            "Previous Page", "Page " + (page + 1));
                }
                if (slot == NEXT) {
                    return icon(new ItemStack(Items.STAINED_GLASS_PANE.red()), "Next Page");
                }
                int di = displayIndex(slot);
                return di >= 0 && displayStacks[di] != null
                        ? displayStacks[di]
                        : new ItemStack(Items.STAINED_GLASS_PANE.lightGray());
            }

            @Override
            public ItemStack removeItem(int slot, int amount) {
                if (slot != INPUT) {
                    return ItemStack.EMPTY;
                }
                ItemStack current = nodeSlot(storage, nodeKey, 0);
                if (current.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                ItemStack taken = current.split(amount);
                writeNodeSlot(storage, nodeKey, 0, current);
                return taken;
            }

            @Override
            public ItemStack removeItemNoUpdate(int slot) {
                if (slot != INPUT) {
                    return ItemStack.EMPTY;
                }
                ItemStack current = nodeSlot(storage, nodeKey, 0);
                writeNodeSlot(storage, nodeKey, 0, ItemStack.EMPTY);
                return current;
            }

            @Override
            public void setItem(int slot, ItemStack stack) {
                if (slot == INPUT) {
                    writeNodeSlot(storage, nodeKey, 0, stack);
                }
            }

            @Override
            public void setChanged() {
                storage.touchMachines();
            }

            @Override
            public boolean stillValid(Player p) {
                return true;
            }

            @Override
            public void clearContent() {}
        }
    }

    // =====================================================================
    // Pre-existing public API (controller-rooted snapshot + cell store)
    // =====================================================================

    /**
     * Immutable result of a bounded graph walk from one imported controller.
     *
     * @param controllerKey controller block-map key
     * @param nodeKeys connected network object keys, including controller
     * @param cellKeys connected Network Cell keys
     * @param overburdened true if the max-node bound stopped discovery
     * @param multipleControllers true if discovery encountered another controller
     */
    public record NetworkSnapshot(
            String controllerKey,
            List<String> nodeKeys,
            List<String> cellKeys,
            boolean overburdened,
            boolean multipleControllers) {
        public NetworkSnapshot {
            nodeKeys = List.copyOf(nodeKeys);
            cellKeys = List.copyOf(cellKeys);
        }

        /** Store operations are refused rather than silently using a partial graph. */
        public boolean isUsable() {
            return !overburdened && !multipleControllers;
        }
    }

    /**
     * Walks six-face-connected imported Networks objects, matching upstream
     * {@code NetworkNode.addAllChildren()}. The caller-provided cap is clamped
     * to the controller's upstream 10–5000 setting range.
     */
    public static NetworkSnapshot discover(
            SlimefunStorage storage, String controllerKey, int configuredMaxNodes) {
        int maxNodes = Math.max(MIN_MAX_NODES, Math.min(MAX_MAX_NODES, configuredMaxNodes));
        Map<String, String> blocks = storage.blockMap();
        if (!"NTW_CONTROLLER".equals(blocks.get(controllerKey)) || parseKey(controllerKey) == null) {
            return new NetworkSnapshot(controllerKey, List.of(), List.of(), false, false);
        }

        ArrayDeque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        List<String> cells = new ArrayList<>();
        queue.add(controllerKey);
        visited.add(controllerKey);
        boolean overburdened = false;
        boolean multipleControllers = false;

        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            BlockPos pos = parseKey(current);
            if (pos == null) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos adjacent = pos.relative(direction);
                String neighborKey = key(dimensionOf(controllerKey), adjacent);
                String neighborId = blocks.get(neighborKey);
                if (neighborId == null || !NETWORK_NODES.contains(neighborId) || visited.contains(neighborKey)) {
                    continue;
                }
                if ("NTW_CONTROLLER".equals(neighborId)) {
                    // NetworkObject placement rejects joining two active controllers.
                    multipleControllers = true;
                    continue;
                }
                if (visited.size() >= maxNodes) {
                    overburdened = true;
                    queue.clear();
                    break;
                }
                visited.add(neighborKey);
                queue.addLast(neighborKey);
                if ("NTW_CELL".equals(neighborId)) {
                    cells.add(neighborKey);
                }
            }
        }
        return new NetworkSnapshot(
                controllerKey, new ArrayList<>(visited), cells, overburdened, multipleControllers);
    }

    /**
     * Inserts as much of {@code offered} as fits in connected cell inventories.
     * Returns the uninserted remainder (empty if fully inserted). The provided
     * stack is not mutated.
     */
    public static ItemStack insert(
            SlimefunStorage storage, NetworkSnapshot network, ItemStack offered) {
        if (!network.isUsable() || offered.isEmpty()) {
            return offered.copy();
        }
        return insertCells(storage, network.cellKeys(), offered);
    }

    /**
     * Withdraws up to {@code amount} exact item/component matches across the
     * network's cells. Returns an empty stack if there is no match.
     */
    public static ItemStack extract(
            SlimefunStorage storage, NetworkSnapshot network, ItemStack requested, int amount) {
        if (!network.isUsable() || requested.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        return extractCells(storage, network.cellKeys(), requested, amount);
    }

    /** An exact-item aggregate from the network's connected cells. */
    public record StoredItem(ItemStack stack, int amount) {}

    /** Returns an aggregated snapshot of the cell contents, preserving exact item components. */
    public static List<StoredItem> contents(SlimefunStorage storage, NetworkSnapshot network) {
        Map<String, StoredItem> contents = new HashMap<>();
        for (String cellKey : network.cellKeys()) {
            for (ItemStack stack : readCell(storage, cellKey)) {
                accumulate(contents, stack);
            }
        }
        return List.copyOf(contents.values());
    }

    private static ItemStack[] readCell(SlimefunStorage storage, String cellKey) {
        ItemStack[] slots = new ItemStack[CELL_SIZE];
        java.util.Arrays.fill(slots, ItemStack.EMPTY);
        ListTag entries = storage.machineState(CELL_STATE_PREFIX + cellKey).getListOrEmpty("items");
        for (Tag entry : entries) {
            entry.asCompound().ifPresent(slot -> {
                int index = slot.getIntOr("slot", -1);
                if (index < 0 || index >= slots.length) {
                    return;
                }
                slot.getCompound("stack")
                        .flatMap(encoded -> ItemStack.OPTIONAL_CODEC
                                .parse(net.minecraft.nbt.NbtOps.INSTANCE, encoded)
                                .result())
                        .ifPresent(stack -> slots[index] = stack);
            });
        }
        return slots;
    }

    private static void writeCell(SlimefunStorage storage, String cellKey, ItemStack[] slots) {
        ListTag entries = new ListTag();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putInt("slot", i);
            ItemStack.OPTIONAL_CODEC
                    .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, slots[i])
                    .result()
                    .ifPresent(encoded -> entry.put("stack", encoded));
            entries.add(entry);
        }
        storage.machineState(CELL_STATE_PREFIX + cellKey).put("items", entries);
        storage.touchMachines();
    }

    private static String dimensionOf(String key) {
        int separator = key.indexOf(';');
        return separator < 0 ? "" : key.substring(0, separator);
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static BlockPos parseKey(String key) {
        String[] parts = key.split(";", -1);
        if (parts.length != 4 || parts[0].isEmpty()) {
            return null;
        }
        try {
            return new BlockPos(
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
