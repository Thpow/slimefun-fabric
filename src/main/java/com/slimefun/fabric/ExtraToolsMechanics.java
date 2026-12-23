package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bounded ExtraTools mechanics port.
 *
 * <p>The Hammer replaces the original block drops for the explicitly mapped
 * vanilla materials. The Cobblestone Generator consumes buffered EnergyNet
 * charge and writes plain cobblestone to output slots 24/25 (the first two
 * slots of the standard electric-machine output inventory) once every two
 * Slimefun ticks. The Pulverizer, Vaporizer, Concrete Factory, Gold
 * Transmuter and Electric Composters use the existing electric-machine
 * recipe path with upstream recipe times.
 *
 * <p>This class must be declared in {@code fabric.mod.json}'s {@code main}
 * entrypoints to activate its callbacks.
 */
public final class ExtraToolsMechanics implements ModInitializer {

    private static final int COBBLESTONE_GENERATOR_COST = 32;
    private static final int COBBLESTONE_GENERATOR_PERIOD = 2;
    private static final int MAX_NETWORK_SIZE = 200;

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.BEFORE.register(ExtraToolsMechanics::onBlockBreak);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                tick(server);
            }
        });
    }

    /**
     * A false return cancels vanilla's break/drop path. Mutate only vanilla
     * blocks, leaving Slimefun's own placed-block cleanup and drops untouched.
     */
    private static boolean onBlockBreak(
            Level level, net.minecraft.world.entity.player.Player player, BlockPos pos,
            BlockState state, net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide()
                || !(level instanceof ServerLevel serverLevel)
                || SlimefunBlocks.idAt(level, pos) != null
                || !Researches.isUnlocked(player, "HAMMER")
                || SlimefunItems.disabledFor(serverLevel.getServer(), "HAMMER")
                || !"HAMMER".equals(SlimefunItems.idOf(player.getMainHandItem()))) {
            return true;
        }

        ItemStack drop = hammerDrop(state);
        if (drop.isEmpty()) {
            return true;
        }

        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        Block.popResource(level, pos, drop);
        if (!player.isCreative()) {
            player.getMainHandItem().hurtAndBreak(
                    1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
        return false;
    }

    /** Exact legacy Hammer mappings; unmapped blocks retain vanilla behavior. */
    private static ItemStack hammerDrop(BlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.STONE
                || block == Blocks.GRANITE
                || block == Blocks.DIORITE
                || block == Blocks.ANDESITE
                || block == Blocks.COBBLESTONE) {
            return new ItemStack(Items.GRAVEL);
        }
        if (block == Blocks.GRAVEL
                || block == Blocks.GRASS_BLOCK
                || block == Blocks.DIRT
                || block == Blocks.COARSE_DIRT
                || block == Blocks.PODZOL) {
            return new ItemStack(Items.SAND);
        }
        if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE) {
            return SlimefunItems.stack("IRON_DUST");
        }
        if (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE) {
            return SlimefunItems.stack("GOLD_DUST");
        }
        if (block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE) {
            return SlimefunItems.stack("COPPER_DUST");
        }
        if (block == Blocks.NETHERRACK) {
            return new ItemStack(Items.SOUL_SAND);
        }
        return ItemStack.EMPTY;
    }

    public static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (String ck : storage.keysWithId("COBBLESTONE_GENERATOR")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, ck)) continue;
            var entry = java.util.Map.entry(ck, "COBBLESTONE_GENERATOR");
            if (Addons.disabled("extratools")
                    || SlimefunItems.disabledFor(server, entry.getValue())
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }

            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.hasChunkAt(pos)
                    || !"COBBLESTONE_GENERATOR".equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }

            List<String> capacitors = networkCapacitors(blocks, entry.getKey());
            if (capacitors.isEmpty()) {
                continue;
            }

            CompoundTag state = storage.machineState(entry.getKey());
            int phase = state.getIntOr("extratools_cobble_phase", 0);
            if (phase == 0 && canPushCobblestone(state)) {
                int availableCharge = 0;
                for (String capacitor : capacitors) {
                    availableCharge += storage.charge(capacitor);
                    if (availableCharge >= COBBLESTONE_GENERATOR_COST) {
                        break;
                    }
                }
                if (availableCharge >= COBBLESTONE_GENERATOR_COST) {
                    int remaining = COBBLESTONE_GENERATOR_COST;
                    for (String capacitor : capacitors) {
                        int charge = storage.charge(capacitor);
                        int used = Math.min(charge, remaining);
                        if (used > 0) {
                            storage.setCharge(capacitor, charge - used);
                            remaining -= used;
                        }
                        if (remaining == 0) {
                            pushCobblestone(state);
                            storage.touchMachines();
                            break;
                        }
                    }
                }
            }
            state.putInt("extratools_cobble_phase", (phase + 1) % COBBLESTONE_GENERATOR_PERIOD);
            storage.touchMachines();
        }
    }

    /**
     * Find capacitors in the generator's current EnergyNet component. Like
     * Electric's network traversal this is six-directional and bounded to 200
     * tracked electrical blocks; a regulator is required for a valid net.
     */
    static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        // perf: never prescan the full tracked-blocks map per generator per tick —
        // lazily classify each node during the BFS instead (hot-loop fix)
        Set<String> capacitors = new HashSet<>();
        Set<String> seen = new HashSet<>();
        Set<String> capacitorIds = capacitorIds();
        ArrayDeque<String> queue = new ArrayDeque<>();
        List<String> result = new ArrayList<>();
        queue.add(start);
        seen.add(start);
        boolean hasRegulator = false;

        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                hasRegulator = true;
            }
            if (capacitorIds.contains(id)) {
                capacitors.add(current);
            }
            for (String neighbor : neighbors(current)) {
                String neighborId = blocks.get(neighbor);
                boolean traversable = neighborId != null
                        && (Electric.isElectric(neighborId) || "COBBLESTONE_GENERATOR".equals(neighborId)
                            || "ENERGY_REGULATOR".equals(neighborId) || capacitorIds.contains(neighborId));
                if (traversable && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }

        if (!hasRegulator || seen.size() > MAX_NETWORK_SIZE) {
            return List.of();
        }
        result.addAll(capacitors);
        return result;
    }

    private static volatile Set<String> capacitorIdsCache;

    private static Set<String> capacitorIds() {
        // perf: static config — cache a plain HashSet copy; gson's LinkedTreeMap-backed
        // keySet is pathologically slow inside per-tick hot loops
        Set<String> cached = capacitorIdsCache;
        if (cached != null) {
            return cached;
        }
        JsonObject electric = SlimefunData.electric;
        if (electric == null || !electric.has("capacitors")) {
            return Set.of();
        }
        cached = Set.copyOf(electric.getAsJsonObject("capacitors").keySet());
        capacitorIdsCache = cached;
        return cached;
    }

    private static String[] neighbors(String key) {
        int separator = key.indexOf(';');
        String dimension = key.substring(0, separator);
        String[] coordinates = key.substring(separator + 1).split(";");
        int x = Integer.parseInt(coordinates[0]);
        int y = Integer.parseInt(coordinates[1]);
        int z = Integer.parseInt(coordinates[2]);
        int[][] offsets = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0},
            {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
        };
        String[] result = new String[offsets.length];
        for (int i = 0; i < offsets.length; i++) {
            result[i] = Electric.posKey(
                    dimension,
                    new BlockPos(x + offsets[i][0], y + offsets[i][1], z + offsets[i][2]));
        }
        return result;
    }

    private static boolean canPushCobblestone(CompoundTag state) {
        ListTag output = state.getListOrEmpty("out");
        ItemStack cobblestone = new ItemStack(Items.COBBLESTONE);
        for (int i = 0; i < 2; i++) {
            ItemStack current = i < output.size()
                    ? Electric.decodeStack(output.getCompoundOrEmpty(i))
                    : ItemStack.EMPTY;
            if (current.isEmpty()
                    || (ItemStack.isSameItemSameComponents(current, cobblestone)
                            && current.getCount() < current.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private static void pushCobblestone(CompoundTag state) {
        ListTag output = state.getListOrEmpty("out");
        ItemStack cobblestone = new ItemStack(Items.COBBLESTONE);
        for (int i = 0; i < 2; i++) {
            ItemStack current = i < output.size()
                    ? Electric.decodeStack(output.getCompoundOrEmpty(i))
                    : ItemStack.EMPTY;
            if (current.isEmpty()) {
                while (output.size() <= i) {
                    output.add(new CompoundTag());
                }
                output.set(i, Electric.encodeStack(cobblestone));
                state.put("out", output);
                return;
            }
            if (ItemStack.isSameItemSameComponents(current, cobblestone)
                    && current.getCount() < current.getMaxStackSize()) {
                current.grow(1);
                output.set(i, Electric.encodeStack(current));
                state.put("out", output);
                return;
            }
        }
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        int separator = key.indexOf(';');
        try {
            var dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.parse(key.substring(0, separator)));
            return server.getLevel(dimension);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
