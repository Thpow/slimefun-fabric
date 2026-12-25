package com.slimefun.fabric.electric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

/**
 * Slimefun's EnergyNet: slimefun-id'd placed blocks adjacent to each other
 * form networks around an {@code ENERGY_REGULATOR}. Capacitors pool charge,
 * generators produce, {@link AContainer}-style machines consume while a
 * recipe is running. Data comes from {@code electric.json} (extracted from
 * the Slimefun4 sources) plus the {@code PostSetup} recipe copies.
 */
public final class Electric {

    public static final int TICK_INTERVAL = 10; // one "Slimefun tick" = 0.5s

    public record MachineCfg(int capacity, int energy, int speed, String cls) {}

    public record GenCfg(int production, int capacity, String kind, int day, int night) {}

    public record MRecipe(int seconds, List<Ingredient> in, List<Ingredient> out) {}

    public record Fuel(Ingredient item, TagKey<net.minecraft.world.item.Item> tag, Ingredient byproduct,
            int seconds) {}

    private static final Map<String, MachineCfg> MACHINES = new HashMap<>();
    private static final Map<String, GenCfg> GENERATORS = new HashMap<>();
    private static final Map<String, Integer> CAPACITORS = new HashMap<>();
    private static final Map<String, List<MRecipe>> CLASS_RECIPES = new HashMap<>();
    private static final Map<String, List<Fuel>> CLASS_FUELS = new HashMap<>();
    private static final Map<String, String> CLASSES = new HashMap<>();
    private static final Map<String, List<MRecipe>> TYPE_RECIPES = new HashMap<>();

    private static final Set<String> COMPONENTS = Set.of("ENERGY_REGULATOR", "ENERGY_CONNECTOR");

    public static void init() {
        JsonObject e = SlimefunData.electric;
        for (var en : e.getAsJsonObject("machineConfig").entrySet()) {
            JsonObject c = en.getValue().getAsJsonObject();
            int capacity = c.get("capacity").getAsInt();
            if ("GPSTransmitter".equals(c.get("class").getAsString()) && capacity == 0) {
                // SF4 GPSTransmitter: capacity 4 << (2*tier) — 16/64/256/1024. The
                // data table carries 0, which would leave transmitters permanently
                // unpowered because no charge can ever buffer.
                String tail = en.getKey().substring("GPS_TRANSMITTER".length());
                int tier = tail.isEmpty() ? 1 : Integer.parseInt(tail.substring(1));
                capacity = 4 << (2 * tier);
            }
            MACHINES.put(en.getKey(), new MachineCfg(
                    capacity,
                    c.get("energy").getAsInt(),
                    c.get("speed").getAsInt(),
                    c.get("class").getAsString()));
            CLASSES.put(en.getKey(), c.get("class").getAsString());
        }
        for (var en : e.getAsJsonObject("generators").entrySet()) {
            JsonObject g = en.getValue().getAsJsonObject();
            GENERATORS.put(en.getKey(), new GenCfg(
                    g.has("production") ? g.get("production").getAsInt() : 0,
                    g.get("capacity").getAsInt(),
                    g.get("kind").getAsString(),
                    g.has("day") ? g.get("day").getAsInt() : 0,
                    g.has("night") ? g.get("night").getAsInt() : 0));
        }
        for (var en : e.getAsJsonObject("capacitors").entrySet()) {
            CAPACITORS.put(en.getKey(), en.getValue().getAsInt());
        }
        for (var en : e.getAsJsonObject("machineRecipes").entrySet()) {
            List<MRecipe> list = new ArrayList<>();
            for (JsonElement el : en.getValue().getAsJsonArray()) {
                JsonObject r = el.getAsJsonObject();
                List<Ingredient> ins = ingredients(r.getAsJsonArray("in"));
                List<Ingredient> outs = ingredients(r.getAsJsonArray("out"));
                if (!ins.isEmpty() && !outs.isEmpty()) {
                    list.add(new MRecipe(r.get("seconds").getAsInt(), ins, outs));
                }
            }
            CLASS_RECIPES.put(en.getKey(), list);
        }
        for (var en : e.getAsJsonObject("fuels").entrySet()) {
            List<Fuel> list = new ArrayList<>();
            for (JsonElement el : en.getValue().getAsJsonArray()) {
                JsonObject f = el.getAsJsonObject();
                Ingredient item = null;
                TagKey<net.minecraft.world.item.Item> tag = null;
                if (f.has("tag")) {
                    tag = TagKey.create(
                            net.minecraft.core.registries.Registries.ITEM,
                            Identifier.withDefaultNamespace(f.get("tag").getAsString().toLowerCase()));
                } else {
                    item = Ingredient.parse(f);
                }
                Ingredient byproduct = f.has("byproduct") ? Ingredient.parse(f.getAsJsonObject("byproduct")) : null;
                if (item != null || tag != null) {
                    list.add(new Fuel(item, tag, byproduct, f.get("seconds").getAsInt()));
                }
            }
            CLASS_FUELS.put(en.getKey(), list);
        }

        // RecipeType-typed recipes (FREEZER, REFINERY, ...) are also machine recipes.
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject r = el.getAsJsonObject();
            String type = r.get("type").getAsString();
            if (!MACHINES.containsKey(type)) {
                continue;
            }
            List<Ingredient> ins = new ArrayList<>();
            for (JsonElement s : r.getAsJsonArray("grid")) {
                if (!s.isJsonNull()) {
                    Ingredient in = Ingredient.parse(s.getAsJsonObject());
                    if (in != null) {
                        ins.add(in);
                    }
                }
            }
            Ingredient out = r.get("out").isJsonPrimitive()
                    ? Ingredient.sf(r.get("out").getAsString(),
                            r.has("outCount") ? r.get("outCount").getAsInt() : 1)
                    : Ingredient.parse(r.getAsJsonObject("out"));
            if (!ins.isEmpty()) {
                TYPE_RECIPES.computeIfAbsent(type, k -> new ArrayList<>())
                        .add(new MRecipe(4, ins, List.of(out)));
            }
        }

        // PostSetup: multiblock recipes feed electric machines.
        List<MRecipe> grinder = new ArrayList<>();
        for (String type : List.of("GRIND_STONE", "ORE_CRUSHER")) {
            for (SlimefunRecipes.SingleRecipe r : SlimefunRecipes.singleRecipes(type)) {
                grinder.add(new MRecipe(4, List.of(r.in()), List.of(r.out())));
            }
        }
        CLASS_RECIPES.computeIfAbsent("ElectricOreGrinder", k -> new ArrayList<>()).addAll(grinder);

        List<MRecipe> factory = new ArrayList<>();
        List<MRecipe> pulverizer = new ArrayList<>();
        List<MRecipe> smeltery = new ArrayList<>();
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.gridRecipes("SMELTERY")) {
            List<Ingredient> ins = new ArrayList<>();
            for (Ingredient i : r.grid()) {
                if (i != null) {
                    ins.add(i);
                }
            }
            if (ins.size() == 1 && ins.get(0).sfId() != null && ins.get(0).sfId().endsWith("_DUST")) {
                factory.add(new MRecipe(8, ins, List.of(r.out())));
                pulverizer.add(new MRecipe(3, List.of(r.out()), ins));
            } else {
                smeltery.add(new MRecipe(12, ins, List.of(r.out())));
            }
        }
        CLASS_RECIPES.computeIfAbsent("ElectricIngotFactory", k -> new ArrayList<>()).addAll(factory);
        CLASS_RECIPES.computeIfAbsent("ElectricIngotPulverizer", k -> new ArrayList<>()).addAll(pulverizer);
        CLASS_RECIPES.computeIfAbsent("ElectricSmeltery", k -> new ArrayList<>()).addAll(smeltery);
        // MakeshiftSmeltery also gets the dust->ingot subset (PostSetup).
        for (MRecipe r : factory) {
            SlimefunRecipes.singleRecipesMutable("MAKESHIFT_SMELTERY")
                    .add(new SlimefunRecipes.SingleRecipe("MAKESHIFT_SMELTERY", r.in().get(0), r.out().get(0)));
        }
    }

    private static List<Ingredient> ingredients(com.google.gson.JsonArray arr) {
        List<Ingredient> out = new ArrayList<>();
        for (JsonElement el : arr) {
            Ingredient i = Ingredient.parse(el.getAsJsonObject());
            if (i != null) {
                out.add(i);
            }
        }
        return out;
    }

    public static boolean isElectric(String sfId) {
        return sfId != null
                && (MACHINES.containsKey(sfId)
                        || GENERATORS.containsKey(sfId)
                        || CAPACITORS.containsKey(sfId)
                        || COMPONENTS.contains(sfId));
    }

    public static MachineCfg machine(String sfId) {
        return MACHINES.get(sfId);
    }

    public static String classOf(String sfId) {
        return CLASSES.getOrDefault(sfId, "");
    }

    public static GenCfg generator(String sfId) {
        return GENERATORS.get(sfId);
    }

    /** All recipes this machine can run (class defaults + RecipeType recipes).
     *  Recipe types are registered once per machine family in SF4, so tiered
     *  variants (FREEZER_2, HEATED_PRESSURE_CHAMBER_2, ...) share the base id's
     *  type recipes in addition to the class recipe table. */
    public static List<MRecipe> recipesFor(String sfId) {
        List<MRecipe> out = new ArrayList<>(CLASS_RECIPES.getOrDefault(CLASSES.get(sfId), List.of()));
        List<MRecipe> typed = TYPE_RECIPES.get(sfId);
        if (typed == null) {
            typed = TYPE_RECIPES.getOrDefault(sfId.replaceAll("_\\d+$", ""), List.of());
        }
        out.addAll(typed);
        return out;
    }

    public static List<Fuel> fuelsFor(String sfId) {
        GenCfg g = GENERATORS.get(sfId);
        return g == null ? List.of() : CLASS_FUELS.getOrDefault(g.kind(), List.of());
    }

    /** Right-click a machine/generator -> open its inventory GUI; track breaks. */
    public static void register() {
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            String id = com.slimefun.fabric.SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id != null && (MACHINES.containsKey(id) || GENERATORS.containsKey(id) || CAPACITORS.containsKey(id))) {
                String key = posKey(dimKey(level), hit.getBlockPos());
                var def = SlimefunItems.get(id);
                String title = def != null ? def.name().getString() : id;
                if (id.equals("IRON_GOLEM_ASSEMBLER") || id.equals("WITHER_ASSEMBLER")) {
                    AutoCrafters.openAssemblerMenu(player, key, title);
                } else {
                    MachineMenu.open(player, key, title);
                }
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
            if (!level.isClientSide()) {
                String key = posKey(dimKey(level), pos);
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                dropStateItems(level, pos, st.machineState(key));
                if (level instanceof ServerLevel sl) {
                    com.slimefun.fabric.Holograms.clear(sl, st.machineState(key));
                }
                st.clearMachineState(key);
                st.clearCharge(key);
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % TICK_INTERVAL == 0) {
                tick(server);
            }
        });
    }

    private static String dimKey(net.minecraft.world.level.Level level) {
        return level.dimension().identifier().toString();
    }

    // ---------------- ticking ----------------

    private record Net(List<String> positions, List<String> capacitors, List<String> generators,
            List<String> consumers) {}

    private static volatile net.minecraft.core.RegistryAccess registryAccess;

    public static void captureRegistries(net.minecraft.core.RegistryAccess access) {
        if (registryAccess == null) {
            registryAccess = access;
        }
    }

    private static com.mojang.serialization.DynamicOps<Tag> itemOps() {
        net.minecraft.core.RegistryAccess access = registryAccess;
        return access != null
                ? net.minecraft.resources.RegistryOps.create(NbtOps.INSTANCE, access)
                : NbtOps.INSTANCE;
    }

    public static void tick(MinecraftServer server) {
        captureRegistries(server.registryAccess());
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();

        Map<String, String> electric = new HashMap<>();
        for (var en : blocks.entrySet()) {
            if (isElectric(en.getValue())) {
                electric.put(en.getKey(), en.getValue());
            }
        }
        if (electric.isEmpty()) {
            return;
        }

        // SF4 Network.discoverNeighbors: networks are rooted at regulators and
        // discovered by scanning distances 1..RANGE+1 (energy RANGE=6) along all six
        // axes. Regulators, connectors, and capacitors propagate; generators and
        // machines are termini that join the network but do not extend it.
        Map<String, Set<String>> byDim = new HashMap<>();
        for (String key : electric.keySet()) {
            byDim.computeIfAbsent(key.substring(0, key.indexOf(';')), k -> new HashSet<>()).add(key);
        }

        List<Net> nets = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (var dimEntry : byDim.entrySet()) {
            List<String> regulators = dimEntry.getValue().stream()
                    .filter(k -> "ENERGY_REGULATOR".equals(electric.get(k)))
                    .sorted().toList();
            for (String start : regulators) {
                if (seen.contains(start)) {
                    continue;
                }
                seen.add(start);
                List<String> net = new ArrayList<>();
                Deque<String> queue = new ArrayDeque<>(List.of(start));
                while (!queue.isEmpty()) {
                    if (net.size() >= 200) {
                        break; // networks.max-size
                    }
                    String cur = queue.poll();
                    net.add(cur);
                    String id = electric.get(cur);
                    boolean propagates = "ENERGY_REGULATOR".equals(id)
                            || "ENERGY_CONNECTOR".equals(id)
                            || CAPACITORS.containsKey(id);
                    if (!propagates) {
                        continue; // terminus: joins the network but does not extend it
                    }
                    for (String scanned : scanAxes(cur)) {
                        if (electric.containsKey(scanned) && seen.add(scanned)) {
                            queue.add(scanned);
                        }
                    }
                }
                List<String> caps = new ArrayList<>(), gens = new ArrayList<>(), cons = new ArrayList<>();
                for (String pos : net) {
                    String pid = electric.get(pos);
                    if (CAPACITORS.containsKey(pid)) caps.add(pos);
                    if (GENERATORS.containsKey(pid)) gens.add(pos);
                    if (MACHINES.containsKey(pid)) cons.add(pos);
                }
                nets.add(new Net(net, caps, gens, cons));
            }
        }

        for (Net net : nets) {
            tickNet(server, storage, electric, net);
        }
    }

    private static final int ENERGY_SCAN_MAX = 7; // upstream RANGE(6) + 1

    /** Every position at distance 1..7 along the six axes, like upstream's scan. */
    private static List<String> scanAxes(String key) {
        String dim = key.substring(0, key.indexOf(';'));
        BlockPos base = blockPos(key);
        List<String> out = new ArrayList<>();
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            for (int i = 1; i <= ENERGY_SCAN_MAX; i++) {
                BlockPos np = base.relative(dir, i);
                out.add(dim + ";" + np.getX() + ";" + np.getY() + ";" + np.getZ());
            }
        }
        return out;
    }

    private static void tickNet(MinecraftServer server, SlimefunStorage storage,
            Map<String, String> electric, Net net) {
        List<String> regulators = net.positions().stream()
                .filter(p -> "ENERGY_REGULATOR".equals(electric.get(p))).toList();
        if (regulators.isEmpty()) {
            return;
        }

        long supply = 0;
        for (String cap : net.capacitors()) {
            supply += storage.charge(cap);
        }

        // Generation.
        List<String> providers = new ArrayList<>();
        for (String pos : net.generators()) {
            ServerLevel level = levelFor(server, pos);
            if (level == null || !level.isLoaded(blockPos(pos))) {
                continue;
            }
            String id = electric.get(pos);
            int generated = tickGenerator(storage, level, pos, id);
            if (id.equals(com.slimefun.fabric.SlimefunBlocks.idAt(level, blockPos(pos)))) {
                providers.add(pos);
                supply += generated;
                if (GENERATORS.get(id).capacity() > 0) supply += storage.charge(pos);
            }
        }
        supply = Math.min(Integer.MAX_VALUE, supply);
        int remaining = (int) supply;

        // EnergyNet fills local buffers even when machines are idle or stalled.
        long demand = 0;
        for (String pos : net.consumers()) {
            ServerLevel level = levelFor(server, pos);
            if (level == null || !level.isLoaded(blockPos(pos))) {
                continue;
            }
            MachineCfg cfg = MACHINES.get(electric.get(pos));
            int charge = storage.charge(pos);
            int space = Math.max(0, cfg.capacity() - charge);
            demand = Math.min(Integer.MAX_VALUE, demand + space);
            int transfer = Math.min(space, remaining);
            remaining -= transfer;
            charge += transfer;
            if (transfer > 0) storage.setCharge(pos, charge);
            // SF4 /sf tick: frozen machines still draw demand but do not tick.
            // Disabled-addon machines also stop ticking.
            if (com.slimefun.fabric.SlimefunCommands.tickSkipped(pos)
                    || com.slimefun.fabric.Addons.disabled(electric.get(pos))) {
                continue;
            }
            // SF4 AContainer: findNextRecipe runs regardless of charge (inputs
            // are consumed and operations start even unpowered); charge is only
            // drawn per tick while an operation is in progress, and an operation
            // pauses - never cancels - when charge runs short.
            boolean charged = charge >= cfg.energy();
            long t0 = System.nanoTime();
            if (tickMachine(storage, level, pos, electric.get(pos), cfg, charged)) {
                storage.setCharge(pos, charge - cfg.energy());
            }
            TICK_TIMINGS.merge(electric.get(pos), System.nanoTime() - t0, Long::sum);
        }

        // EnergyNet.storeRemainingEnergy fills capacitors before providers.
        for (String cap : net.capacitors()) {
            int capMax = CAPACITORS.get(electric.get(cap));
            int storedCharge = Math.min(capMax, remaining);
            storage.setCharge(cap, storedCharge);
            remaining -= storedCharge;
        }

        for (String pos : providers) {
            int stored = Math.min(remaining, GENERATORS.get(electric.get(pos)).capacity());
            storage.setCharge(pos, stored);
            remaining -= stored;
        }

        // SF4 HologramOwner on EnergyRegulator: floating net-status readout.
        String text;
        if (regulators.size() > 1) {
            text = "Found more than one Energy Regulator";
        } else if (net.positions().size() <= 1) {
            text = "Unable to find an Energy Net";
        } else if (demand > supply) {
            text = "- " + (demand - supply) + " J ⚡";
        } else {
            text = "+ " + (supply - demand) + " J ⚡";
        }
        for (String reg : regulators) {
            ServerLevel level = levelFor(server, reg);
            if (level != null && level.isLoaded(blockPos(reg))) {
                com.slimefun.fabric.Holograms.setText(level, blockPos(reg), reg,
                        Component.literal(text));
            }
        }
    }

    private static int tickGenerator(SlimefunStorage storage, ServerLevel level, String pos, String id) {
        GenCfg g = GENERATORS.get(id);
        if (g == null) {
            return 0;
        }
        if ("solar".equals(g.kind())) {
            BlockPos p = blockPos(pos);
            // SF4 SolarGenerator.getGeneratedOutput: overworld only (the
            // other-dimensions-use-night-energy setting defaults to false),
            // skylight 15, and a fixed day window with no active storm.
            if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
                    || level.getMaxLocalRawBrightness(p) < 15) {
                return 0;
            }
            long time = level.getOverworldClockTime() % 24000L;
            boolean day = !level.isRaining() && !level.isThundering()
                    && (time < 12300 || time > 23850);
            return day ? g.day() : g.night();
        }

        CompoundTag state = storage.machineState(pos);
        boolean reactor = "NuclearReactor".equals(g.kind()) || "NetherStarReactor".equals(g.kind());
        int fuelLeft = state.getIntOr("fuelLeft", 0);
        if (fuelLeft <= 0) {
            // SF4 end-of-operation tick: the byproduct is pushed one tick after
            // the final production tick, and this tick produces nothing.
            if (state.contains("pendingByproduct")) {
                pushOutput(state, decodeStack(state.getCompoundOrEmpty("pendingByproduct")));
                state.remove("pendingByproduct");
                return 0;
            }
            Fuel fuel = findFuel(state, id);
            if (fuel == null) {
                return 0;
            }
            // SF4 startOperation tick: the fuel is consumed now but produces
            // nothing until the next tick.
            state.putInt("fuelLeft", fuel.seconds() * 2);
            state.putInt("reactor_progress", 0);
            ItemStack byproduct = byproductFor(fuel);
            if (!byproduct.isEmpty()) {
                state.put("pendingByproduct", encodeStack(byproduct));
            }
            return 0;
        }
        // SF4 AGenerator.getGeneratedOutput / Reactor.generateEnergy in the
        // default GENERATOR focus: when the generator's own buffer cannot hold
        // one more tick of production, the operation does not advance - fuel
        // does not burn while the network needs no power.
        if (g.capacity() > 0 && g.capacity() - storage.charge(pos) < g.production()) {
            return 0;
        }
        if (reactor) {
            // Reactor.tick: random surrounding block must be water, and a
            // coolant cell is consumed every COOLANT_DURATION progress ticks —
            // either failure explodes the reactor.
            if (explodeIfDry(storage, level, pos, state, g.kind())) {
                return 0;
            }
            int progress = state.getIntOr("reactor_progress", 0) + 1;
            state.putInt("reactor_progress", progress);
            if (progress % 50 == 0
                    && !consumeCoolant(state, "NetherStarReactor".equals(g.kind()))) {
                explode(storage, level, pos);
                return 0;
            }
            // SF4 Reactor.updateHologram: "❄ N%" coolant remaining display.
            int coolant = 100 - (progress % 50) * 2;
            com.slimefun.fabric.Holograms.setText(level, blockPos(pos), pos,
                    Component.literal("❄ " + coolant + "%"));
        }
        state.putInt("fuelLeft", fuelLeft - 1);
        return g.production();
    }

    /**
     * Reactor.checkForWaterBlocks: pick one random horizontal neighbour (of
     * the 8 around the reactor); if it is not water the reactor explodes.
     */
    private static boolean explodeIfDry(SlimefunStorage storage, ServerLevel level, String pos,
            CompoundTag state, String kind) {
        BlockPos p = blockPos(pos);
        // one random pick from the 8 neighbours, like the Bukkit BlockFace table
        int idx = level.getRandom().nextInt(8);
        int[][] n = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
        BlockPos check = p.offset(n[idx][0], 0, n[idx][1]);
        if (!level.getFluidState(check).is(net.minecraft.tags.FluidTags.WATER)) {
            explode(storage, level, pos);
            return true;
        }
        return false;
    }

    /** Blow up the reactor: remove the block + tracked data, real explosion. */
    private static void explode(SlimefunStorage storage, ServerLevel level, String pos) {
        BlockPos p = blockPos(pos);
        level.removeBlock(p, false);
        String dim = level.dimension().identifier().toString();
        storage.removeBlock(dim, p.getX(), p.getY(), p.getZ());
        storage.clearMachineState(pos);
        storage.clearCharge(pos);
        level.explode(null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4.0f,
                net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
    }

    /** NuclearReactor needs REACTOR_COLLANT_CELL (upstream id typo);
     *  NetherStarReactor needs NETHER_ICE_COOLANT_CELL. */
    private static boolean consumeCoolant(CompoundTag state, boolean netherStar) {
        String want = netherStar ? "NETHER_ICE_COOLANT_CELL" : "REACTOR_COLLANT_CELL";
        ListTag inv = state.getListOrEmpty("cool");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = decodeStack(inv.getCompoundOrEmpty(i));
            if (want.equals(SlimefunItems.idOf(stack))) {
                stack.shrink(1);
                writeSlot(inv, i, stack);
                state.put("cool", inv);
                return true;
            }
        }
        return false;
    }

    /**
     * SF4 fuel outputs: explicit MachineFuel outputs (uranium -> neptunium etc.)
     * plus AGenerator.isBucket - lava, oil and fuel bucket fuels leave an empty
     * bucket behind when the operation finishes.
     */
    private static ItemStack byproductFor(Fuel fuel) {
        if (fuel.byproduct() != null) {
            return fuel.byproduct().stack();
        }
        if (fuel.item() == null) {
            return ItemStack.EMPTY;
        }
        ItemStack oil = SlimefunItems.stack("BUCKET_OF_OIL");
        ItemStack fuelBucket = SlimefunItems.stack("BUCKET_OF_FUEL");
        if (fuel.item().matchesIgnoreCount(new ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET))
                || (!oil.isEmpty() && fuel.item().matchesIgnoreCount(oil))
                || (!fuelBucket.isEmpty() && fuel.item().matchesIgnoreCount(fuelBucket))) {
            return new ItemStack(net.minecraft.world.item.Items.BUCKET);
        }
        return ItemStack.EMPTY;
    }

    private static Fuel findFuel(CompoundTag state, String genId) {
        ListTag inv = state.getListOrEmpty("in");
        List<Fuel> fuels = fuelsFor(genId);
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            for (Fuel f : fuels) {
                if (f.item() != null ? f.item().matchesIgnoreCount(stack)
                        : f.tag() != null && stack.is(f.tag())) {
                    stack.shrink(1);
                    writeSlot(inv, i, stack);
                    state.put("in", inv);
                    return f;
                }
            }
        }
        return null;
    }


    /**
     * Advances a consumer machine one Slimefun tick. Returns true if energy
     * should be drawn (work is being done this tick).
     */
    /** Accumulated tick nanos per machine id for {@code /sf timings}. */
    public static final java.util.Map<String, Long> TICK_TIMINGS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean tickMachine(SlimefunStorage storage, ServerLevel level, String pos, String id,
            MachineCfg cfg, boolean charged) {
        CompoundTag state = storage.machineState(pos);

        // SF4: machines whose class overrides recipe handling never consult
        // the recipe table operationally (the type-tagged recipes in data are
        // guide display entries). Letting them match as table recipes hijacks
        // the machine - e.g. an oil pump would craft oil without draining the
        // chunk, and the anti-lag bucket eject would never run.
        if (MachineSpecials.handles(classOf(id))) {
            return MachineSpecials.tick(storage, level, pos, id, cfg, state, charged);
        }

        int active = state.getIntOr("active", -1);
        if (active >= 0) {
            if (!charged) {
                // SF4: the operation pauses while charge is short.
                storage.machineState(pos).putBoolean("powered", false);
                return false;
            }
            List<MRecipe> recipes = recipesFor(id);
            if (active >= recipes.size()) {
                state.putInt("active", -1);
                return false;
            }
            MRecipe recipe = recipes.get(active);
            // SF4 AContainer divides the doubled tick count by speed at registration
            // time and adds exactly 1 progress per machine tick.
            int totalTicks = Math.max(1, recipe.seconds() * 2 / cfg.speed());
            state.putInt("progress_max", totalTicks);
            int progress = state.getIntOr("progress", 0) + 1;
            if (progress >= totalTicks) {
                for (Ingredient out : recipe.out()) {
                    pushOutput(state, out.stack());
                }
                state.putInt("progress", 0);
                state.putInt("active", -1);
            } else {
                state.putInt("progress", progress);
            }
            return true;
        }

        // Find a recipe matching the input slots (multiset match).
        List<ItemStack> ins = inputStacks(state);
        List<MRecipe> recipes = recipesFor(id);
        for (int r = 0; r < recipes.size(); r++) {
            if (matchesMultiset(recipes.get(r).in(), ins)) {
                consumeInputs(state, recipes.get(r).in());
                state.putInt("active", r);
                state.putInt("progress", 0);
                // Upstream draws charge on the completion-output tick instead of
                // the finding tick; either way the per-operation total is
                // totalTicks+1, so draw on start when charged to match the total.
                return charged;
            }
        }

        // Machines whose recipes aren't in tables.
        return MachineSpecials.tick(storage, level, pos, id, cfg, state, charged);
    }

    public static boolean matchesMultiset(List<Ingredient> want, List<ItemStack> have) {
        List<ItemStack> remaining = new ArrayList<>(have);
        for (Ingredient w : want) {
            boolean found = false;
            for (int i = 0; i < remaining.size(); i++) {
                if (w.matchesIgnoreCount(remaining.get(i))) {
                    remaining.remove(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static List<ItemStack> inputStacks(CompoundTag state) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag t : state.getListOrEmpty("in")) {
            ItemStack s = decodeStack((CompoundTag) t);
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * Drop every item stored in a machineState tag (SF4 drops machine inventory
     * contents on break). Scans every ListTag for decodable stacks.
     */
    public static void dropStateItems(Level level, BlockPos pos, CompoundTag state) {
        for (String k : state.keySet()) {
            var list = state.getList(k);
            if (list.isEmpty()) {
                continue;
            }
            for (Tag t : list.get()) {
                t.asCompound().ifPresent(c -> {
                    ItemStack s = decodeStack(c);
                    if (!s.isEmpty()) {
                        Block.popResource(level, pos, s);
                    }
                });
            }
        }
    }

    private static void consumeInputs(CompoundTag state, List<Ingredient> ins) {
        ListTag inv = state.getListOrEmpty("in");
        for (Ingredient w : ins) {
            for (int i = 0; i < inv.size(); i++) {
                ItemStack s = decodeStack(inv.getCompoundOrEmpty(i));
                if (!s.isEmpty() && w.matchesIgnoreCount(s)) {
                    s.shrink(w.count());
                    writeSlot(inv, i, s);
                    break;
                }
            }
        }
        state.put("in", inv);
    }

    private static void pushOutput(CompoundTag state, ItemStack stack) {
        // SF4 BlockMenu.pushItem: fill existing partial stacks up to the item's
        // own max stack size before taking empty slots; any final remainder is
        // voided upstream because the operation completes regardless.
        ListTag out = state.getListOrEmpty("out");
        ItemStack rest = stack.copy();
        for (int i = 0; i < 6 && !rest.isEmpty(); i++) {
            ItemStack cur = i < out.size() ? decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, rest)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(rest.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                rest.shrink(move);
                writeSlot(out, i, cur);
            }
        }
        for (int i = 0; i < 6 && !rest.isEmpty(); i++) {
            ItemStack cur = i < out.size() ? decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                writeSlot(out, i, rest.copy());
                rest.setCount(0);
            }
        }
        state.put("out", out);
    }

    // ---------------- helpers ----------------

    public static BlockPos blockPos(String key) {
        String[] p = key.substring(key.indexOf(';') + 1).split(";");
        return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }

    public static String posKey(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        ResourceKey<net.minecraft.world.level.Level> rk =
                ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, Identifier.parse(dim));
        return server.getLevel(rk);
    }

    public static ItemStack decodeStack(CompoundTag tag) {
        if (tag.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ItemStack.OPTIONAL_CODEC.parse(itemOps(), tag).result().orElse(ItemStack.EMPTY);
    }

    public static CompoundTag encodeStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        return (CompoundTag) ItemStack.OPTIONAL_CODEC.encodeStart(itemOps(), stack)
                .result()
                .orElse(new CompoundTag());
    }

    private static void writeSlot(ListTag list, int i, ItemStack stack) {
        while (list.size() <= i) {
            list.add(new CompoundTag());
        }
        list.set(i, encodeStack(stack));
    }

    private Electric() {}
}
