package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * LiteXpansion generators, ported from dev.j3fftw.litexpansion.machine.generators.
 *
 * <p>The core energy runtime is intentionally data-generic and cannot represent
 * LiteXpansion's dimensional solar rules or generator-side storage. This class
 * therefore runs the small upstream EnergyNet slice for LiteXpansion components:
 * generator output + stored generator charge + capacitor charge is pooled,
 * LiteXpansion machine buffers are charged first, and the remainder is written
 * back across capacitors and then generators (upstream EnergyNet.tick /
 * storeRemainingEnergy ordering).</p>
 *
 * <p>There are no water or wind generators upstream; the complete generator set
 * is ADVANCED/HYBRID/ULTIMATE_SOLAR_PANEL plus the fuel-burning GENERATOR.</p>
 *
 * <p>Wiring needed by the integrator: invoke
 * {@code new LiteXGen().onInitialize()} after {@code Electric.register()}.</p>
 */
public final class LiteXGen implements ModInitializer {

    public static final String ADVANCED = "ADVANCED_SOLAR_PANEL";
    public static final String HYBRID = "HYBRID_SOLAR_PANEL";
    public static final String ULTIMATE = "ULTIMATE_SOLAR_PANEL";
    public static final String GENERATOR = "GENERATOR";

    private static final Set<String> GENERATOR_IDS = Set.of(ADVANCED, HYBRID, ULTIMATE, GENERATOR);
    private static final int MAX_NETWORK_SIZE = 200;

    private record Fuel(Ingredient item, TagKey<Item> tag, Ingredient byproduct, int seconds) {}

    private record Net(List<String> positions, List<String> capacitors, List<String> generators,
            List<String> machines) {}

    private static List<Fuel> fuels;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                tick(server);
            }
        });
    }

    public static boolean isLiteXGenerator(String id) {
        return GENERATOR_IDS.contains(id);
    }

    /** Ticks every valid energy network that contains a LiteXpansion component. */
    public static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        Map<String, String> electric = new HashMap<>();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            if (Electric.isElectric(entry.getValue())) {
                electric.put(entry.getKey(), entry.getValue());
            }
        }
        if (electric.isEmpty()) {
            return;
        }

        Set<String> seen = new HashSet<>();
        for (String start : electric.keySet()) {
            if (!seen.add(start)) {
                continue;
            }
            Net net = walkNet(electric, start, seen);
            boolean liteX = net.generators().stream().anyMatch(p -> isLiteXGenerator(electric.get(p)))
                    || net.machines().stream().anyMatch(p -> LiteXMachines.isLiteXMachine(electric.get(p)));
            if (liteX) {
                tickNet(server, storage, blocks, electric, net);
            }
        }
    }

    private static Net walkNet(Map<String, String> electric, String start, Set<String> seen) {
        List<String> positions = new ArrayList<>();
        List<String> capacitors = new ArrayList<>();
        List<String> generators = new ArrayList<>();
        List<String> machines = new ArrayList<>();
        Set<String> capacitorIds = SlimefunData.electric.getAsJsonObject("capacitors").keySet();
        Deque<String> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty() && positions.size() < MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            positions.add(current);
            String id = electric.get(current);
            if (capacitorIds.contains(id)) {
                capacitors.add(current);
            }
            if (Electric.generator(id) != null) {
                generators.add(current);
            }
            if (LiteXMachines.isLiteXMachine(id)) {
                machines.add(current);
            }
            for (String neighbor : neighbors(current)) {
                if (electric.containsKey(neighbor) && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return new Net(positions, capacitors, generators, machines);
    }

    /**
     * Upstream EnergyNet.tick for the LiteXpansion slice: pool generated and
     * stored energy, fill consumer buffers, then write the rest to capacitors
     * and generators in network order. A regulator is mandatory.
     */
    private static void tickNet(MinecraftServer server, SlimefunStorage storage,
            Map<String, String> blocks, Map<String, String> electric, Net net) {
        boolean regulated = net.positions().stream().anyMatch(p -> "ENERGY_REGULATOR".equals(electric.get(p)));
        if (!regulated) {
            return;
        }

        long remaining = 0;
        for (String gen : net.generators()) {
            String id = electric.get(gen);
            if (!isLiteXGenerator(id)) {
                continue;
            }
            ServerLevel level = levelFor(server, gen);
            if (level != null && level.isLoaded(Electric.blockPos(gen))
                    && id.equals(blocks.get(gen))) {
                remaining += generatedOutput(storage, level, gen, id);
            }
            remaining += storage.charge(gen);
        }
        for (String cap : net.capacitors()) {
            remaining += storage.charge(cap);
        }

        // Consumers are charged to their own internal buffers before excess
        // energy is stored. This is the upstream EnergyNet behavior; machine
        // tickers then consume from those buffers independently.
        for (String machine : net.machines()) {
            String id = electric.get(machine);
            int capacity = LiteXMachines.capacity(id);
            int charge = storage.charge(machine);
            int space = Math.max(0, capacity - charge);
            if (space > 0 && remaining > 0) {
                int fill = (int) Math.min(space, remaining);
                storage.setCharge(machine, charge + fill);
                remaining -= fill;
            }
        }

        for (String cap : net.capacitors()) {
            int capacity = capacitorCapacity(electric.get(cap));
            int stored = (int) Math.min(capacity, remaining);
            storage.setCharge(cap, Math.max(0, stored));
            remaining = Math.max(0, remaining - stored);
        }
        for (String gen : net.generators()) {
            String id = electric.get(gen);
            if (!isLiteXGenerator(id)) {
                continue;
            }
            int capacity = generatorCapacity(id);
            int stored = (int) Math.min(capacity, remaining);
            storage.setCharge(gen, Math.max(0, stored));
            remaining = Math.max(0, remaining - stored);
        }
    }

    /**
     * LiteXpansion AdvancedSolarPanel#getGeneratingAmount exactly:
