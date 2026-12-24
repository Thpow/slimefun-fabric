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
     * Nether = day rate, End = night rate; elsewhere storm, time >= 13000,
     * or sky light at the block above other than 15 selects the night rate.
     */
    public static int solarRate(ServerLevel level, BlockPos pos, String id) {
        int day = solarDayRate(id);
        int night = solarNightRate(id);
        if (level.dimension().equals(Level.NETHER)) {
            return day;
        }
        if (level.dimension().equals(Level.END)) {
            return night;
        }
        long time = level.getOverworldClockTime() % 24000L;
        if (level.isThundering() || level.isRaining() || time >= 13000
                || level.getBrightness(LightLayer.SKY, pos.above()) != 15) {
            return night;
        }
        return day;
    }

    /**
     * Upstream getGeneratedOutput for one generator position. Solar panels
     * generate only while their own buffer is below capacity. The fuel
     * generator consumes fuel on one tick, produces for seconds*2 following
     * Slimefun ticks, and returns the bucket on the completion tick.
     */
    public static int generatedOutput(SlimefunStorage storage, ServerLevel level, String pos, String id) {
        if (!GENERATOR_IDS.contains(id)) {
            return 0;
        }
        if (!GENERATOR.equals(id)) {
            return storage.charge(pos) < generatorCapacity(id) ? solarRate(level, Electric.blockPos(pos), id) : 0;
        }

        CompoundTag state = storage.machineState(pos);
        int production = production(id);
        if (state.getBooleanOr("lx_fuel_finished", false)) {
            Ingredient byproduct = fuelByproduct(state);
            if (byproduct != null) {
                pushOutput(state, byproduct.stack());
            }
            state.remove("lx_fuel_finished");
            state.remove("lx_fuel_byproduct");
            state.putInt("lx_fuel_left", 0);
            storage.touchMachines();
            return 0;
        }

        int fuelLeft = state.getIntOr("lx_fuel_left", 0);
        if (fuelLeft <= 0) {
            Fuel fuel = consumeFuel(state);
            if (fuel == null) {
                return 0;
            }
            fuelLeft = fuel.seconds() * 2;
            state.putInt("lx_fuel_left", fuelLeft);
            if (fuel.byproduct() != null) {
                state.putString("lx_fuel_byproduct", ingredientKey(fuel.byproduct()));
            }
            storage.touchMachines();
            return 0;
        }

        if (generatorCapacity(id) - storage.charge(pos) < production) {
            return 0;
        }
        fuelLeft--;
        state.putInt("lx_fuel_left", fuelLeft);
        if (fuelLeft == 0) {
            state.putBoolean("lx_fuel_finished", true);
        }
        storage.touchMachines();
        return production;
    }

    private static Fuel consumeFuel(CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        List<Fuel> fuels = fuels();
        for (Fuel fuel : fuels) {
            for (int i = 0; i < Math.min(2, inv.size()); i++) {
                ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (stack.isEmpty()) {
                    continue;
                }
                boolean matches = fuel.item() != null
                        ? fuel.item().matches(stack)
                        : fuel.tag() != null && stack.is(fuel.tag());
                if (!matches) {
                    continue;
                }
                int count = fuel.item() != null ? fuel.item().count() : 1;
                stack.shrink(count);
                writeSlot(inv, i, stack);
                state.put("in", inv);
                return fuel;
            }
        }
        return null;
    }

    private static Ingredient fuelByproduct(CompoundTag state) {
        String key = state.getStringOr("lx_fuel_byproduct", "");
        if (!key.isEmpty()) {
            return parseIngredientKey(key);
        }
        return null;
    }

    private static String ingredientKey(Ingredient ingredient) {
        return ingredient.sfId() != null
                ? "sf:" + ingredient.sfId() + ":" + ingredient.count()
                : "item:" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ingredient.item())
                        + ":" + ingredient.count();
    }

    private static Ingredient parseIngredientKey(String key) {
        String[] parts = key.split(":");
        if (parts.length < 3) {
            return null;
        }
        int count;
        try {
            count = Integer.parseInt(parts[parts.length - 1]);
        } catch (NumberFormatException e) {
            return null;
        }
        if ("sf".equals(parts[0])) {
            return Ingredient.sf(parts[1], count);
        }
        String itemId = parts.length == 4 ? parts[1] + ":" + parts[2] : parts[1];
        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId));
        return item == null || item == Items.AIR ? null : Ingredient.of(item, count);
    }

    private static List<Fuel> fuels() {
        if (fuels != null) {
            return fuels;
        }
        List<Fuel> out = new ArrayList<>();
        JsonObject table = SlimefunData.electric.getAsJsonObject("fuels");
        if (table == null || !table.has("LXGenerator")) {
            fuels = List.of();
            return fuels;
        }
        for (JsonElement element : table.getAsJsonArray("LXGenerator")) {
            JsonObject f = element.getAsJsonObject();
            Ingredient item = null;
            TagKey<Item> tag = null;
            if (f.has("tag")) {
                tag = TagKey.create(Registries.ITEM,
                        Identifier.withDefaultNamespace(f.get("tag").getAsString().toLowerCase()));
            } else {
                item = Ingredient.parse(f);
            }
            Ingredient byproduct = f.has("byproduct")
                    ? Ingredient.parse(f.getAsJsonObject("byproduct")) : null;
            if ((item != null || tag != null) && f.has("seconds")) {
                out.add(new Fuel(item, tag, byproduct, f.get("seconds").getAsInt()));
            }
        }
        fuels = List.copyOf(out);
        return fuels;
    }

    /** Test/integrator hook: reloads fuel data after addon tables are refreshed. */
    public static void reloadFuels() {
        fuels = null;
    }

    private static int production(String id) {
        var cfg = Electric.generator(id);
        return cfg == null ? 0 : cfg.production();
    }

    private static int generatorCapacity(String id) {
        var cfg = Electric.generator(id);
        return cfg == null ? 0 : cfg.capacity();
    }

    private static int solarDayRate(String id) {
        var cfg = Electric.generator(id);
        return cfg == null ? 0 : cfg.day();
    }

    private static int solarNightRate(String id) {
        var cfg = Electric.generator(id);
        return cfg == null ? 0 : cfg.night();
    }

    private static int capacitorCapacity(String id) {
        JsonObject caps = SlimefunData.electric.getAsJsonObject("capacitors");
        return caps != null && caps.has(id) ? caps.get(id).getAsInt() : 0;
    }

    static void pushOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack current = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                writeSlot(out, i, stack.copy());
                state.put("out", out);
                return;
            }
            if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                current.grow(stack.getCount());
                writeSlot(out, i, current);
                state.put("out", out);
                return;
            }
        }
    }

    static void writeSlot(ListTag list, int index, ItemStack stack) {
        while (list.size() <= index) {
            list.add(new CompoundTag());
        }
        list.set(index, Electric.encodeStack(stack));
    }

    static ItemStack readSlot(ListTag list, int index) {
        return index < list.size() ? Electric.decodeStack(list.getCompoundOrEmpty(index)) : ItemStack.EMPTY;
    }

    private static String[] neighbors(String key) {
        int separator = key.indexOf(';');
        String dim = key.substring(0, separator);
        String[] p = key.substring(separator + 1).split(";");
        int x = Integer.parseInt(p[0]);
        int y = Integer.parseInt(p[1]);
        int z = Integer.parseInt(p[2]);
        int[][] offsets = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        String[] out = new String[6];
        for (int i = 0; i < 6; i++) {
            out[i] = Electric.posKey(dim, new BlockPos(x + offsets[i][0], y + offsets[i][1], z + offsets[i][2]));
        }
        return out;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        try {
            return server.getLevel(net.minecraft.resources.ResourceKey.create(
                    Registries.DIMENSION, Identifier.parse(dim)));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
