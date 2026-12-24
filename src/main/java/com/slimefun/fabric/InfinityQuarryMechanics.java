package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineMenu;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Upstream-faithful InfinityExpansion quarry runtime. */
public final class InfinityQuarryMechanics implements ModInitializer {

    private record Quarry(int speed, int chance, int energy, List<Item> outputs) {}
    private record Oscillator(Item item, double chance) {}

    private static final int SLIMEFUN_TICK = 10;
    private static final int OUTPUT_INTERVAL = 10;
    private static final int MAX_NETWORK_SIZE = 200;
    private static final Map<String, Quarry> QUARRIES = new LinkedHashMap<>();
    private static final Map<String, Oscillator> OSCILLATORS = Map.of(
            "QUARRY_OSCILLATOR_DIAMOND", new Oscillator(Items.DIAMOND, 0.5),
            "QUARRY_OSCILLATOR_REDSTONE", new Oscillator(Items.REDSTONE, 0.5),
            "QUARRY_OSCILLATOR_LAPIS_LAZULI", new Oscillator(Items.LAPIS_LAZULI, 0.5),
            "QUARRY_OSCILLATOR_QUARTZ", new Oscillator(Items.QUARTZ, 0.5),
            "QUARRY_OSCILLATOR_EMERALD", new Oscillator(Items.EMERALD, 0.5));

    static {
        List<Item> basic = List.of(Items.COAL, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT,
                Items.COPPER_INGOT, Items.COPPER_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI,
                Items.EMERALD, Items.DIAMOND);
        List<Item> advanced = append(basic, Items.QUARTZ, Items.NETHERITE_INGOT,
                Items.NETHERRACK, Items.NETHERRACK);
        List<Item> voidOutputs = append(advanced, Items.COAL);
        List<Item> infinity = append(voidOutputs, Items.COAL);
        QUARRIES.put("BASIC_QUARRY", new Quarry(1, 6, 300, basic));
        QUARRIES.put("ADVANCED_QUARRY", new Quarry(2, 4, 900, advanced));
        QUARRIES.put("VOID_QUARRY", new Quarry(6, 2, 3600, voidOutputs));
        QUARRIES.put("INFINITY_QUARRY", new Quarry(64, 1, 36000, infinity));
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(InfinityQuarryMechanics::onUse);
        ServerTickEvents.END_SERVER_TICK.register(InfinityQuarryMechanics::tick);
    }

    private static InteractionResult onUse(
            net.minecraft.world.entity.player.Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (!QUARRIES.containsKey(id)) {
            return InteractionResult.PASS;
        }
        String key = key(level, hit.getBlockPos());
        String title = SlimefunItems.get(id) == null ? id : SlimefunItems.get(id).name().getString();
        MachineMenu.open(player, key, title);
        return InteractionResult.FAIL;
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % SLIMEFUN_TICK != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        java.util.List<Map.Entry<String, String>> quarryBlocks = new java.util.ArrayList<>();
        for (String qid : QUARRIES.keySet()) {
            for (String key : storage.keysWithId(qid)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                quarryBlocks.add(Map.entry(key, qid));
            }
        }
        for (Map.Entry<String, String> entry : quarryBlocks) {
            Quarry quarry = QUARRIES.get(entry.getValue());
            if (quarry == null || Addons.disabled("infinityexpansion")
                    || SlimefunItems.disabledFor(server, entry.getValue())
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (level == null || !level.hasChunkAt(pos)
                    || !entry.getValue().equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            int phase = (state.getIntOr("infinity_quarry_phase", 0) + 1) % OUTPUT_INTERVAL;
            state.putInt("infinity_quarry_phase", phase);
            storage.touchMachines();
            if (!consumeEnergy(storage, blocks, entry.getKey(), quarry.energy())) {
                continue;
            }
            if (phase == 0) {
                process(level, state, quarry, level.getRandom()::nextInt,
                        level.getRandom().nextDouble());
                storage.touchMachines();
            }
        }
    }

    static ItemStack process(ServerLevel level, CompoundTag state, String quarryId,
            IntUnaryOperator randomInt, double oscillatorRoll) {
        Quarry quarry = QUARRIES.get(quarryId);
        return quarry == null ? ItemStack.EMPTY
                : process(level, state, quarry, randomInt, oscillatorRoll);
    }

    private static ItemStack process(ServerLevel level, CompoundTag state, Quarry quarry,
            IntUnaryOperator randomInt, double oscillatorRoll) {
        ItemStack output;
        if (randomInt.applyAsInt(quarry.chance()) == 0) {
            Oscillator oscillator = oscillator(state);
            if (oscillator != null && oscillatorRoll < oscillator.chance()) {
                output = new ItemStack(oscillator.item(), quarry.speed());
            } else {
                Item item = quarry.outputs().get(randomInt.applyAsInt(quarry.outputs().size()));
                if (level.dimension() != Level.NETHER && isNetherOutput(item)) {
                    item = Items.COBBLESTONE;
                }
                output = new ItemStack(item, quarry.speed());
            }
        } else {
            output = new ItemStack(Items.COBBLESTONE, quarry.speed());
        }
        return push(state, output) ? output : ItemStack.EMPTY;
    }

    private static Oscillator oscillator(CompoundTag state) {
        ListTag in = state.getListOrEmpty("in");
        if (in.isEmpty()) {
            return null;
        }
        return OSCILLATORS.get(SlimefunItems.idOf(Electric.decodeStack(in.getCompoundOrEmpty(0))));
    }

    static boolean push(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                write(out, i, stack);
                state.put("out", out);
                return true;
            }
            if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                current.grow(stack.getCount());
                write(out, i, current);
                state.put("out", out);
                return true;
            }
        }
        return false;
    }

    private static boolean isNetherOutput(Item item) {
        return item == Items.QUARTZ || item == Items.NETHERITE_INGOT || item == Items.NETHERRACK;
    }

    public static boolean consumeEnergy(
            SlimefunStorage storage, Map<String, String> blocks, String start, int amount) {
        List<String> capacitors = networkCapacitors(blocks, start);
        int available = capacitors.stream().mapToInt(storage::charge).sum();
        if (available < amount) {
            return false;
        }
        int remaining = amount;
        for (String capacitor : capacitors) {
            int charge = storage.charge(capacitor);
            int used = Math.min(charge, remaining);
            storage.setCharge(capacitor, charge - used);
            remaining -= used;
            if (remaining == 0) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> cachedCapacitorIds;

    private static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        // capacitor ids are constant for the lifetime of the data — the full-map
        // scan to discover them ran once per query per tick before caching
        Set<String> capacitorIds = cachedCapacitorIds;
        if (capacitorIds == null) {
            capacitorIds = new java.util.HashSet<>();
            for (Map.Entry<String, String> entry : blocks.entrySet()) {
                if (Electric.isElectric(entry.getValue()) && Electric.machine(entry.getValue()) == null
                        && Electric.generator(entry.getValue()) == null
                        && !"ENERGY_REGULATOR".equals(entry.getValue())
                        && !"ENERGY_CONNECTOR".equals(entry.getValue())) {
                    capacitorIds.add(entry.getValue());
                }
            }
            cachedCapacitorIds = capacitorIds;
        }
        ArrayDeque<String> queue = new ArrayDeque<>();
        Set<String> seen = new java.util.HashSet<>();
        List<String> capacitors = new ArrayList<>();
        boolean regulator = false;
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                regulator = true;
            }
            if (capacitorIds.contains(id)) {
                capacitors.add(current);
            }
            for (String next : neighbors(current)) {
                String nextId = blocks.get(next);
                if (nextId != null && (Electric.isElectric(nextId) || QUARRIES.containsKey(nextId)
                        || "MOB_SIMULATION_CHAMBER".equals(nextId)) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return regulator ? capacitors : List.of();
    }

    private static String[] neighbors(String key) {
        String[] parts = key.split(";", 4);
        int x = Integer.parseInt(parts[1]);
        int y = Integer.parseInt(parts[2]);
        int z = Integer.parseInt(parts[3]);
        return new String[] {
                parts[0] + ";" + (x + 1) + ";" + y + ";" + z,
                parts[0] + ";" + (x - 1) + ";" + y + ";" + z,
                parts[0] + ";" + x + ";" + (y + 1) + ";" + z,
                parts[0] + ";" + x + ";" + (y - 1) + ";" + z,
                parts[0] + ";" + x + ";" + y + ";" + (z + 1),
                parts[0] + ";" + x + ";" + y + ";" + (z - 1)};
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        ResourceKey<Level> dimension = ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                Identifier.parse(key.substring(0, key.indexOf(';'))));
        return server.getLevel(dimension);
    }

    private static String key(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static void write(ListTag list, int slot, ItemStack stack) {
        while (list.size() <= slot) {
            list.add(new CompoundTag());
        }
        list.set(slot, Electric.encodeStack(stack));
    }

    private static List<Item> append(List<Item> source, Item... items) {
        List<Item> result = new ArrayList<>(source);
        result.addAll(List.of(items));
        return List.copyOf(result);
    }
}
