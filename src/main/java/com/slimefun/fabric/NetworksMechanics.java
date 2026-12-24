package com.slimefun.fabric;

import com.google.gson.JsonParser;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineContainer;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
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
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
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
 * <p>Power is spent on successful wireless transfers, encoding and auto crafts.
 */
public final class NetworksMechanics implements ModInitializer {

    /** Upstream's controller setting defaults to 2000 and is bounded 10–5000. */
    public static final int DEFAULT_MAX_NODES = 2_000;
    public static final int MIN_MAX_NODES = 10;
    public static final int MAX_MAX_NODES = 5_000;
    private static final int ELECTRIC_SCAN_CAP = 200;
    private static final String DEBUG_KEY = "network_debugging";
    private static final String RAKE_USES_KEY = "networks:rake_uses";
    private static int maxNodes = DEFAULT_MAX_NODES;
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
    private static final String TX = "NTW_NETWORK_WIRELESS_TRANSMITTER";
    private static final String RX = "NTW_NETWORK_WIRELESS_RECEIVER";
    private static final int BUFFER = 25, OUTPUT = 16, BLUEPRINT = 10;
    private static final List<Integer> MATRIX = List.of(2, 3, 4, 11, 12, 13, 20, 21, 22);
    // upstream NetworkQuantumWorkbench: 45-slot menu, inputs at 10-12/19-21/28-30,
    // craft button 23, output 25
    private static final List<Integer> QW_MATRIX = List.of(10, 11, 12, 19, 20, 21, 28, 29, 30);
    private static final int QW_CRAFT = 23;
    private static final int QW_OUTPUT = 25;
    private static final Map<String, Integer> CAPACITY = Map.of("NTW_CAPACITOR_1", 1000,
            "NTW_CAPACITOR_2", 10000, "NTW_CAPACITOR_3", 100000, "NTW_CAPACITOR_4", 1000000);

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
            "NTW_AUTO_CRAFTER_WITHHOLDING",
            "NTW_QUANTUM_WORKBENCH");

    private static final Map<String, Integer> RAKE_USES = Map.of(
            "NTW_RAKE_1", 250, "NTW_RAKE_2", 1_000, "NTW_RAKE_3", 9_999);
    private static final Set<String> RAKE_TARGETS = Set.of(
            "NTW_BRIDGE", "NTW_MONITOR", "NTW_PUSHER", "NTW_GRABBER", "NTW_IMPORT", "NTW_EXPORT",
            "NTW_VANILLA_GRABBER", "NTW_VANILLA_PUSHER", TX, RX);

    /** sf id of a block being broken, captured in BEFORE for the AFTER handler. */
    private static final Map<UUID, String> BROKEN_NTW = new HashMap<>();

    public NetworksMechanics() {}

    // =====================================================================
    // Registration
    // =====================================================================

    @Override
    public void onInitialize() {
        maxNodes = loadMaxNodes(FabricLoader.getInstance().getConfigDir().resolve("slimefun/networks.json"));
        var toolPhase = Identifier.fromNamespaceAndPath("slimefun", "networks_tools");
        UseBlockCallback.EVENT.addPhaseOrdering(toolPhase, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(toolPhase, NetworksMechanics::onToolUse);
        UseBlockCallback.EVENT.register(NetworksMechanics::onUseBlock);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
            InteractionResult r = useRemote(player, level, player.getItemInHand(hand), null);
            return r == null ? InteractionResult.PASS : r;
        });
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

    static int loadMaxNodes(Path file) {
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, """
                        {
                          "NTW_CONTROLLER": {
                            "max_nodes": %d
                          }
                        }
                        """.formatted(DEFAULT_MAX_NODES));
                return DEFAULT_MAX_NODES;
            }
            try (var reader = Files.newBufferedReader(file)) {
                var controller = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("NTW_CONTROLLER");
                if (controller == null || !controller.has("max_nodes")) return DEFAULT_MAX_NODES;
                var value = controller.get("max_nodes").getAsJsonPrimitive();
                if (value.isNumber()) {
                    int limit = value.getAsBigDecimal().intValueExact();
                    if (limit >= MIN_MAX_NODES && limit <= MAX_MAX_NODES) return limit;
                }
            }
        } catch (IOException | RuntimeException e) {
            SlimefunMod.LOGGER.warn("Could not read NTW_CONTROLLER.max_nodes in {}; using {}", file, DEFAULT_MAX_NODES, e);
            return DEFAULT_MAX_NODES;
        }
        SlimefunMod.LOGGER.warn("NTW_CONTROLLER.max_nodes in {} must be an integer from {} to {}; using {}",
                file, MIN_MAX_NODES, MAX_MAX_NODES, DEFAULT_MAX_NODES);
        return DEFAULT_MAX_NODES;
    }

    // =====================================================================
    // Right-click interactions
    // =====================================================================

    private static InteractionResult onToolUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)
                || !Addons.isEnabled("networks") || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        ItemStack heldTool = player.getItemInHand(hand);
        String heldToolId = SlimefunItems.idOf(heldTool);
        if (heldToolId == null) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        Integer uses = RAKE_USES.get(heldToolId);
        if (uses != null) {
            useRake(serverPlayer, serverLevel, pos, SlimefunBlocks.idAt(level, pos), heldTool, uses);
            return InteractionResult.FAIL;
        }
        if ("NTW_DEBUG_STICK".equals(heldToolId)) {
            return useDebugger(serverPlayer, serverLevel, pos, SlimefunBlocks.idAt(level, pos));
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel)
                || !Addons.isEnabled("networks")) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        // upstream NetworkCrayon: right-click controller toggles crayon visualization
        ItemStack heldTool = player.getItemInHand(hand);
        String heldToolId = SlimefunItems.idOf(heldTool);
        if ("NTW_CONTROLLER".equals(id) && "NTW_CRAYON".equals(heldToolId)) {
            SlimefunStorage storage0 = SlimefunStorage.get(serverLevel.getServer());
            String key0 = blockKey(level, hit.getBlockPos());
            var st = storage0.machineState(key0);
            boolean had = st.getBooleanOr("crayon", false);
            st.putBoolean("crayon", !had);
            storage0.touchMachines();
            player.sendSystemMessage(Component.literal(had ? "Crayon removed from network." : "Crayon added to network."));
            return InteractionResult.FAIL;
        }
        // upstream NetworkProbe: right-click controller displays per-type node counts
        if ("NTW_CONTROLLER".equals(id) && "NTW_PROBE".equals(heldToolId)) {
            SlimefunStorage storage0 = SlimefunStorage.get(serverLevel.getServer());
            String key0 = blockKey(level, hit.getBlockPos());
            Scan scan = scanNetwork(storage0.blockMap(), dimensionOf(key0), hit.getBlockPos());
            java.util.Map<String, Integer> counts = new java.util.HashMap<>();
            for (String nodeKey : scan.nodes()) {
                String nodeId = storage0.blockMap().get(nodeKey);
                if (nodeId != null) {
                    counts.merge(nodeId, 1, Integer::sum);
                }
            }
            player.sendSystemMessage(Component.literal("Network probe — " + scan.nodes().size() + " nodes"
                    + (scan.overburdened() ? " (" + overburdenedStatus() + ")" : "") + ":"));
            counts.entrySet().stream().sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed())
                    .forEach(en -> player.sendSystemMessage(Component.literal(
                            "  " + en.getKey() + ": " + en.getValue())));
            return InteractionResult.FAIL;
        }
        // Remote binding: sneak-right-click a plain NTW_GRID with a remote in hand.
        // Upstream NetworkRemote.setGrid stores the grid Location in item PDC; here the
        // binding lives in a visible lore line per the vanilla-client rule.
        ItemStack heldRemote = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && "NTW_GRID".equals(id) && REMOTE_RANGES.containsKey(SlimefunItems.idOf(heldRemote))) {
            String key0 = blockKey(level, hit.getBlockPos());
            bindRemote(heldRemote, key0);
            player.sendSystemMessage(Component.literal("Grid has been bound to the remote."));
            return InteractionResult.FAIL;
        }
        InteractionResult remoteUse = useRemote(player, level, heldRemote, level);
        if (remoteUse != null) {
            return remoteUse;
        }
        if (id == null || !NETWORK_NODES.contains(id)) {
            return InteractionResult.PASS;
        }
        String key = blockKey(level, hit.getBlockPos());
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        if (CAPACITY.containsKey(id)) {
            SimpleContainer icons = new SimpleContainer(9);
            icons.setItem(4, icon(SlimefunItems.stack(id), "Network Capacitor",
                    "Charge: " + storage.charge(key) + " / " + CAPACITY.get(id) + " J"));
            player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new NodeMenu(
                    MenuType.GENERIC_9x1, sync, inv, icons, 9, Set.of(), null), com.slimefun.fabric.ComputerGui.windowTitle("Network Power", "energy", 1)));
            return InteractionResult.FAIL;
        }
        if ((TX.equals(id) || RX.equals(id)) && "NTW_WIRELESS_CONFIGURATOR".equals(
                SlimefunItems.idOf(player.getItemInHand(hand)))) {
            configure(player, player.getItemInHand(hand), storage, key, id);
            return InteractionResult.FAIL;
        }
        switch (id) {
            case "NTW_GRID" -> {
                GridMenu.open(player, serverLevel, key, "Network Grid");
                return InteractionResult.FAIL;
            }
            case "NTW_CRAFTING_GRID" -> {
                if (player.isShiftKeyDown()) openWorkstation(player, serverLevel, storage, key, id);
                else GridMenu.open(player, serverLevel, key, "Network Crafting Grid (sneak to craft)");
                return InteractionResult.FAIL;
            }
            case "NTW_RECIPE_ENCODER", "NTW_AUTO_CRAFTER", "NTW_AUTO_CRAFTER_WITHHOLDING", TX, RX -> {
                openWorkstation(player, serverLevel, storage, key, id);
                return InteractionResult.FAIL;
            }
            case "NTW_GRABBER", "NTW_PUSHER", "NTW_VANILLA_GRABBER", "NTW_VANILLA_PUSHER" -> {
                openMonitor(player, serverLevel, storage, key);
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
            case "NTW_QUANTUM_WORKBENCH" -> {
                openQuantumWorkbench(player, serverLevel, storage, key);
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
            case "NTW_POWER_DISPLAY" -> {
                openPowerDisplay(player, storage, key);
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

    private static void useRake(ServerPlayer player, ServerLevel level, BlockPos pos, String id,
            ItemStack rake, int maxUses) {
        if (id == null || !RAKE_TARGETS.contains(id) || !level.mayInteract(player, pos)) return;
        BlockState before = level.getBlockState(pos);
        boolean needsSelfDrop = !player.preventsBlockDrops() && !player.hasCorrectToolForDrops(before);
        if (!player.gameMode.destroyBlock(pos) || level.getBlockState(pos) == before) return;
        if (needsSelfDrop) {
            BreakDropCapture.consume(level, pos);
            BreakDropCapture.consumeState(level, pos);
            Block.popResource(level, pos, SlimefunItems.stack(id));
        }

        CompoundTag data = rake.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int remaining = data.getIntOr(RAKE_USES_KEY, maxUses) - 1;
        if (remaining <= 0) {
            rake.shrink(1);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, 1f, 1f);
            return;
        }
        ItemStack used = rake.getCount() > 1 ? rake.split(1) : rake;
        data.putInt(RAKE_USES_KEY, remaining);
        used.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        List<Component> lore = new ArrayList<>(used.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        Component line = Component.literal(remaining + " Uses ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("left").withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < lore.size(); i++) {
            if (lore.get(i).getString().endsWith(" Uses left")) {
                lore.set(i, line);
                line = null;
                break;
            }
        }
        if (line != null) lore.add(line);
        used.set(DataComponents.LORE, new ItemLore(lore));
        if (used != rake) {
            player.getInventory().placeItemBackInInventory(used, false, Prediction.SERVER_ONLY);
        }
    }

    private static InteractionResult useDebugger(ServerPlayer player, ServerLevel level, BlockPos pos, String id) {
        if (!level.getServer().getPlayerList().isOp(new NameAndId(player.getGameProfile()))) {
            player.sendSystemMessage(Component.literal("You can only use this tool as an op'd player."));
            return InteractionResult.FAIL;
        }
        if (id == null || !NETWORK_NODES.contains(id) || "NTW_QUANTUM_WORKBENCH".equals(id)) {
            return InteractionResult.PASS;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        var state = storage.machineState(blockKey(level, pos));
        boolean enabled = !state.getBooleanOr(DEBUG_KEY, false);
        state.putBoolean(DEBUG_KEY, enabled);
        storage.touchMachines();
        player.sendSystemMessage(Component.literal("Debugging for this block has been set to: " + enabled + "."));
        if (enabled) {
            player.sendSystemMessage(Component.literal("It will last until a restart or you toggle it off."));
        }
        return InteractionResult.FAIL;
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
        if (CAPACITY.containsKey(id)) storage.clearCharge(key);
    }

    // =====================================================================
    // Network remotes (upstream NetworkRemote: ranges 150 / 500 / same-dimension / unlimited)
    // =====================================================================

    private static final Map<String, Integer> REMOTE_RANGES = Map.of(
            "NTW_REMOTE", 150,
            "NTW_REMOTE_EMPOWERED", 500,
            "NTW_REMOTE_PRISTINE", 0,
            "NTW_REMOTE_ULTIMATE", -1);

    static void bindRemote(ItemStack remote, String key) {
        var lore = new java.util.ArrayList<>(remote.getOrDefault(
                net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY).lines());
        lore.removeIf(line -> line.getString().startsWith("Bound: "));
        lore.add(Component.literal("Bound: " + key));
        remote.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lore));
    }

    private static String remoteBinding(ItemStack remote) {
        var lore = remote.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        for (Component line : lore.lines()) {
            String text = line.getString();
            if (text.startsWith("Bound: ")) {
                return text.substring("Bound: ".length());
            }
        }
        return null;
    }

    /** Returns null when the held item is no remote; otherwise the result to use. */
    static InteractionResult useRemote(Player player, Level level, ItemStack held, Level blockLevel) {
        String heldId = SlimefunItems.idOf(held);
        Integer range = heldId == null ? null : REMOTE_RANGES.get(heldId);
        if (range == null || level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        if (player.isShiftKeyDown()) {
            return null; // sneak-clicks are for binding, handled in the block path
        }
        openBoundGrid(player, serverLevel, held, range);
        return InteractionResult.FAIL;
    }

    static void openBoundGrid(Player player, ServerLevel serverLevel, ItemStack remote, int range) {
        String key = remoteBinding(remote);
        if (key == null) {
            player.sendSystemMessage(Component.literal("Remote is not bound to a grid."));
            return;
        }
        BlockPos pos = parseKey(key);
        if (pos == null) {
            player.sendSystemMessage(Component.literal("The bound grid can no longer be found."));
            return;
        }
        boolean sameDimension = dimensionOf(key).equals(serverLevel.dimension().identifier().toString());
        if (!sameDimension && range != -1) {
            player.sendSystemMessage(Component.literal("The bound grid is not within reach."));
            return;
        }
        if (range > 0 && sameDimension && player.blockPosition().distSqr(pos) > (double) range * range) {
            player.sendSystemMessage(Component.literal("The bound grid is not within reach."));
            return;
        }
        ServerLevel gridLevel = null;
        for (ServerLevel l : serverLevel.getServer().getAllLevels()) {
            if (l.dimension().identifier().toString().equals(dimensionOf(key))) {
                gridLevel = l;
                break;
            }
        }
        if (gridLevel == null || !gridLevel.isLoaded(pos)) {
            player.sendSystemMessage(Component.literal("The bound grid is not loaded."));
            return;
        }
        if (!"NTW_GRID".equals(SlimefunStorage.get(serverLevel.getServer()).blockId(
                dimensionOf(key), pos.getX(), pos.getY(), pos.getZ()))) {
            player.sendSystemMessage(Component.literal("The bound grid can no longer be found."));
            return;
        }
        GridMenu.open(player, gridLevel, key, "Network Grid (remote)");
    }

    // =====================================================================
    // Per-Slimefun-tick node processing
    // =====================================================================

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % Electric.TICK_INTERVAL != 0
                || !Addons.isEnabled("networks")) {
            return;
        }
        processNodes(server);
    }

    private static final java.util.List<String> TICKED_NODE_IDS = java.util.List.of(
            "NTW_CONTROLLER", "NTW_IMPORT", "NTW_EXPORT", "NTW_VACUUM",
            "NTW_TRASH", "NTW_GRID", "NTW_CRAFTING_GRID", TX, RX, "NTW_POWER_DISPLAY",
            "NTW_AUTO_CRAFTER", "NTW_AUTO_CRAFTER_WITHHOLDING", "NTW_GRABBER", "NTW_PUSHER",
            "NTW_VANILLA_GRABBER", "NTW_VANILLA_PUSHER", "NTW_CAPACITOR_1", "NTW_CAPACITOR_2",
            "NTW_CONTROL_X", "NTW_CONTROL_V",
            "NTW_CAPACITOR_3", "NTW_CAPACITOR_4");

    static void processNodes(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        // indexed per-id scan: iterating the full tracked-block map every slimefun
        // tick was O(all placed blocks) and dominated the server thread once tests
        // accumulated thousands of blocks (jstack-verified)
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (String nodeId : TICKED_NODE_IDS) {
            keys.addAll(storage.keysWithId(nodeId));
        }
        for (String key : keys) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
            String id = blocks.get(key);
            if (id == null) {
                continue;
            }
            var e = java.util.Map.entry(key, id);
            if (SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(e.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, e.getKey());
            BlockPos pos = parseKey(e.getKey());
            if (level == null || pos == null || !level.isLoaded(pos)) {
                continue;
            }
            if (CAPACITY.containsKey(id)) {
                charge(storage, level, blocks, pos, e.getKey(), CAPACITY.get(id));
                continue;
            }
            Scan scan = scanNetwork(blocks, dimensionOf(e.getKey()), pos);
            if (!scan.usable() && !id.equals("NTW_CONTROLLER")) continue;
            switch (id) {
                case "NTW_POWER_DISPLAY" -> Holograms.setText(level, pos, e.getKey(),
                        Component.literal(power(storage, scan) + " J"));
                case TX, RX -> wireless(storage, level, scan, e.getKey(), id);
                case "NTW_GRABBER", "NTW_PUSHER", "NTW_VANILLA_GRABBER", "NTW_VANILLA_PUSHER" ->
                        transfer(storage, level, scan, e.getKey(), pos, id);
                case "NTW_CONTROL_X" -> controlX(storage, level, scan, pos);
                case "NTW_CONTROL_V" -> controlV(storage, level, scan, pos);
                case "NTW_AUTO_CRAFTER", "NTW_AUTO_CRAFTER_WITHHOLDING" ->
                        autoCraft(storage, level, scan, e.getKey(), id.endsWith("WITHHOLDING"));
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

    // NetworkPowerNode is a consumer, not a shared electric storage block. Draw
    // from the buffered electric network without making its charge reversible.
    private static void charge(SlimefunStorage storage, ServerLevel level, Map<String, String> blocks,
            BlockPos pos, String key, int capacity) {
        int stored = storage.charge(key);
        if (stored >= capacity) return;
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        queue.add(pos);
        while (!queue.isEmpty() && seen.size() < ELECTRIC_SCAN_CAP) {
            BlockPos current = queue.removeFirst();
            for (Direction face : Direction.values()) {
                BlockPos next = current.relative(face);
                String source = blockKey(level, next);
                String id = blocks.get(source);
                if (id == null || !Electric.isElectric(id) || !level.isLoaded(next) || !seen.add(next)) continue;
                queue.add(next);
                if (!SlimefunData.electric.getAsJsonObject("capacitors").has(id)) continue;
                int available = storage.charge(source);
                int take = Math.min(capacity - stored, available);
                if (take <= 0) continue;
                storage.setCharge(source, available - take);
                stored += take;
                storage.setCharge(key, stored);
                if (stored == capacity) return;
            }
        }
    }

    private static int power(SlimefunStorage storage, Scan scan) {
        return scan.capacitors().stream().mapToInt(storage::charge).sum();
    }

    private static void spend(SlimefunStorage storage, Scan scan, int amount) {
        for (String cap : scan.capacitors()) {
            int charge = storage.charge(cap);
            int take = Math.min(charge, amount);
            storage.setCharge(cap, charge - take);
            amount -= take;
            if (amount == 0) return;
        }
    }

    static void configure(Player player, ItemStack tool, SlimefunStorage storage, String key, String id) {
        String prefix = "Receiver: ";
        List<Component> lore = new ArrayList<>(tool.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        if (RX.equals(id) && !player.isShiftKeyDown()) {
            lore.removeIf(line -> line.getString().startsWith(prefix));
            lore.add(Component.literal(prefix + key));
            tool.set(DataComponents.LORE, new ItemLore(lore));
            player.sendSystemMessage(Component.literal("Wireless Receiver set."));
        } else if (TX.equals(id) && player.isShiftKeyDown()) {
            String receiver = lore.stream().map(Component::getString).filter(s -> s.startsWith(prefix))
                    .map(s -> s.substring(prefix.length())).findFirst().orElse("");
            if (!dimensionOf(key).equals(dimensionOf(receiver)) || !RX.equals(storage.blockMap().get(receiver))) {
                player.sendSystemMessage(Component.literal("Select a receiver in this world first."));
                return;
            }
            nodeState(storage, key).putString("receiver", receiver);
            storage.touchMachines();
            player.sendSystemMessage(Component.literal("Linked to " + receiver));
        }
    }

    private static void wireless(SlimefunStorage storage, ServerLevel level, Scan scan, String key, String id) {
        ItemStack stack = nodeSlot(storage, key, BUFFER);
        if (stack.isEmpty()) return;
        if (RX.equals(id)) {
            writeNodeSlot(storage, key, BUFFER, networkInsert(storage, level, scan, stack));
            return;
        }
        String target = nodeState(storage, key).getStringOr("receiver", "");
        BlockPos pos = parseKey(target);
        if (pos == null || !dimensionOf(key).equals(dimensionOf(target)) || !level.isLoaded(pos)) return;
        if (!RX.equals(SlimefunBlocks.idAt(level, pos))) {
            nodeState(storage, key).remove("receiver");
            storage.touchMachines();
            return;
        }
        if (!nodeSlot(storage, target, BUFFER).isEmpty() || power(storage, scan) < 500) return;
        ItemStack sent = networkExtract(storage, level, scan, stack, stack.getMaxStackSize());
        if (sent.isEmpty()) return;
        writeNodeSlot(storage, target, BUFFER, sent);
        spend(storage, scan, 500);
    }

    private static void transfer(SlimefunStorage storage, ServerLevel level, Scan scan, String key,
            BlockPos pos, String id) {
        Direction face = Direction.byName(nodeState(storage, key).getStringOr("direction", ""));
        if (face == null) return;
        BlockPos target = pos.relative(face);
        if (!level.isLoaded(target)) return;
        String targetId = SlimefunBlocks.idAt(level, target);
        boolean grab = id.endsWith("GRABBER");
        if (id.startsWith("NTW_VANILLA_")) {
            if (targetId != null) return;
            BlockState state = level.getBlockState(target);
            Container inventory = state.getBlock() instanceof ChestBlock chest
                    ? ChestBlock.getContainer(chest, state, level, target, true)
                    : level.getBlockEntity(target) instanceof Container c ? c : null;
            if (inventory != null) vanillaTransfer(storage, level, pos, key, inventory, grab);
            return;
        }
        if (targetId == null) return;
        String targetKey = blockKey(level, target);
        Container inventory;
        if (Electric.machine(targetId) != null || (grab && Electric.generator(targetId) != null)) {
            MachineContainer machine = new MachineContainer(storage, targetKey);
            inventory = machine;
            if (grab) {
                for (int slot : machine.getSlotsForFace(Direction.DOWN)) {
                    if (grabSlot(storage, level, scan, inventory, slot)) break;
                }
                return;
            }
        } else if (grab && targetId.equals("NTW_EXPORT")) {
            inventory = new SlotView(storage, targetKey, EXPORT_OUTPUT, 1);
        } else if (grab && targetId.equals("NTW_AUTO_CRAFTER_WITHHOLDING")) {
            inventory = new SlotView(storage, targetKey, OUTPUT, 1);
        } else if (!grab && targetId.equals("NTW_IMPORT")) {
            inventory = new SlotView(storage, targetKey, 0, IMPORT_SIZE);
        } else if (targetId.equals(grab ? "NTW_VANILLA_GRABBER" : "NTW_VANILLA_PUSHER")) {
            inventory = new SlotView(storage, targetKey, BUFFER, 1);
        } else return;
        if (grab) {
            grabSlot(storage, level, scan, inventory, 0);
            return;
        }
        for (int template : new int[]{25, 34}) {
            ItemStack filter = nodeSlot(storage, key, template);
            if (filter.isEmpty()) continue;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (inventory instanceof MachineContainer m && !m.canPlaceItemThroughFace(i, filter, face)) continue;
                ItemStack current = inventory.getItem(i);
                if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, filter)) continue;
                int space = filter.getMaxStackSize() - current.getCount();
                if (space <= 0) continue;
                ItemStack fetched = networkExtract(storage, level, scan, filter, space);
                if (!fetched.isEmpty()) inventory.setItem(i, fetched.copyWithCount(current.getCount() + fetched.getCount()));
                break;
            }
        }
    }

    private static boolean grabSlot(SlimefunStorage storage, ServerLevel level, Scan scan, Container target, int slot) {
        ItemStack stack = target.getItem(slot);
        if (stack.isEmpty()) return false;
        target.setItem(slot, networkInsert(storage, level, scan, stack));
        return true;
    }

    private static void vanillaTransfer(SlimefunStorage storage, ServerLevel level, BlockPos pos,
            String key, Container target, boolean grab) {
        ItemStack buffer = nodeSlot(storage, key, BUFFER);
        if (grab != buffer.isEmpty()) return;
        var state = storage.machineStateOrNull(key);
        boolean debug = state != null && state.getBooleanOr(DEBUG_KEY, false);
        if (debug) {
            logDebug(level, pos, "WildChests detected: false");
            logDebug(level, pos, "Block detected as chest: false");
            if (grab) logDebug(level, pos, "WildChest test passed.");
        }
        boolean furnace = target instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
        boolean brewer = target instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
        if (grab) {
            for (int i = 0; i < target.getContainerSize(); i++) {
                ItemStack stack = target.getItem(i);
                if (stack.isEmpty()) continue;
                if (furnace && i != 2 && !(i == 1 && stack.is(Items.BUCKET) && target.getItem(2).isEmpty())) continue;
                if (brewer && (i >= 3 || !stack.is(Items.POTION) || stack.getOrDefault(DataComponents.POTION_CONTENTS,
                        net.minecraft.world.item.alchemy.PotionContents.EMPTY).is(net.minecraft.world.item.alchemy.Potions.WATER))) continue;
                writeNodeSlot(storage, key, BUFFER, target.removeItem(i, stack.getCount()));
                target.setChanged();
                return;
            }
            return;
        }
        // Plan the entire insert before touching either inventory (InvUtils.fits).
        Map<Integer, ItemStack> changes = new HashMap<>();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < target.getContainerSize() && !buffer.isEmpty(); i++) {
                ItemStack current = target.getItem(i);
                if (current.isEmpty() != (pass == 1) || !target.canPlaceItem(i, buffer)) continue;
                if ((furnace || brewer) && !current.isEmpty()) continue;
                if (furnace && i != (target.canPlaceItem(1, buffer) ? 1 : 0)) continue;
                if (brewer && buffer.is(Items.BLAZE_POWDER) && target.getItem(4).isEmpty() && i != 4) continue;
                if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(buffer, current)) continue;
                int moved = Math.min(buffer.getCount(), target.getMaxStackSize(buffer) - current.getCount());
                if (moved <= 0) continue;
                changes.put(i, buffer.copyWithCount(moved + current.getCount()));
                buffer.shrink(moved);
            }
        }
        if (!buffer.isEmpty()) return;
        if (debug && !furnace && !brewer) logDebug(level, pos, "WildChest test passed.");
        changes.forEach(target::setItem);
        target.setChanged();
        writeNodeSlot(storage, key, BUFFER, ItemStack.EMPTY);
    }

    private static void logDebug(ServerLevel level, BlockPos pos, String message) {
        SlimefunMod.LOGGER.info("W[{}] X[{}] Y[{}] Z[{}] - {}",
                level.dimension().identifier(), pos.getX(), pos.getY(), pos.getZ(), message);
    }

    /** Floating status text, mirroring the cargo manager readout. */
    private static void tickController(ServerLevel level, String key, BlockPos pos, Scan scan) {
        String status;
        if (scan.controllers() > 1) {
            status = "Found multiple Controllers";
        } else if (scan.overburdened()) {
            status = overburdenedStatus();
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
    record Scan(Set<String> nodes, List<String> cells, List<String> monitors,
            List<String> greedies, List<String> capacitors, List<String> withholding,
            int controllers, boolean overburdened) {
        boolean usable() {
            return controllers == 1 && !overburdened;
        }
    }

    private static String overburdenedStatus() {
        return "Network overburdened (" + maxNodes + "+ nodes)";
    }

    static Scan scanNetwork(Map<String, String> blocks, String dim, BlockPos start) {
        return scanNetwork(blocks, dim, start, maxNodes);
    }

    static Scan scanNetwork(Map<String, String> blocks, String dim, BlockPos start, int limit) {
        ArrayDeque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        List<String> cells = new ArrayList<>();
        List<String> monitors = new ArrayList<>();
        List<String> greedies = new ArrayList<>();
        List<String> capacitors = new ArrayList<>(), withholding = new ArrayList<>();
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
            if (CAPACITY.containsKey(currentId)) capacitors.add(current);
            if ("NTW_AUTO_CRAFTER_WITHHOLDING".equals(currentId)) withholding.add(current);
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
                if (visited.size() >= limit) {
                    overburdened = true;
                    queue.clear();
                    break;
                }
                visited.add(neighborKey);
                queue.addLast(neighborKey);
            }
        }
        return new Scan(visited, cells, monitors, greedies, capacitors, withholding, controllers, overburdened);
    }

    /**
     * Upstream NetworkRoot.addItemStack: matching greedy blocks swallow the
     * whole stack (overflow is lost, never forwarded), monitor-attached
     * containers top up existing stacks (the barrel pass), then cells merge
     * into matching stacks before filling the first empty slot.
     */
    /**
     * Upstream NetworkControlX ("cutter"): breaks the block it faces and pulls the
     * drops into the network, optionally template-filtered. Deviation: the port has
     * no facing data, so the cutter breaks the block directly below; template
     * filtering is not yet ported — anything breakable is cut.
     */
    private static void controlX(SlimefunStorage storage, ServerLevel level, Scan scan, BlockPos pos) {
        BlockPos target = pos.below();
        var state = level.getBlockState(target);
        if (state.isAir() || state.is(net.minecraft.world.level.block.Blocks.BEDROCK)
                || state.getDestroySpeed(level, target) < 0) {
            return;
        }
        // upstream: template slot 25 — when non-empty, only blocks matching the
        // template item type are cut
        var machineState = storage.machineState(level.dimension().identifier().toString() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
        var templateList = machineState.getListOrEmpty("in");
        if (!templateList.isEmpty()) {
            ItemStack template = com.slimefun.fabric.electric.Electric.decodeStack(
                    templateList.getCompoundOrEmpty(0));
            if (!template.isEmpty() && template.getItem() != state.getBlock().asItem()) {
                return;
            }
        }
        var drops = net.minecraft.world.level.block.Block.getDrops(state, level, target,
                level.getBlockEntity(target));
        if (drops.isEmpty()) {
            return;
        }
        boolean allFit = true;
        java.util.List<ItemStack> remainders = new java.util.ArrayList<>();
        for (ItemStack drop : drops) {
            ItemStack rem = networkInsert(storage, level, scan, drop.copy());
            if (!rem.isEmpty()) {
                allFit = false;
                remainders.add(rem);
            }
        }
        if (!allFit) {
            return; // network full: leave the world untouched (deviation note)
        }
        level.destroyBlock(target, false);
    }

    /**
     * Upstream NetworkControlV ("placer"): places blocks from the network in front.
     * Same facing deviation — places directly below.
     */
    private static void controlV(SlimefunStorage storage, ServerLevel level, Scan scan, BlockPos pos) {
        BlockPos target = pos.below();
        if (!level.getBlockState(target).isAir()) {
            return;
        }
        // pull one placeable block item out of the network. Deviation: probing is
        // limited to common building blocks — scanning the full item registry every
        // tick is too expensive, and upstream's template GUI is not ported.
        // upstream template slot: when set, place exactly the template block type
        var machineState = storage.machineState(level.dimension().identifier().toString()
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
        var templateList = machineState.getListOrEmpty("in");
        if (!templateList.isEmpty()) {
            ItemStack template = com.slimefun.fabric.electric.Electric.decodeStack(
                    templateList.getCompoundOrEmpty(0));
            if (!template.isEmpty()) {
                var block = net.minecraft.world.level.block.Block.byItem(template.getItem());
                if (block != net.minecraft.world.level.block.Blocks.AIR) {
                    ItemStack fetched = networkExtract(storage, level, scan,
                            new ItemStack(template.getItem()), 1);
                    if (!fetched.isEmpty()) {
                        level.setBlock(target, block.defaultBlockState(), 3);
                    }
                }
                return;
            }
        }
        for (net.minecraft.world.level.block.Block block : PLACER_PROBE) {
            ItemStack probe = new ItemStack(block.asItem());
            ItemStack fetched = networkExtract(storage, level, scan, probe, 1);
            if (!fetched.isEmpty()) {
                level.setBlock(target, block.defaultBlockState(), 3);
                return;
            }
        }
    }

    private static final net.minecraft.world.level.block.Block[] PLACER_PROBE = {
            net.minecraft.world.level.block.Blocks.STONE,
            net.minecraft.world.level.block.Blocks.COBBLESTONE,
            net.minecraft.world.level.block.Blocks.DIRT,
            net.minecraft.world.level.block.Blocks.GRASS_BLOCK,
            net.minecraft.world.level.block.Blocks.SAND,
            net.minecraft.world.level.block.Blocks.GRAVEL,
            net.minecraft.world.level.block.Blocks.OAK_PLANKS,
            net.minecraft.world.level.block.Blocks.GLASS,
            net.minecraft.world.level.block.Blocks.BRICKS,
            net.minecraft.world.level.block.Blocks.STONE_BRICKS,
    };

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
     * Cells, withholding outputs, greedy blocks, then monitored containers.
     */
    private static ItemStack networkExtract(SlimefunStorage storage, ServerLevel level,
            Scan scan, ItemStack requested, int amount) {
        if (!scan.usable() || requested.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = extractCells(storage, scan.cells(), requested, amount);
        int remaining = amount - extracted.getCount();
        for (String k : scan.withholding()) {
            if (remaining == 0) break;
            ItemStack stored = nodeSlot(storage, k, OUTPUT);
            if (!ItemStack.isSameItemSameComponents(stored, requested)) continue;
            int moved = Math.min(remaining, stored.getCount());
            stored.shrink(moved);
            writeNodeSlot(storage, k, OUTPUT, stored);
            remaining -= moved;
            extracted = requested.copyWithCount(amount - remaining);
        }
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
                extracted = requested.copyWithCount(moved);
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
                    extracted = requested.copyWithCount(moved);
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
        for (String k : scan.withholding()) accumulate(contents, nodeSlot(storage, k, OUTPUT));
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
            String targetId = SlimefunBlocks.idAt(level, target);
            if (targetId != null && NETWORK_NODES.contains(targetId)) {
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

    static ItemStack nodeSlot(SlimefunStorage storage, String nodeKey, int index) {
        ListTag items = nodeState(storage, nodeKey).getListOrEmpty("items");
        return index < items.size()
                ? Electric.decodeStack(items.getCompoundOrEmpty(index))
                : ItemStack.EMPTY;
    }

    static void writeNodeSlot(SlimefunStorage storage, String nodeKey,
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

    private static void openQuantumWorkbench(Player player, ServerLevel level, SlimefunStorage storage, String key) {
        Set<Integer> slots = new HashSet<>(QW_MATRIX);
        slots.add(QW_OUTPUT);
        SimpleContainer icons = new SimpleContainer(45);
        for (int i = 0; i < 45; i++) icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        for (int slot : slots) icons.setItem(slot, ItemStack.EMPTY);
        icons.setItem(QW_CRAFT, icon(new ItemStack(Items.CRAFTING_TABLE), "Click to entangle"));
        IconLayer layer = new IconLayer(new SlotView(storage, key, 0, 45), icons);
        player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new NodeMenu(MenuType.GENERIC_9x5,
                sync, inv, layer, 45, slots, (slot, button, type, pl) -> {
                    if (slot == QW_CRAFT && "NTW_QUANTUM_WORKBENCH".equals(SlimefunBlocks.idAt(level, parseKey(key))))
                        quantumCraft(storage, key);
                }), SlimefunItems.stack("NTW_QUANTUM_WORKBENCH").getHoverName()));
    }

    /**
     * upstream NetworkQuantumWorkbench.craft: output slot must be empty, inputs
     * match a recipe positionally, one item consumed per non-empty input slot.
     */
    static void quantumCraft(SlimefunStorage storage, String key) {
        if (!nodeSlot(storage, key, QW_OUTPUT).isEmpty()) return;
        List<ItemStack> input = QW_MATRIX.stream().map(i -> nodeSlot(storage, key, i).copyWithCount(1)).toList();
        recipes: for (var recipe : SlimefunRecipes.gridRecipes("QUANTUM_WORKBENCH")) {
            for (int i = 0; i < 9; i++) {
                var ingredient = recipe.grid()[i];
                if (ingredient == null ? !input.get(i).isEmpty() : !ingredient.matches(input.get(i))) continue recipes;
            }
            ItemStack made = recipe.out().stack();
            if (made.isEmpty()) continue;
            for (int idx : QW_MATRIX) {
                ItemStack st = nodeSlot(storage, key, idx);
                if (!st.isEmpty()) {
                    st.shrink(1);
                    writeNodeSlot(storage, key, idx, st);
                }
            }
            writeNodeSlot(storage, key, QW_OUTPUT, made);
            storage.touchMachines();
            return;
        }
    }

    private static void openWorkstation(Player player, ServerLevel level, SlimefunStorage storage,
            String key, String id) {
        boolean encoder = id.equals("NTW_RECIPE_ENCODER");
        boolean matrix = encoder || id.equals("NTW_CRAFTING_GRID");
        Set<Integer> slots = new HashSet<>();
        SimpleContainer icons = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        if (id.equals(TX) || id.equals(RX)) {
            slots.add(BUFFER);
            icons.setItem(24, icon(new ItemStack(Items.PAPER), id.equals(TX) ? "Template →" : "Received →",
                    nodeState(storage, key).getStringOr("receiver", "")));
        } else {
            slots.add(OUTPUT);
            if (matrix) {
                slots.addAll(MATRIX);
                icons.setItem(15, icon(new ItemStack(Items.CRAFTING_TABLE), encoder ? "Encode (20,000 J)" : "Craft"));
            }
            if (encoder || !matrix) {
                slots.add(BLUEPRINT);
                icons.setItem(9, icon(new ItemStack(Items.PAPER), "Blueprint →"));
            }
        }
        for (int slot : slots) icons.setItem(slot, ItemStack.EMPTY);
        IconLayer layer = new IconLayer(new SlotView(storage, key, 0, 27), icons);
        player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new NodeMenu(MenuType.GENERIC_9x3,
                sync, inv, layer, 27, slots, (slot, button, type, pl) -> {
                    if (matrix && slot == 15 && id.equals(SlimefunBlocks.idAt(level, parseKey(key))))
                        craft(storage, level, key, encoder);
                }), SlimefunItems.stack(id).getHoverName()));
    }

    private static ItemStack result(ServerLevel level, List<ItemStack> input) {
        if (input.stream().allMatch(ItemStack::isEmpty)) return ItemStack.EMPTY;
        recipes: for (var recipe : SlimefunRecipes.gridRecipes("ENHANCED_CRAFTING_TABLE")) {
            for (int i = 0; i < 9; i++) {
                var ingredient = recipe.grid()[i];
                if (ingredient == null ? !input.get(i).isEmpty() : !ingredient.matches(input.get(i))) continue recipes;
            }
            String id = recipe.out().sfId();
            if (id != null && (SlimefunData.backpacks.has(id) || SlimefunItems.disabledFor(level.getServer(), id)))
                return ItemStack.EMPTY;
            return recipe.out().stack();
        }
        if (input.stream().anyMatch(s -> SlimefunItems.idOf(s) != null)) return ItemStack.EMPTY;
        CraftingInput grid = CraftingInput.of(3, 3, input);
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(holder -> holder.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    static void craft(SlimefunStorage storage, ServerLevel level, String key, boolean encoder) {
        Scan scan = scanNetwork(storage.blockMap(), dimensionOf(key), parseKey(key));
        if (!scan.usable()) return;
        ItemStack out = nodeSlot(storage, key, OUTPUT);
        ItemStack blank = nodeSlot(storage, key, BLUEPRINT);
        if (encoder && (!out.isEmpty() || power(storage, scan) < 20000
                || !"NTW_CRAFTING_BLUEPRINT".equals(SlimefunItems.idOf(blank)))) return;
        List<ItemStack> input = MATRIX.stream().map(i -> nodeSlot(storage, key, i).copyWithCount(1)).toList();
        ItemStack made = result(level, input);
        if (made.isEmpty()) return;
        if (encoder) {
            ItemStack print = blank.split(1);
            CompoundTag data = print.get(DataComponents.CUSTOM_DATA).copyTag();
            ListTag pattern = new ListTag();
            List<Component> lore = new ArrayList<>();
            lore.add(Component.literal("Makes " + made.getCount() + " × ").append(made.getHoverName()));
            for (int i = 0; i < 9; i++) {
                pattern.add(Electric.encodeStack(input.get(i)));
                if (!input.get(i).isEmpty()) lore.add(Component.literal((i + 1) + ": ").append(input.get(i).getHoverName()));
            }
            data.put("networks_pattern", pattern);
            print.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            print.set(DataComponents.LORE, new ItemLore(lore));
            if (Electric.encodeStack(print).isEmpty()) return;
            writeNodeSlot(storage, key, BLUEPRINT, blank);
            spend(storage, scan, 20000);
            made = print;
        } else if (!out.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(out, made) || out.getCount() + made.getCount() > made.getMaxStackSize()) return;
            made.grow(out.getCount());
        }
        for (int i = 0; i < 9; i++) {
            if (input.get(i).isEmpty()) continue;
            int slot = MATRIX.get(i);
            ItemStack stack = nodeSlot(storage, key, slot);
            stack.shrink(1);
            if (!encoder && stack.isEmpty()) stack = networkExtract(storage, level, scan, input.get(i), 1);
            writeNodeSlot(storage, key, slot, stack);
        }
        writeNodeSlot(storage, key, OUTPUT, made);
    }

    private static void autoCraft(SlimefunStorage storage, ServerLevel level, Scan scan, String key, boolean hold) {
        ItemStack out = nodeSlot(storage, key, OUTPUT);
        if (!hold && !out.isEmpty()) {
            out = networkInsert(storage, level, scan, out);
            writeNodeSlot(storage, key, OUTPUT, out);
        }
        int cost = hold ? 128 : 64;
        if (power(storage, scan) <= cost) return;
        ItemStack print = nodeSlot(storage, key, BLUEPRINT);
        if (!"NTW_CRAFTING_BLUEPRINT".equals(SlimefunItems.idOf(print))) return;
        ListTag pattern = print.get(DataComponents.CUSTOM_DATA).copyTag().getListOrEmpty("networks_pattern");
        if (pattern.size() != 9) return;
        List<ItemStack> input = new ArrayList<>();
        for (int i = 0; i < 9; i++) input.add(Electric.decodeStack(pattern.getCompoundOrEmpty(i)));
        ItemStack made = result(level, input);
        if (made.isEmpty() || (!out.isEmpty() && (!ItemStack.isSameItemSameComponents(made, out)
                || made.getCount() + out.getCount() >= made.getMaxStackSize()))) return;
        // Reserve from a snapshot first, including duplicate ingredients.
        List<ItemStack> available = networkContents(storage, level, scan).stream()
                .map(item -> item.stack().copyWithCount(item.amount())).toList();
        for (ItemStack ingredient : input) {
            if (ingredient.isEmpty()) continue;
            ItemStack match = available.stream().filter(s -> ItemStack.isSameItemSameComponents(s, ingredient))
                    .findFirst().orElse(ItemStack.EMPTY);
            if (match.isEmpty()) return;
            match.shrink(1);
        }
        List<ItemStack> taken = new ArrayList<>();
        for (ItemStack ingredient : input) {
            if (ingredient.isEmpty()) continue;
            ItemStack fetched = networkExtract(storage, level, scan, ingredient, 1);
            if (fetched.isEmpty()) {
                for (ItemStack stack : taken) Block.popResource(level, parseKey(key), networkInsert(storage, level, scan, stack));
                return;
            }
            taken.add(fetched);
        }
        made.grow(nodeSlot(storage, key, OUTPUT).getCount());
        writeNodeSlot(storage, key, OUTPUT, made);
        spend(storage, scan, cost);
    }

    private static void openCell(Player player, SlimefunStorage storage, String key) {
        CellContainer container = new CellContainer(storage, key);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inv, container, 6),
                com.slimefun.fabric.ComputerGui.windowTitle("Network Cell", "industrial", 6)));
    }

    /** NetworkPowerDisplay's upstream status item exposes the current charge in lore. */
    private static void openPowerDisplay(Player player, SlimefunStorage storage, String key) {
        ServerLevel level = levelFor(player.level().getServer(), key);
        BlockPos pos = parseKey(key);
        int charge = 0;
        if (level != null && pos != null) {
            Scan scan = scanNetwork(storage.blockMap(), dimensionOf(key), pos);
            if (scan.usable()) charge = power(storage, scan);
        }
        SimpleContainer icons = new SimpleContainer(9);
        icons.setItem(4, icon(new ItemStack(Items.STAINED_GLASS_PANE.green()), "Status",
                "Current Network Charge: " + charge + "j"));
        player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new NodeMenu(
                MenuType.GENERIC_9x1, sync, inv, icons, 9, Set.of(), null),
                com.slimefun.fabric.ComputerGui.windowTitle("Network Power", "energy", 1)));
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
                com.slimefun.fabric.ComputerGui.windowTitle("Network Importer", "industrial", 1)));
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
                com.slimefun.fabric.ComputerGui.windowTitle("Network Exporter", "industrial", 3)));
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
                com.slimefun.fabric.ComputerGui.windowTitle("Network Purger", "industrial", 3)));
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
                com.slimefun.fabric.ComputerGui.windowTitle("Network Greedy Block", "industrial", 3)));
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
        String id = SlimefunBlocks.idAt(level, parseKey(key));
        Set<Integer> slots = "NTW_PUSHER".equals(id) ? Set.of(25, 34)
                : id.startsWith("NTW_VANILLA_") ? Set.of(BUFFER) : Set.of();
        IconLayer container = new IconLayer(new SlotView(storage, key, 0, 36), new SimpleContainer(36));
        buildMonitorIcons(container.icons(), storage, level, key, buttons);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new NodeMenu(MenuType.GENERIC_9x4, syncId, inv,
                        container, 36, slots, (slotId, button, type, pl) -> {
                    Direction dir = buttons.get(slotId);
                    if (dir != null) {
                        nodeState(storage, key).putString("direction", dir.getSerializedName());
                        storage.touchMachines();
                        buildMonitorIcons(container.icons(), storage, level, key, buttons);
                    }
                }),
                SlimefunItems.stack(id).getHoverName()));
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
        String id = SlimefunBlocks.idAt(level, pos);
        for (int i = 27; i < 36; i++) icons.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        if ("NTW_PUSHER".equals(id) || id.startsWith("NTW_VANILLA_")) {
            icons.setItem(24, icon(new ItemStack(Items.PAPER), "NTW_PUSHER".equals(id) ? "Templates →" : "Buffer →"));
            icons.setItem(25, ItemStack.EMPTY);
            if ("NTW_PUSHER".equals(id)) icons.setItem(34, ItemStack.EMPTY);
        }
        icons.setItem(13, icon(new ItemStack(Items.PAPER),
                "Selected: " + (current == null ? "none"
                        : current.getSerializedName().toUpperCase(Locale.ROOT)),
                "Select the adjacent target."));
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
            ItemStack moving = slot.getItem();
            ItemStack copy = moving.copy();
            if (index < size) {
                if (!functional.contains(index) || !moveItemStackTo(moving, size, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
                // SlotView decodes on every read, so persist the actual remainder.
                slot.setByPlayer(moving.isEmpty() ? ItemStack.EMPTY : moving);
                return copy;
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
