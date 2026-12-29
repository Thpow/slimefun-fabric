package com.slimefun.fabric.cargo;

import com.slimefun.fabric.SupremeMobTechMenu;
import com.slimefun.fabric.FluffyMachinesMechanics;
import com.slimefun.fabric.electric.MachineMenu;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.FluffyElectric;
import com.slimefun.fabric.item.Backpacks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Cargo network (Slimefun4 CargoNet port). A CARGO_MANAGER regulates a BFS
 * network discovered through CARGO_NODE connectors (up to six blocks along axes, like
 * the upstream {@code Network#discoverNeighbors}); CARGO_NODE_INPUT /
 * CARGO_NODE_OUTPUT(+ADVANCED) are termini. Each input node's attached
 * container is polled every CARGO_TICK ticks and one stack is routed to
 * same-channel output nodes honoring whitelist/blacklist filters and
 * round-robin distribution.
 */
public final class CargoNet {

    private static final int RANGE = 5;
    private static final int CARGO_TICK = 10; // cargo-ticker-delay 0 -> every Slimefun tick
    private static int tickCounter = 0;
    private static SlimefunStorage cachedTopologyStorage;
    private static long cachedTopologyVersion = -1;
    private static final Map<String, Set<String>> TOPOLOGY_CACHE = new HashMap<>();

    private enum GeneratorCargo {
        NONE(0), FUEL(2), RTG(9), INFINITY(0);

        final int outputSlots;

        GeneratorCargo(int outputSlots) {
            this.outputSlots = outputSlots;
        }

        static GeneratorCargo forGenerator(Electric.GenCfg generator) {
            return switch (generator.kind()) {
                case "BioGenerator", "CoalGenerator", "CombustionGenerator", "LavaGenerator",
                        "MagnesiumGenerator", "ChippingGenerator", "CulinaryGenerator", "StardustReactor",
                        "ElementalReactor", "QuirpScatterer" -> FUEL;
                case "RTG1", "RTG2" -> RTG;
                case "InfinityReactor" -> INFINITY;
                default -> NONE;
            };
        }

        ItemStack insert(CompoundTag state, String id, ItemStack stack) {
            return switch (this) {
                case FUEL, RTG -> Electric.insertIntoMachine(state, stack, MachineMenu.inputSlotsFor(id));
                case INFINITY -> switch (Objects.toString(SlimefunItems.idOf(stack), "")) {
                    case "INFINITE_INGOT" -> insertInfinityFuel(state, stack, 0, "INFINITE_INGOT", "VOID_INGOT");
                    case "VOID_INGOT" -> insertInfinityFuel(state, stack, 1, "VOID_INGOT", "INFINITE_INGOT");
                    default -> stack;
                };
                case NONE -> stack;
            };
        }

        private static ItemStack insertInfinityFuel(CompoundTag state, ItemStack stack, int preferredSlot,
                String fuelId, String otherFuelId) {
            var inputs = state.getListOrEmpty("in");
            int otherSlot = 1 - preferredSlot;
            ItemStack preferred = Electric.decodeStack(inputs.getCompoundOrEmpty(preferredSlot));
            ItemStack other = Electric.decodeStack(inputs.getCompoundOrEmpty(otherSlot));
            String preferredId = SlimefunItems.idOf(preferred);
            if (fuelId.equals(preferredId)) {
                return Electric.insertIntoMachineSlot(state, stack, preferredSlot);
            }
            if (fuelId.equals(SlimefunItems.idOf(other))) {
                return Electric.insertIntoMachineSlot(state, stack, otherSlot);
            }
            if (preferred.isEmpty()) {
                return Electric.insertIntoMachineSlot(state, stack, preferredSlot);
            }
            if (otherFuelId.equals(preferredId) && other.isEmpty()) {
                return Electric.insertIntoMachineSlot(state, stack, otherSlot);
            }
            return stack;
        }
    }

    private CargoNet() {}

    public static void register() {
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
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
            for (String key : storage.keysWithId("CARGO_MANAGER")) {
                // upstream parity: cargo tickers are chunk-bound — a manager in an
                // unloaded chunk pauses its network instead of ticking 24/7.
                net.minecraft.server.level.ServerLevel lvl = null;
                for (net.minecraft.server.level.ServerLevel l : server.getAllLevels()) {
                    if (l.dimension().identifier().toString().equals(dimOf(key))) {
                        lvl = l;
                        break;
                    }
                }
                if (lvl == null || !lvl.isLoaded(parsePos(key))) {
                    continue;
                }
                if (!com.slimefun.fabric.SlimefunCommands.tickSkipped(key)) {
                    tickManager(storage, server, key);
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

    /** BFS from the manager; connectors and regulators propagate, termini don't.
     *  Network shape depends only on placed/broken blocks, so the result is cached
     *  at the storage block-version instead of being rebuilt for every manager on
     *  every cargo tick. */
    private static Set<String> discover(SlimefunStorage storage, String managerKey) {
        if (cachedTopologyStorage != storage || cachedTopologyVersion != storage.blockVersion()) {
            TOPOLOGY_CACHE.clear();
            cachedTopologyStorage = storage;
            cachedTopologyVersion = storage.blockVersion();
        }
        return TOPOLOGY_CACHE.computeIfAbsent(managerKey, key -> discoverUncached(storage, key));
    }

    private static Set<String> discoverUncached(SlimefunStorage storage, String managerKey) {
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
        return Set.copyOf(seen);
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

    /** Basic outputs have no filter. Missing mode (legacy nodes) defaults to deny-list. */
    private static boolean passesFilter(SlimefunStorage storage, String nodeKey, ItemStack stack) {
        if ("CARGO_NODE_OUTPUT".equals(storage.blockMap().get(nodeKey))) return true;
        CompoundTag state = nodeState(storage, nodeKey);
        ListTag filter = state.getListOrEmpty("filter");
        boolean checkLore = state.getBooleanOr("filter_lore", false);
        boolean whitelist = "whitelist".equals(state.getStringOr("filter_type", "blacklist"));
        boolean match = false;
        for (Tag t : filter) {
            ItemStack f = Electric.decodeStack(t.asCompound().orElse(new CompoundTag()));
            if (!f.isEmpty() && matchesFilterItem(f, stack, checkLore)) {
                match = true;
                break;
            }
        }
        return whitelist == match;
    }

    private static boolean matchesFilterItem(ItemStack filter, ItemStack stack, boolean checkLore) {
        if (!ItemStack.isSameItem(filter, stack)) {
            return false;
        }
        String filterId = SlimefunItems.idOf(filter);
        String stackId = SlimefunItems.idOf(stack);
        if (filterId != null || stackId != null) {
            return Objects.equals(filterId, stackId)
                    && (Backpacks.sizeOf(filterId) == null || loreMatches(filter, stack));
        }
        return filter.getComponentsPatch().isEmpty() == stack.getComponentsPatch().isEmpty()
                && Objects.equals(filter.get(DataComponents.CUSTOM_NAME), stack.get(DataComponents.CUSTOM_NAME))
                && (!checkLore || loreMatches(filter, stack))
                && Objects.equals(filter.get(DataComponents.CUSTOM_MODEL_DATA),
                        stack.get(DataComponents.CUSTOM_MODEL_DATA))
                && Objects.equals(filter.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion(),
                        stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion());
    }

    private static boolean loreMatches(ItemStack first, ItemStack second) {
        var a = first.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
        var b = second.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
        return a.isEmpty() == b.isEmpty()
                && a.stream().filter(line -> !isSoulboundLine(line)).toList()
                        .equals(b.stream().filter(line -> !isSoulboundLine(line)).toList());
    }

    private static boolean isSoulboundLine(Component line) {
        return line.getString().equals("Soulbound") && TextColor.GRAY.equals(line.getStyle().getColor());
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
        // networks in unloaded chunks must not tick: scanning them forces
        // synchronous chunk loads which stall the server thread (upstream only
        // ever sees loaded blocks because block storage populates on chunk load).
        if (!level.hasChunkAt(parsePos(managerKey))) {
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
        if (storage.machineState("cargo:" + managerKey).getBooleanOr("visualizer", false)) {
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
        if (!level.hasChunkAt(inPos)) {
            return;
        }
        BlockPos attachedPos = attached(level, inPos);
        if (attachedPos == null || !level.hasChunkAt(attachedPos)) {
            return;
        }
        // A CrafterSmartPort exposes its OUTPUT side (slots 36-47) to withdrawals.
        String attachedMachineId = SlimefunBlocks.idAt(level, attachedPos);
        boolean srcIsPort = "CRAFTER_SMART_PORT".equals(attachedMachineId);
        // upstream cargo reads machine output slots as withdrawal sources — the
        // machine<>cargo loop is the factory automation backbone (ore doubling).
        var sourceGenerator = Electric.generator(attachedMachineId);
        int generatorOutputs = sourceGenerator == null ? 0 : GeneratorCargo.forGenerator(sourceGenerator).outputSlots;
        if (sourceGenerator != null && generatorOutputs == 0) {
            return;
        }
        boolean srcIsBarrel = FluffyMachinesMechanics.isBarrel(attachedMachineId)
                && Electric.physicallyPresent(level, attachedPos, attachedMachineId);
        boolean srcIsMachine = srcIsBarrel || generatorOutputs > 0 || Electric.machine(attachedMachineId) != null
                || attachedMachineId != null && FluffyElectric.owns(attachedMachineId)
                || com.slimefun.fabric.horizons.Megastructures.OUTPUT_BUS.equals(attachedMachineId);
        String machineKey = level.dimension().identifier().toString() + ";" + attachedPos.getX()
                + ";" + attachedPos.getY() + ";" + attachedPos.getZ();
        Container src = srcIsMachine ? null : containerAt(storage, level, attachedPos);
        if (src == null && !srcIsMachine) {
            return;
        }
        // Withdraw the first filter-passing stack.
        int srcSlot = -1;
        ItemStack moving = ItemStack.EMPTY;
        CompoundTag machineState = null;
        var sourceKind = SupremeMobTechMenu.kindOf(attachedMachineId);
        if (srcIsMachine) {
            machineState = storage.machineState(machineKey);
            var outList = machineState.getListOrEmpty("out");
            int limit = srcIsBarrel ? FluffyMachinesMechanics.BARREL_BUFFER_SIZE
                    : generatorOutputs > 0 ? Math.min(outList.size(), generatorOutputs)
                    : sourceKind == null ? outList.size()
                    : Math.min(outList.size(), MachineMenu.outputSlotsFor(attachedMachineId));
            for (int i = 0; i < limit; i++) {
                ItemStack s = Electric.decodeStack(outList.getCompoundOrEmpty(i));
                if (!s.isEmpty() && passesFilter(storage, inputKey, s)) {
                    srcSlot = i;
                    moving = s.copy();
                    Electric.writeSlot(outList, i, ItemStack.EMPTY);
                    machineState.put("out", outList);
                    storage.touchMachines();
                    break;
                }
            }
        } else {
            int srcFrom = srcIsPort ? 36 : src instanceof AbstractFurnaceBlockEntity ? 2 : 0;
            int srcTo = src instanceof AbstractFurnaceBlockEntity || src instanceof BrewingStandBlockEntity
                    ? 3 : src.getContainerSize();
            for (int i = srcFrom; i < srcTo; i++) {
                ItemStack s = src.getItem(i);
                if (!s.isEmpty() && passesFilter(storage, inputKey, s)) {
                    srcSlot = i;
                    moving = s.copy();
                    break;
                }
            }
        }
        if (moving.isEmpty()) {
            return;
        }
        // SF4 CargoUtils.withdraw removes the stack up front; leftovers are
        // re-inserted (or dropped) at the end of the route.
        if (src != null) {
            src.setItem(srcSlot, ItemStack.EMPTY);
        }

        CompoundTag state = nodeState(storage, inputKey);
        boolean roundRobin = state.getBooleanOr("round_robin", false);
        boolean smartFill = state.getBooleanOr("smart_fill", false);

        int count = destinations.size();
        int start = roundRobin ? Math.floorMod(state.getIntOr("rr_index", 0), count) : 0;
        for (int i = 0; i < count; i++) {
            int index = (start + i) % count;
            String out = destinations.get(index);
            if (!passesFilter(storage, out, moving)) {
                continue;
            }
            BlockPos outputNode = parsePos(out);
            if (!level.hasChunkAt(outputNode)) {
                continue;
            }
            BlockPos outPos = attached(level, outputNode);
            if (outPos == null || !level.hasChunkAt(outPos)) {
                continue;
            }
            String attachedId = SlimefunBlocks.idAt(level, outPos);
            var generator = Electric.generator(attachedId);
            if ("CRAFTER_SMART_PORT".equals(attachedId)) {
                // Smart port input side: slots 0-35 with the per-item amount limit.
                Container port = containerAt(storage, level, outPos);
                if (port != null) {
                    moving = insertPort(storage, level, outPos, port, moving);
                }
            } else if (com.slimefun.fabric.horizons.Megastructures.INPUT_BUS.equals(attachedId)) {
                String key = Electric.posKey(level.dimension().identifier().toString(), outPos);
                moving = Electric.insertIntoMachineList(storage.machineState(key), "in", moving,
                        MachineMenu.inputSlotsFor(attachedId));
                storage.touchMachines();
            } else if (generator != null) {
                GeneratorCargo cargo = GeneratorCargo.forGenerator(generator);
                if (cargo != GeneratorCargo.NONE) {
                    String key = Electric.posKey(level.dimension().identifier().toString(), outPos);
                    moving = cargo.insert(storage.machineState(key), attachedId, moving);
                    storage.touchMachines();
                }
            } else if (FluffyMachinesMechanics.isBarrel(attachedId)
                    && Electric.physicallyPresent(level, outPos, attachedId)) {
                String key = Electric.posKey(level.dimension().identifier().toString(), outPos);
                moving = Electric.insertIntoMachine(storage.machineState(key), moving,
                        FluffyMachinesMechanics.BARREL_BUFFER_SIZE);
                storage.touchMachines();
            } else if (Electric.machine(attachedId) != null
                    || attachedId != null && FluffyElectric.owns(attachedId)) {
                // upstream cargo inserts into machine input slots directly
                String mkey = level.dimension().identifier().toString() + ";" + outPos.getX()
                        + ";" + outPos.getY() + ";" + outPos.getZ();
                CompoundTag ms = storage.machineState(mkey);
                var kind = SupremeMobTechMenu.kindOf(attachedId);
                ItemStack routed = FluffyElectric.insert(attachedId, ms, moving);
                moving = routed != null ? routed
                        : kind == null ? Electric.insertIntoMachine(ms, moving, MachineMenu.inputSlotsFor(attachedId))
                        : SupremeMobTechMenu.insertInput(ms, kind, moving);
                storage.touchMachines();
            } else if (level.getBlockEntity(outPos) instanceof Container dst) {
                moving = insert(dst, moving, smartFill);
            }
            if (moving.isEmpty()) {
                if (roundRobin) {
                    state.putInt("rr_index", (index + 1) % count);
                    storage.touchMachines();
                }
                break;
            }
        }

        // Whatever is left goes back into the source container (SF4 insertItem);
        // anything that still won't fit drops on the ground above the input
        // target (ItemSpawnReason.CARGO_OVERFLOW, delete-excess-items=false).
        if (!moving.isEmpty()) {
            ItemStack back = ItemStack.EMPTY;
            if (machineState != null) {
                var outList = machineState.getListOrEmpty("out");
                if (Electric.decodeStack(outList.getCompoundOrEmpty(srcSlot)).isEmpty()) {
                    Electric.writeSlot(outList, srcSlot, moving);
                    machineState.put("out", outList);
                } else {
                    int limit = srcIsBarrel ? FluffyMachinesMechanics.BARREL_BUFFER_SIZE
                            : generatorOutputs > 0 ? generatorOutputs : MachineMenu.outputSlotsFor(attachedMachineId);
                    if (!srcIsBarrel && generatorOutputs == 0 && sourceKind == null
                            && !com.slimefun.fabric.addons.GeneticChickengineering.ownsMachine(attachedMachineId)) {
                        limit = Math.max(6, limit);
                    }
                    back = Electric.insertIntoMachineList(machineState, "out", moving, limit);
                }
                storage.touchMachines();
            } else if (src.getItem(srcSlot).isEmpty()) {
                src.setItem(srcSlot, moving);
            } else {
                back = addAnywhere(src, moving, srcIsPort ? 36 : 0);
            }
            if (!back.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, attachedPos.above(), back);
            }
        }
        if (src != null) {
            src.setChanged();
        }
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
        if ("CRAFTER_SMART_PORT".equals(SlimefunBlocks.idAt(level, pos))) {
            String key = level.dimension().identifier().toString() + ";" + pos.getX()
                    + ";" + pos.getY() + ";" + pos.getZ();
            return new com.slimefun.fabric.electric.AutoCrafters.PortContainer(storage, key);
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

    private static int[] inputSlotRange(Container dst, ItemStack stack) {
        if (dst instanceof AbstractFurnaceBlockEntity) {
            if (stack.has(DataComponents.COOKING_FUEL)) {
                return new int[] {stack.is(ItemTags.LOGS) ? 0 : 1, 2};
            }
            return new int[] {0, 1};
        } else if (dst instanceof BrewingStandBlockEntity) {
            if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
                return new int[] {0, 3};
            }
            return stack.is(Items.BLAZE_POWDER) ? new int[] {4, 5} : new int[] {3, 4};
        }
        return new int[] {0, dst.getContainerSize()};
    }

    private static ItemStack insert(Container dst, ItemStack stack, boolean smartFill) {
        if (dst instanceof ShulkerBoxBlockEntity && stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof ShulkerBoxBlock) {
            return stack;
        }
        int[] range = inputSlotRange(dst, stack);
        for (int i = range[0]; i < range[1]; i++) {
            ItemStack cur = dst.getItem(i);
            if (cur.isEmpty()) {
                dst.setItem(i, stack.copy());
                dst.setChanged();
                return ItemStack.EMPTY;
            }
            if (!ItemStack.isSameItemSameComponents(cur, stack)) {
                continue;
            }
            int room = cur.getMaxStackSize() - cur.getCount();
            if (room > 0) {
                int moved = Math.min(room, stack.getCount());
                dst.setItem(i, cur.copyWithCount(cur.getCount() + moved));
                dst.setChanged();
                return stack.copyWithCount(stack.getCount() - moved);
            }
            if (smartFill) {
                break;
            }
        }
        return stack;
    }

    private static ItemStack addAnywhere(Container dst, ItemStack stack, int firstSlot) {
        ItemStack s = stack.copy();
        for (int i = firstSlot; i < dst.getContainerSize() && !s.isEmpty(); i++) {
            ItemStack cur = dst.getItem(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, s)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(s.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                s.shrink(move);
                dst.setItem(i, cur);
            }
        }
        for (int i = firstSlot; i < dst.getContainerSize() && !s.isEmpty(); i++) {
            if (dst.getItem(i).isEmpty()) {
                dst.setItem(i, s.copy());
                s.setCount(0);
            }
        }
        dst.setChanged();
        return s;
    }
}
