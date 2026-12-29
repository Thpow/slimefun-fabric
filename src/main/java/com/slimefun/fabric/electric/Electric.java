package com.slimefun.fabric.electric;

import com.slimefun.fabric.SupremeMobTechMenu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.SupremeMechanics;
import com.slimefun.fabric.SupremeMobTechCards;
import com.slimefun.fabric.TranscendenceMachines;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.item.ItemStackNbt;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

/**
 * Slimefun's EnergyNet: each {@code ENERGY_REGULATOR} discovers the blocks
 * in line with it, and connectors and capacitors relay that reach. Capacitors pool charge,
 * generators produce, {@link AContainer}-style machines consume while a
 * recipe is running. Data comes from {@code electric.json} (extracted from
 * the Slimefun4 sources) plus the {@code PostSetup} recipe copies.
 */
public final class Electric {

    public static final int TICK_INTERVAL = 10; // one "Slimefun tick" = 0.5s
    private static final int RANGE = 6; // upstream EnergyNet.RANGE: nodes reach RANGE + 1 blocks

    public record MachineCfg(long capacity, long energy, int speed, String cls, int tier) {
        /** Existing callers construct tier-0 machines; data may opt into tiers 1..11. */
        public MachineCfg(long capacity, long energy, int speed, String cls) {
            this(capacity, energy, speed, cls, 0);
        }
    }

    /** Horizons overclock rule: N network tiers above the machine run it 2^N
     *  faster for 4^N J per tick. Buffer capacity scales by the same energy
     *  factor so the overclocked tick cost remains reachable. Material generators
     *  use speed as one physical output batch, so their effective overclock stops
     *  at 256 items — the largest power-of-two batch the six 64-stack output slots
     *  can always accept — instead of stalling on an impossible 512-item batch. */
    private static MachineCfg overclocked(MachineCfg cfg, int networkTier) {
        int diff = networkTier - cfg.tier();
        if (diff > 0 && cfg.cls() != null && cfg.cls().startsWith("MaterialGenerator")) {
            int maxDiff = 0;
            long batch = Math.max(1, cfg.speed());
            while (batch * 2 <= 256 && maxDiff < 30) {
                batch *= 2;
                maxDiff++;
            }
            diff = Math.min(diff, maxDiff);
        }
        if (diff <= 0) {
            return cfg;
        }
        int speedMul = 1 << diff;
        long energyMul = 1L << (2 * diff);
        return new MachineCfg(cfg.capacity() * energyMul, cfg.energy() * energyMul,
                cfg.speed() * speedMul, cfg.cls(), cfg.tier());
    }

    /** Advanced Charging Bench capacity and draw scale with its upgrade tier. */
    static MachineCfg configAt(SlimefunStorage storage, String pos, String id) {
        MachineCfg cfg = MACHINES.get(id);
        if (cfg == null || !"ADVANCED_CHARGING_BENCH".equals(id)) {
            return cfg;
        }
        int scale = 1 + FluffyElectric.chargingTier(storage.machineState(pos));
        return new MachineCfg(cfg.capacity() * scale, cfg.energy() * scale, cfg.speed(), cfg.cls(), cfg.tier());
    }

    /** Kinds the runtime actually generates power for — anything else in data is a
     *  dead generator (silent inactivity bug class). Fuel-based kinds generate by
     *  burning their CLASS_FUELS entries; the rest are explicitly handled. */
    public static boolean isSupportedGeneratorKind(String kind) {
        if (SupremeGeneration.forKind(kind) != null || com.slimefun.fabric.ChemReactions.isRtgKind(kind)) {
            return true;
        }
        // any kind with configured fuels runs through the generic fuel-burning path
        if (CLASS_FUELS.containsKey(kind)) {
            return true;
        }
        return switch (kind) {
            case "buffer", "solar", "hydro", "geothermal", "lunar", "infinity", "InfinityReactor", "HZDysonUplink",
            "windmill", "watermill", "eggmill", "ChippingGenerator",
                    "BioGenerator", "CoalGenerator", "CombustionGenerator", "LavaGenerator",
                    "MagnesiumGenerator", "NetherStarReactor", "NuclearReactor" -> true;
            default -> false;
        };
    }

    public record GenCfg(long production, long capacity, String kind, long day, long night, boolean litexDims,
        long minRate, int durability, int mobRange, int tier) {}

    public static int parseGeneratorMobRange(JsonObject generator) {
        JsonElement value = generator.get("mobRange");
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                return Math.max(0, value.getAsBigDecimal().intValueExact());
            } catch (ArithmeticException | NumberFormatException ignored) {
            }
        }
        return 0;
    }

    /** Upstream TechMutation upgradeLuck: tier I x1, II x2, III x4 (from machine lore). */
    private static int luckOf(String id) {
        if (id.endsWith("_III")) return 4;
        if (id.endsWith("_II")) return 2;
        return 1;
    }

    /** Upstream MineralizedApiary: bees in the hive shorten the cycle to 30s, 20s, 10s. */
    private static int apiarySeconds(net.minecraft.world.level.Level level,
            String pos, int seconds) {
        if (level.getBlockEntity(blockPos(pos)) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive
                && hive.getOccupantCount() > 0) {
            return 30 - (hive.getOccupantCount() - 1) * 10;
        }
        return seconds;
    }

    public record MRecipe(int seconds, List<Ingredient> in, List<Ingredient> out, int chance) {
        // chance: percent probability the output is produced at completion (upstream
        // supreme TechMutation-style recipes); failure consumes inputs with no output
        public MRecipe(int seconds, List<Ingredient> in, List<Ingredient> out) {
            this(seconds, in, out, 100);
        }
    }

    private record SavedOutput(ItemStack stack, int weight) {}

    private static void writeJobSnapshot(CompoundTag state, MRecipe recipe) {
        net.minecraft.nbt.ListTag outputs = new net.minecraft.nbt.ListTag();
        for (Ingredient output : recipe.out()) {
            CompoundTag entry = new CompoundTag();
            entry.put("stack", encodeStack(output.stack()));
            entry.putInt("weight", output.weight());
            outputs.add(entry);
        }
        state.put("job_outputs", outputs);
        state.putInt("job_seconds", recipe.seconds());
        state.putInt("job_chance", recipe.chance());
    }

    private static List<SavedOutput> readJobSnapshot(CompoundTag state) {
        List<SavedOutput> outputs = new ArrayList<>();
        for (int i = 0; i < state.getListOrEmpty("job_outputs").size(); i++) {
            CompoundTag entry = state.getListOrEmpty("job_outputs").getCompoundOrEmpty(i);
            ItemStack stack = decodeStack(entry.getCompoundOrEmpty("stack"));
            if (!stack.isEmpty()) {
                outputs.add(new SavedOutput(stack, entry.getIntOr("weight", 0)));
            }
        }
        return outputs;
    }

    private static void clearJobSnapshot(CompoundTag state) {
        state.remove("job_outputs");
        state.remove("job_seconds");
        state.remove("job_chance");
    }

    public record Fuel(Ingredient item, TagKey<net.minecraft.world.item.Item> tag, Ingredient byproduct,
            int seconds) {}

    private static final Map<String, MachineCfg> MACHINES = new HashMap<>();
    private static final Map<String, GenCfg> GENERATORS = new HashMap<>();
    private record CapCfg(long capacity, int tier) {}

    private static final Map<String, CapCfg> CAPACITORS = new HashMap<>();
    /** Capacitor capacity lookup for HUD display; null if not a capacitor. */
    public static Long capacitorCapacity(String sfId) {
        CapCfg cfg = CAPACITORS.get(sfId);
        return cfg == null ? null : cfg.capacity();
    }

    private static final Map<String, List<MRecipe>> CLASS_RECIPES = new HashMap<>();
    private static final Map<String, List<Fuel>> CLASS_FUELS = new HashMap<>();
    private static final Map<String, String> CLASSES = new HashMap<>();
    private static final Map<String, List<MRecipe>> TYPE_RECIPES = new HashMap<>();

    private static final List<String> COMPONENTS = List.of("ENERGY_REGULATOR", "ENERGY_CONNECTOR",
            "HZ_REGULATOR_T1", "HZ_REGULATOR_T2", "HZ_REGULATOR_T3",
            "HZ_REGULATOR_T4", "HZ_REGULATOR_T5", "HZ_REGULATOR_T6",
            "HZ_REGULATOR_T7", "HZ_REGULATOR_T8", "HZ_REGULATOR_T9",
            "HZ_REGULATOR_T10", "HZ_REGULATOR_T11",
            com.slimefun.fabric.horizons.Megastructures.ENERGY_HATCH);

    private static boolean isRegulator(String id) {
        return "ENERGY_REGULATOR".equals(id)
                || id.matches("HZ_REGULATOR_T(?:[1-9]|1[01])");
    }

    private static int regulatorTier(String id) {
        return switch (id) {
            case "HZ_REGULATOR_T1" -> 1;
            case "HZ_REGULATOR_T2" -> 2;
            case "HZ_REGULATOR_T3" -> 3;
            case "HZ_REGULATOR_T4" -> 4;
            case "HZ_REGULATOR_T5" -> 5;
            case "HZ_REGULATOR_T6" -> 6;
            case "HZ_REGULATOR_T7" -> 7;
            case "HZ_REGULATOR_T8" -> 8;
            case "HZ_REGULATOR_T9" -> 9;
            case "HZ_REGULATOR_T10" -> 10;
            case "HZ_REGULATOR_T11" -> 11;
            default -> 0;
        };
    }

    /** Addon consumers whose own ticker pays from the machine's buffer. */
    private static final Set<String> SELF_TICKING = Set.of("COBBLESTONE_GENERATOR", "SOUND_MUFFLER",
            "BASIC_QUARRY", "ADVANCED_QUARRY", "VOID_QUARRY", "INFINITY_QUARRY", "MOB_SIMULATION_CHAMBER",
            "DYNATECH_WEATHER_CONTROLLER", "DYNATECH_ANTIGRAVITY_BUBBLE", "DYNATECH_POTION_SPRINKLER",
            "DYNATECH_BARBED_WIRE", "DYNATECH_WIRELESS_CHARGER", "DYNATECH_BANDAID_MANAGER",
            "DYNATECH_WIRELESS_ITEM_INPUT", "DYNATECH_WIRELESS_ITEM_OUTPUT", "DATA_INFUSER",
            "NTW_CAPACITOR_1", "NTW_CAPACITOR_2", "NTW_CAPACITOR_3", "NTW_CAPACITOR_4");
    /** Electric blocks whose right-click belongs to their addon, or does nothing. */
    private static final Set<String> NO_MENU = Set.of("GENERATOR_CORE", "DATA_INFUSER",
            "NTW_CAPACITOR_1", "NTW_CAPACITOR_2", "NTW_CAPACITOR_3", "NTW_CAPACITOR_4");

    public static void init() {
        JsonObject e = SlimefunData.electric;
        for (var en : e.getAsJsonObject("machineConfig").entrySet()) {
            JsonObject c = en.getValue().getAsJsonObject();
            MACHINES.put(en.getKey(), new MachineCfg(
                    c.get("capacity").getAsLong(),
                    c.get("energy").getAsLong(),
                    c.get("speed").getAsInt(),
                    c.get("class").getAsString(),
                    c.has("tier") ? c.get("tier").getAsInt() : 0));
            CLASSES.put(en.getKey(), c.get("class").getAsString());
        }
        for (var en : e.getAsJsonObject("generators").entrySet()) {
            JsonObject g = en.getValue().getAsJsonObject();
            GENERATORS.put(en.getKey(), new GenCfg(
                    g.has("production") ? g.get("production").getAsLong() : 0,
                    g.get("capacity").getAsLong(),
                    g.get("kind").getAsString(),
                    g.has("day") ? g.get("day").getAsLong() : 0,
                    g.has("night") ? g.get("night").getAsLong() : 0,
                    "litex".equals(g.has("dims") ? g.get("dims").getAsString() : ""),
                    g.has("min") ? g.get("min").getAsLong() : 0,
                    g.has("durability") ? g.get("durability").getAsInt() : 0,
                    parseGeneratorMobRange(g),
                    g.has("tier") ? g.get("tier").getAsInt() : 0));
        }
        for (var en : e.getAsJsonObject("capacitors").entrySet()) {
            if (en.getValue().isJsonObject()) {
                JsonObject c = en.getValue().getAsJsonObject();
                CAPACITORS.put(en.getKey(), new CapCfg(c.get("capacity").getAsLong(),
                        c.has("tier") ? c.get("tier").getAsInt() : 0));
            } else {
                CAPACITORS.put(en.getKey(), new CapCfg(en.getValue().getAsLong(), 0));
            }
        }
        for (var en : e.getAsJsonObject("machineRecipes").entrySet()) {
            List<MRecipe> list = new ArrayList<>();
            for (JsonElement el : en.getValue().getAsJsonArray()) {
                JsonObject r = el.getAsJsonObject();
                List<Ingredient> ins = ingredients(r.getAsJsonArray("in"));
                List<Ingredient> outs = ingredients(r.getAsJsonArray("out"));
                // empty-input recipes are legitimate: passive producers (cobblestone
                // generators etc.) run continuously with no input — matchesMultiset
                // of an empty want-list trivially matches.
                if (!outs.isEmpty() && (!ins.isEmpty() || r.has("passive"))) {
                    list.add(new MRecipe(r.get("seconds").getAsInt(), ins, outs, r.has("chance") ? r.get("chance").getAsInt() : 100));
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
                int seconds = r.has("seconds") ? r.get("seconds").getAsInt() : 4;
                List<Ingredient> outs = new ArrayList<>();
                outs.add(out);
                // machines like Galactifun's electrolyzer yield a main product plus
                // a secondary (e.g. the empty bucket) — upstream registerRecipe(in, out...)
                for (String extra : new String[]{"out2", "out3"}) {
                    if (r.has(extra)) {
                        Ingredient eo = r.get(extra).isJsonPrimitive()
                                ? Ingredient.sf(r.get(extra).getAsString(), 1)
                                : Ingredient.parse(r.getAsJsonObject(extra));
                        if (eo != null) outs.add(eo);
                    }
                }
                TYPE_RECIPES.computeIfAbsent(type, k -> new ArrayList<>())
                        .add(new MRecipe(seconds, ins, List.copyOf(outs)));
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
        for (SlimefunRecipes.SingleRecipe r : SlimefunRecipes.singleRecipes("SMELTERY")) {
            if (isDust(r.in())) {
                factory.add(new MRecipe(8, List.of(r.in()), List.of(r.out())));
                pulverizer.add(new MRecipe(3, List.of(r.out()), List.of(r.in())));
            }
        }
        for (SlimefunRecipes.GridRecipe r : SlimefunRecipes.gridRecipes("SMELTERY")) {
            List<Ingredient> ins = new ArrayList<>();
            for (Ingredient i : r.grid()) {
                if (i != null) {
                    ins.add(i);
                }
            }
            if (ins.size() != 1 || !isDust(ins.get(0))) {
                smeltery.add(new MRecipe(12, ins, List.of(r.out())));
            }
        }
        CLASS_RECIPES.computeIfAbsent("ElectricIngotFactory", k -> new ArrayList<>()).addAll(factory);
        CLASS_RECIPES.computeIfAbsent("ElectricIngotPulverizer", k -> new ArrayList<>()).addAll(pulverizer);
        List<MRecipe> alloys = CLASS_RECIPES.computeIfAbsent("ElectricSmeltery", k -> new ArrayList<>());
        alloys.addAll(smeltery);
        // upstream PostSetup: most inputs first, so a subset recipe cannot shadow a larger one
        alloys.sort(Comparator.comparingInt((MRecipe r) -> r.in().size()).reversed());
        // upstream ClayTech FoodCauldron matches by slot position; unordered here, so
        // lemon powder drink must not take the lemon tea ingredients
        CLASS_RECIPES.getOrDefault("ClayFoodCauldron", new ArrayList<>()).sort(Comparator.comparingInt(
                (MRecipe r) -> r.in().stream().mapToInt(Ingredient::count).sum()).reversed());
        // MakeshiftSmeltery also gets the dust->ingot subset (PostSetup).
        for (MRecipe r : factory) {
            SlimefunRecipes.singleRecipesMutable("MAKESHIFT_SMELTERY")
                    .add(new SlimefunRecipes.SingleRecipe("MAKESHIFT_SMELTERY", r.in().get(0), r.out().get(0)));
        }

        // Supreme electric fabricators: recipes ship in the extraction data keyed
        // by class (54 core / 17 magical / 84 gear). The enabler is the 3x3-input
        // menu layout — the default 2-slot input caps at 128 items, below the
        // 192/full-stack compression counts these machines consume.
    }

    private static boolean isDust(Ingredient in) {
        return in.sfId() != null && in.sfId().endsWith("_DUST");
    }

    private static List<Ingredient> ingredients(com.google.gson.JsonArray arr) {
        List<Ingredient> out = new ArrayList<>();
        for (JsonElement el : arr) {
            Ingredient i = Ingredient.parse(el.getAsJsonObject());
            if (i == null) {
                return List.of();
            }
            out.add(i);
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
    /** Cargo insertion into a machine's input inventory: merge into matching
     *  stacks first, then empty slots up to the layout's input count. Returns
     *  the remainder that did not fit. */
    public static ItemStack insertIntoMachine(net.minecraft.nbt.CompoundTag state, ItemStack stack, int maxSlots) {
        return insertIntoMachineList(state, "in", stack, maxSlots);
    }

    public static ItemStack insertIntoMachineSlot(CompoundTag state, ItemStack stack, int slot) {
        return insertIntoMachineList(state, "in", stack, slot, slot + 1);
    }

    /** As {@link #insertIntoMachine} but for an arbitrary machine-state item list
     *  (cargo re-inserts leftovers into the source machine's output list). */
    public static ItemStack insertIntoMachineList(net.minecraft.nbt.CompoundTag state, String listKey,
            ItemStack stack, int maxSlots) {
        return insertIntoMachineList(state, listKey, stack, 0, maxSlots);
    }

    private static ItemStack insertIntoMachineList(CompoundTag state, String listKey,
            ItemStack stack, int firstSlot, int endSlot) {
        ListTag inv = state.getListOrEmpty(listKey);
        ItemStack rest = stack.copy();
        // merge pass
        for (int i = firstSlot; i < Math.min(inv.size(), endSlot) && !rest.isEmpty(); i++) {
            ItemStack cur = decodeStack(inv.getCompoundOrEmpty(i));
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, rest)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int take = Math.min(rest.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(take);
                rest.shrink(take);
                writeSlot(inv, i, cur);
            }
        }
        // empty-slot pass
        for (int i = firstSlot; i < endSlot && !rest.isEmpty(); i++) {
            ItemStack cur = i < inv.size() ? decodeStack(inv.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                int take = Math.min(rest.getCount(), rest.getMaxStackSize());
                writeSlot(inv, i, rest.copyWithCount(take));
                rest.shrink(take);
            }
        }
        state.put(listKey, inv);
        return rest;
    }

    /** Largest distinct-ingredient count across the machine's recipes — menu
     *  layouts use it to avoid input starvation (dead-content bug class). */
    public static int maxDistinctInputs(String sfId) {
        int max = 0;
        for (MRecipe r : recipesFor(sfId)) {
            max = Math.max(max, r.in().size());
        }
        return max;
    }

    public static List<MRecipe> recipesFor(String sfId) {
        // upstream registers recipes per machine instance — tiers sharing one
        // class can carry different recipes (resin extractor 14s vs 6s). A
        // machineRecipes key matching the machine id exactly therefore replaces
        // the class-keyed table instead of merging with it.
        List<MRecipe> direct = CLASS_RECIPES.get(sfId);
        List<MRecipe> out = new ArrayList<>(direct != null ? direct
                : CLASS_RECIPES.getOrDefault(CLASSES.get(sfId), List.of()));
        List<MRecipe> typed = TYPE_RECIPES.get(sfId);
        if (typed == null) {
            typed = TYPE_RECIPES.getOrDefault(sfId.replaceAll("_\\d+$", ""), List.of());
        }
        out.addAll(typed);
        return out;
    }

    /** Machine classes whose data recipes are guide displays only; runtime belongs to MachineSpecials. */
    public static boolean isSpecialOnlyClass(String cls) {
        return cls.startsWith("MaterialGenerator")
                || "AtmosphericHarvester".equals(cls)
                || "ClayWaterPump".equals(cls)
                || "SingularityConstructor".equals(cls)
                || "MassFabricator".equals(cls)
                || "Recycler".equals(cls)
                || "ClayCobblestoneGenerator".equals(cls)
                || "ElectricDustFabricator".equals(cls)
                || "AssemblyTable".equals(cls)
                || "TechnologicalSalvager".equals(cls);
    }

    /** Pure-string check for core timed machines (safe during mod init before item components bind). */
    public static boolean isCoreTimedId(String id) {
        return switch (id) {
            case "ELECTRIC_FURNACE", "ELECTRIC_FURNACE_2", "ELECTRIC_FURNACE_3",
                    "ELECTRIC_GOLD_PAN", "ELECTRIC_GOLD_PAN_2", "ELECTRIC_GOLD_PAN_3",
                    "ELECTRIC_DUST_WASHER", "ELECTRIC_DUST_WASHER_2", "ELECTRIC_DUST_WASHER_3",
                    "AUTO_DRIER", "AUTO_ENCHANTER", "AUTO_ENCHANTER_2", "AUTO_DISENCHANTER",
                    "AUTO_DISENCHANTER_2", "BOOK_BINDER", "AUTO_ANVIL", "AUTO_ANVIL_2",
                    "AUTO_BREWER", "OIL_PUMP", "GEO_MINER", "PRODUCE_COLLECTOR" -> true;
            default -> false;
        };
    }

    /** True when {@link #tickMachine} delegates this machine to custom logic instead of the recipe loop. */
    public static boolean isRecipeEngineBypassed(String id) {
        return TranscendenceMachines.isConsumer(id)
                || SELF_TICKING.contains(id)
                || "ELECTRIC_GOLD_REFINERY".equals(id)
                || SupremeMechanics.isQuarry(id)
                || com.slimefun.fabric.addons.GeneticChickengineering.ownsMachine(id)
                || com.slimefun.fabric.ChemReactions.isMachine(id)
                || isCoreTimedId(id)
                || isSpecialOnlyClass(classOf(id));
    }

    public static List<Fuel> fuelsFor(String sfId) {
        GenCfg g = GENERATORS.get(sfId);
        return g == null ? List.of() : CLASS_FUELS.getOrDefault(g.kind(), List.of());
    }

    /** True when right-clicking this electric device should open an inventory menu.
     *  Megastructure controllers use this to yield non-structure clicks instead of
     *  hard-coding the same machine/generator/capacitor tables. */
    public static boolean opensInventoryMenu(String id) {
        return id != null && !"CT_ROCKET_LAUNCHER".equals(id)
                && !TranscendenceMachines.isConsumer(id)
                && !NO_MENU.contains(id)
                && (MACHINES.containsKey(id) || GENERATORS.containsKey(id) || CAPACITORS.containsKey(id));
    }

    /** Right-click a machine/generator -> open its inventory GUI; track breaks. */
    public static void register() {
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            String id = com.slimefun.fabric.SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (FluffyElectric.selectKey(player, level, hit.getBlockPos(), id, hand)) {
                return net.minecraft.world.InteractionResult.FAIL;
            }
            // CT_ROCKET_LAUNCHER is a machine for energy accounting, but its click
            // interaction is the rocket-launch countdown in ClayTechRockets — opening
            // the generic machine menu here would swallow the click (returns FAIL,
            // which halts the UseBlockCallback chain before the rocket handler).
            if (id != null && !"CT_ROCKET_LAUNCHER".equals(id)
                    && com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            if (opensInventoryMenu(id)) {
                String key = posKey(dimKey(level), hit.getBlockPos());
                var def = SlimefunItems.get(id);
                String title = def != null ? def.name().getString() : id;
                if (id.equals("IRON_GOLEM_ASSEMBLER") || id.equals("WITHER_ASSEMBLER")) {
                    AutoCrafters.openAssemblerMenu(player, key, title);
                } else if (id.equals("UU_CRAFTER")) {
                    com.slimefun.fabric.LitexUUCrafter.open(
                            (net.minecraft.server.level.ServerPlayer) player, level, hit.getBlockPos());
                } else if ("GF_ASSEMBLY_TABLE".equals(id)) {
                    // Upstream Galactifun uses a manual six-row assembly grid;
                    // the abbreviated electric recipes are guide thumbnails only.
                    if (!SlimefunItems.disabledFor(level.getServer(), id)) {
                        com.slimefun.fabric.GalactifunAssembly.open(player, key, id);
                    }
                } else if (FluffyElectric.owns(id)) {
                    FluffyElectric.open((net.minecraft.server.level.ServerPlayer) player, key, id);
                } else if (!SupremeMobTechMenu.openForMachine(player, key, id, title)) {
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
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> SupremeGeneration.clear());
    }

    private static String dimKey(net.minecraft.world.level.Level level) {
        return level.dimension().identifier().toString();
    }

    // ---------------- ticking ----------------

    private record Net(String regulator, int tier, List<String> positions, List<String> capacitors,
            List<String> generators, List<String> consumers) {}

    private static long cachedTopologyVersion = -1;
    private static Map<String, String> cachedElectric = null;
    private static List<Net> cachedNets = null;
    private static List<String> cachedRejectedRegulators = null;

    public static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        // topology (the electric index + network partition) only changes when a
        // block is placed/broken — rebuild on version change, not every tick.
        if (cachedNets == null || storage.blockVersion() != cachedTopologyVersion) {
            rebuildTopology(storage);
            clearOrphanedRunningStates(server);
        }
        // Ceremony power is a pulse, not sticky state: if the engine leaves every
        // regulator network, no tickNet runs to clear last tick's flag.
        for (var e : cachedElectric.entrySet()) {
            if (!"HZ_WORLD_ENGINE".equals(e.getValue())) {
                continue;
            }
            CompoundTag ceremonyState = storage.machineStateOrNull(e.getKey());
            if (ceremonyState != null && ceremonyState.getIntOr("hz_ceremony_remaining", 0) > 0) {
                ceremonyState.putBoolean("hz_ceremony_powered", false);
            }
        }
        // a machine shared by several nets is powered by each but works once
        Set<String> worked = new HashSet<>();
        for (Net net : cachedNets) {
            tickNet(server, storage, cachedElectric, net, worked);
        }
        for (String regulator : cachedRejectedRegulators) {
            showStatus(server, regulator, "Found more than one Energy Regulator");
        }
    }

    private static void rebuildTopology(SlimefunStorage storage) {
        // indexed lookups per electric id — scanning the full block map every machine
        // tick is O(all placed blocks in the world) and dominates tick cost once
        // thousands of blocks accumulate (jstack-verified in gametest runs)
        Map<String, String> electric = new HashMap<>();
        for (String id : MACHINES.keySet()) {
            for (String key : storage.keysWithId(id)) {
                electric.put(key, id);
            }
        }
        for (String id : GENERATORS.keySet()) {
            for (String key : storage.keysWithId(id)) {
                electric.put(key, id);
            }
        }
        for (String id : CAPACITORS.keySet()) {
            for (String key : storage.keysWithId(id)) {
                electric.put(key, id);
            }
        }
        for (String id : COMPONENTS) {
            for (String key : storage.keysWithId(id)) {
                electric.put(key, id);
            }
        }

        // established regulators go first so a newly placed one can't take over their net
        Set<String> established = new HashSet<>();
        if (cachedNets != null) {
            cachedNets.forEach(net -> established.add(net.regulator()));
        }
        List<String> regulators = new ArrayList<>();
        for (String id : COMPONENTS) {
            if (isRegulator(id)) {
                regulators.addAll(storage.keysWithId(id));
            }
        }
        regulators.sort(Comparator.<String, Boolean>comparing(r -> !established.contains(r))
                .thenComparingInt(r -> regulatorTier(electric.get(r)))
                .thenComparing(Comparator.naturalOrder()));

        List<Net> nets = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        Set<String> claimed = new HashSet<>();
        for (String regulator : regulators) {
            if (claimed.contains(regulator)) {
                rejected.add(regulator);
            } else {
                nets.add(discover(electric, regulator, claimed, storage));
            }
        }

        cachedElectric = electric;
        cachedNets = nets;
        cachedRejectedRegulators = rejected;
        cachedTopologyVersion = storage.blockVersion();
    }

    /** Machines whose net vanished (regulator broken or net re-partitioned away)
     *  are never ticked again, so without this sweep their carrier blocks would
     *  keep the powered=true running model forever. Topology rebuilds are rare
     *  (only on block version change), so a full scan is cheap here. */
    private static void clearOrphanedRunningStates(MinecraftServer server) {
        Set<String> networked = new HashSet<>();
        for (Net net : cachedNets) {
            networked.addAll(net.generators());
            networked.addAll(net.consumers());
        }
        for (Map.Entry<String, String> entry : cachedElectric.entrySet()) {
            String id = entry.getValue();
            if (!MACHINES.containsKey(id) && !GENERATORS.containsKey(id)) {
                continue;
            }
            if (networked.contains(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            // skip unloaded positions: reading their blockstate would load the
            // chunk synchronously inside the tick loop. The block keeps its
            // stale visual until the chunk is loaded and the next rebuild —
            // same trade-off phantom reconciliation already makes.
            if (level != null && level.isLoaded(blockPos(entry.getKey()))) {
                com.slimefun.fabric.horizons.CarrierState.setRunning(level, blockPos(entry.getKey()), false);
            }
        }
    }

    /** Upstream Network discovery: the regulator, connectors and capacitors scan
     *  offsets 1..RANGE+1 in all six directions; generators and consumers are
     *  endpoints. Every scanned position is added to {@code claimed}. */
    private static Net discover(Map<String, String> electric, String regulator, Set<String> claimed,
            SlimefunStorage storage) {
        String dim = regulator.substring(0, regulator.indexOf(';'));
        String regulatorId = electric.get(regulator);
        Net net = new Net(regulator, regulatorTier(regulatorId), new ArrayList<>(List.of(regulator)),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Set<String> scanned = new HashSet<>(Set.of(regulator));
        Deque<String> queue = new ArrayDeque<>(List.of(regulator));
        while (!queue.isEmpty()) {
            BlockPos from = blockPos(queue.poll());
            for (Direction direction : Direction.values()) {
                for (int i = 1; i <= RANGE + 1; i++) {
                    String pos = posKey(dim, from.relative(direction, i));
                    String id = electric.get(pos);
                    if (scanned.contains(pos) || id == null || claimed.contains(pos)) {
                        continue;
                    }
                    if (CAPACITORS.containsKey(id)) {
                        CapCfg capCfg = CAPACITORS.get(id);
                        if (capCfg.tier() > net.tier()) {
                            continue; // incompatible capacitors stay available to a higher-tier grid
                        }
                        net.capacitors().add(pos);
                        // The Genesis capacitor powers the one network that reaches it;
                        // it is not a universal junction that merges every grid whose
                        // regulators happen to scan the same prestige reward.
                        if (!"HZ_CREATIVE_CAPACITOR".equals(id)) {
                            queue.add(pos);
                        }
                    } else if (com.slimefun.fabric.horizons.Megastructures.ENERGY_HATCH.equals(id)) {
                        if (!attachEnergyHatchController(storage, electric, net, scanned, claimed, pos)) {
                            continue; // unlinked or tier-incompatible hatches stay available to other grids
                        }
                    } else if ("ENERGY_CONNECTOR".equals(id)) {
                        queue.add(pos);
                    } else if (GENERATORS.containsKey(id)) {
                        if (GENERATORS.get(id).tier() > net.tier()) {
                            continue; // incompatible generators stay available to a higher-tier grid
                        }
                        CompoundTag generatorState = storage.machineStateOrNull(pos);
                        if (generatorState != null
                                && generatorState.getBooleanOr("hz_energy_hatch", false)) {
                            continue; // a hatched structure exposes power only at its hatch
                        }
                        net.generators().add(pos);
                    } else if (MACHINES.containsKey(id)) {
                        if (MACHINES.get(id).tier() > net.tier()) {
                            continue; // incompatible machines stay available to a higher-tier grid
                        }
                        net.consumers().add(pos);
                    } else if (!isRegulator(id)) {
                        continue;
                    }
                    scanned.add(pos);
                    net.positions().add(pos);
                }
            }
        }
        claimed.addAll(scanned);
        return net;
    }

    /** An energy hatch is the structure's network attachment point: the hatch
     *  itself is only a casing endpoint, while the linked formed controller is
     *  the generator that joins the net. Direct controller attachment remains
     *  valid for hatch-free legacy structures. */
    private static boolean attachEnergyHatchController(SlimefunStorage storage,
            Map<String, String> electric, Net net, Set<String> scanned, Set<String> claimed,
            String hatchKey) {
        CompoundTag hatchState = storage.machineStateOrNull(hatchKey);
        if (hatchState == null) {
            return false;
        }
        String controllerKey = hatchState.getStringOr("hz_controller", "");
        if (controllerKey.isEmpty() || claimed.contains(controllerKey)
                || net.generators().contains(controllerKey)) {
            return false;
        }
        String controllerId = electric.get(controllerKey);
        GenCfg genCfg = GENERATORS.get(controllerId);
        if (genCfg == null || genCfg.tier() > net.tier()) {
            return false;
        }
        net.generators().add(controllerKey);
        scanned.add(controllerKey);
        net.positions().add(controllerKey);
        return true;
    }

    private static void showStatus(MinecraftServer server, String regulator, String text) {
        ServerLevel level = levelFor(server, regulator);
        if (level != null && level.isLoaded(blockPos(regulator))) {
            com.slimefun.fabric.Holograms.setText(level, blockPos(regulator), regulator,
                    Component.literal(text));
        }
    }

    private static long saturatedAdd(long left, long right) {
        return left >= Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }

    private static void tickNet(MinecraftServer server, SlimefunStorage storage,
            Map<String, String> electric, Net net, Set<String> worked) {
        long supply = 0;
        boolean creativePower = false;
        for (String cap : new ArrayList<>(net.capacitors())) {
            String capId = electric.get(cap);
            CapCfg capCfg = CAPACITORS.get(capId);
            if (capCfg != null && capCfg.tier() <= net.tier()) {
                if ("HZ_CREATIVE_CAPACITOR".equals(capId)) {
                    // prestige creative power is generated every tick; it is not
                    // finite charge stored in (or drained from) the reward block.
                    creativePower = true;
                } else {
                    supply += storage.charge(cap);
                }
            }
        }
        if (creativePower) {
            supply = saturatedAdd(supply, 1_000_000_000_000_000_000L);
        }

        // Generation. All four loops iterate copies: reconciliation mutates the
        // live net lists mid-tick, and any re-entrant tick path (rcon-forced ticks,
        // explosion cascades) must not be able to CME the server — crash-loop class
        // verified 2026-12-24 (boot crash on worlds with /fill-removed generators)
        List<String> providers = new ArrayList<>();
        for (String pos : new ArrayList<>(net.generators())) {
            ServerLevel level = levelFor(server, pos);
            if (level == null || !level.isLoaded(blockPos(pos))) {
                continue;
            }
            String id = electric.get(pos);
            GenCfg genCfg = GENERATORS.get(id);
            if (genCfg != null && genCfg.tier() > net.tier()) {
                continue;
            }
            if (!physicallyPresent(level, blockPos(pos), id)) {
                // same phantom class as consumers: /fill-removed generators otherwise
                // keep ticking forever (burning phantom fuel) and never clean up
                reconcilePhantom(storage, level, pos);
                net.generators().remove(pos);
                continue;
            }
            long generated = tickGenerator(storage, level, pos, id);
            providers.add(pos);
            supply += generated;
            com.slimefun.fabric.horizons.CarrierState.setRunning(level, blockPos(pos), generated > 0);
            if (GENERATORS.get(id).capacity() > 0) supply += storage.charge(pos);
        }
        long remaining = supply;

        // A World Engine in Genesis is an 8 G J/t network load, not a free
        // timer. The draw happens after generation but before ordinary machine
        // charging; Megastructures pauses the countdown when this flag is false.
        long demand = 0;
        for (String pos : providers) {
            if (!"HZ_WORLD_ENGINE".equals(electric.get(pos))) {
                continue;
            }
            CompoundTag ceremonyState = storage.machineStateOrNull(pos);
            if (ceremonyState == null || ceremonyState.getIntOr("hz_ceremony_remaining", 0) <= 0) {
                continue;
            }
            if (ceremonyState.getBooleanOr("hz_ceremony_output_blocked", false)) {
                continue; // backpressured final completion retries without burning ceremony power
            }
            if (!ceremonyState.getBooleanOr("hz_formed", false)) {
                ceremonyState.putBoolean("hz_ceremony_powered", false);
                continue;
            }
            demand += 8_000_000_000L;
            if (remaining < 8_000_000_000L) {
                // A partial draw neither advances Genesis nor may starve capacitor
                // charging: leave insufficient energy in the network until one
                // whole Slimefun tick of ceremony power is available.
                ceremonyState.putBoolean("hz_ceremony_powered", false);
                continue;
            }
            remaining -= 8_000_000_000L;
            ceremonyState.putBoolean("hz_ceremony_powered", true);
            ceremonyState.putLong("hz_ceremony_energy",
                    ceremonyState.getLongOr("hz_ceremony_energy", 0L) + 8_000_000_000L);
            storage.touchMachines();
        }
        for (String pos : new ArrayList<>(net.consumers())) {
            ServerLevel level = levelFor(server, pos);
            if (level == null || !level.isLoaded(blockPos(pos))) {
                continue;
            }
            // Phantom reconciliation: blocks removed without a break event (/fill,
            // explosions, pistons) leave registrations that otherwise act as
            // permanent energy sinks — round-45: a phantom cyclotron starved an
            // entire player-visible network. Upstream cBrokenBlocks reconciles the
            // same way. Only checked for loaded positions; unloaded machinery is
            // left untouched.
            String registered = electric.get(pos);
            if (!physicallyPresent(level, blockPos(pos), registered)) {
                reconcilePhantom(storage, level, pos);
                net.consumers().remove(pos);
                continue;
            }
            MachineCfg cfg = configAt(storage, pos, registered);
            if (cfg == null || cfg.tier() > net.tier()) {
                continue;
            }
            cfg = overclocked(cfg, net.tier());
            long charge = storage.charge(pos);
            long space = Math.max(0L, cfg.capacity() - charge);
            demand += space;
            long transfer = Math.min(space, remaining);
            remaining -= transfer;
            charge += transfer;
            if (transfer > 0) storage.setCharge(pos, charge);
            if (worked.contains(pos)) {
                continue;
            }
            boolean mobTech = SupremeMobTechCards.isSupremeMachine(registered);
            CompoundTag state = mobTech ? storage.machineState(pos) : null;
            long energy = mobTech ? SupremeMobTechCards.energyUse(registered, state, cfg.energy()) : cfg.energy();
            boolean powered = charge >= energy;
            if (!powered) {
                var unpoweredState = storage.machineState(pos);
                unpoweredState.putBoolean("powered", false);
                if (!mobTech && !MachineSpecials.isCoreTimed(registered)
                        && !("ELECTRIC_GOLD_REFINERY".equals(registered)
                                && com.slimefun.fabric.FoxyProduction.refineryReady(unpoweredState))) {
                    com.slimefun.fabric.horizons.CarrierState.setRunning(level, blockPos(pos), false);
                    continue; // stalled
                }
            } else {
                CompoundTag poweredState = storage.machineStateOrNull(pos);
                if (poweredState != null && !poweredState.getBooleanOr("powered", true)) {
                    storage.machineState(pos).putBoolean("powered", true);
                }
            }
            // SF4 /sf tick: frozen machines still draw demand but do not tick.
            // Disabled-addon machines also stop ticking.
            if (com.slimefun.fabric.SlimefunCommands.tickSkipped(pos)
                    || com.slimefun.fabric.Addons.disabled(electric.get(pos))) {
                continue;
            }
            // UU_CRAFTER's runtime is the shaped template-grid craft in
            // LitexUUCrafter — upstream has no standard input/output processing;
            // the buffer still fills above as a normal consumer.
            if ("UU_CRAFTER".equals(electric.get(pos))) {
                continue;
            }
            worked.add(pos);
            long t0 = System.nanoTime();
            boolean didWork = tickMachine(storage, level, pos, registered, cfg, powered);
            if (didWork) {
                storage.setCharge(pos, charge - energy);
            }
            // didWork flickers false on the tick a core-timed machine stages its
            // next batch (tickCoreTimed returns false when staging), so treat a
            // machine mid-operation (active recipe or staged special_operation)
            // as running too — the visual only drops when the machine truly idles.
            CompoundTag runningState = storage.machineStateOrNull(pos);
            boolean operating = didWork || (runningState != null
                    && (runningState.getIntOr("active", -1) >= 0
                            || runningState.contains("special_operation")));
            com.slimefun.fabric.horizons.CarrierState.setRunning(level, blockPos(pos), powered && operating);
            com.slimefun.fabric.horizons.AmbientFx.offer(level, blockPos(pos), registered, powered, operating);
            TICK_TIMINGS.merge(electric.get(pos), System.nanoTime() - t0, Long::sum);
        }

        // EnergyNet.storeRemainingEnergy fills capacitors before providers.
        for (String cap : new ArrayList<>(net.capacitors())) {
            ServerLevel capLevel = levelFor(server, cap);
            if (capLevel != null && capLevel.isLoaded(blockPos(cap))
                    && !physicallyPresent(capLevel, blockPos(cap), electric.get(cap))) {
                reconcilePhantom(storage, capLevel, cap);
                net.capacitors().remove(cap);
                continue;
            }
            CapCfg capCfg = CAPACITORS.get(electric.get(cap));
            if (capCfg == null || capCfg.tier() > net.tier()) {
                continue;
            }
            if ("HZ_CREATIVE_CAPACITOR".equals(electric.get(cap))) {
                continue;
            }
            long storedCharge = Math.min(capCfg.capacity(), remaining);
            storage.setCharge(cap, storedCharge);
            remaining -= storedCharge;
        }

        for (String pos : new ArrayList<>(providers)) {
            long stored = Math.min(remaining, GENERATORS.get(electric.get(pos)).capacity());
            storage.setCharge(pos, stored);
            remaining -= stored;
        }

        // SF4 HologramOwner on EnergyRegulator: floating net-status readout.
        String text;
        if (net.positions().size() <= 1) {
            text = "Unable to find an Energy Net";
        } else if (demand > supply) {
            text = "- " + com.slimefun.fabric.EnergyFormat.format(demand - supply) + " J ⚡";
        } else {
            text = "+ " + com.slimefun.fabric.EnergyFormat.format(supply - demand) + " J ⚡";
        }
        showStatus(server, net.regulator(), text);
    }

    /** Physical verification for network positions: the registered item's base
     *  block (wall-head variant counts for skulls) must actually occupy the
     *  position — otherwise the registration is a phantom left by /fill,
     *  explosions or pistons and must be reconciled away. */
    public static boolean physicallyPresent(ServerLevel level, BlockPos bp, String registered) {
        var phys = level.getBlockState(bp);
        var def = com.slimefun.fabric.SlimefunItems.get(registered);
        return def != null && def.base() instanceof net.minecraft.world.item.BlockItem bi
                && (phys.is(bi.getBlock())
                        || (bi.getBlock() == Blocks.PLAYER_HEAD && phys.is(Blocks.PLAYER_WALL_HEAD)));
    }

    private static void reconcilePhantom(SlimefunStorage storage, ServerLevel level, String pos) {
        String dim = pos.substring(0, pos.indexOf(';'));
        BlockPos bp = blockPos(pos);
        // hologram entities are keyed off machine state — clear them before the
        // state is wiped or they float forever at the phantom position
        com.slimefun.fabric.Holograms.clear(level, storage.machineState(pos));
        storage.removeBlock(dim, bp.getX(), bp.getY(), bp.getZ());
        storage.removeBlockOwner(dim, bp.getX(), bp.getY(), bp.getZ());
        storage.clearMachineState(pos);
        // charge is keyed by position separately from machine state — without this
        // a machine placed later at the same position inherits the phantom's stale
        // charge, which is how consumer displays read over capacity (456/256)
        storage.clearCharge(pos);
    }

    /**
     * DynaTech degrading mills (upstream WindMill/WaterMill/EggMill). Each generation
     * tick decrements a per-block durability initialized at placement-time default;
     * at zero the mill generates nothing and drops its DEGRADED variant when broken.
     * Wind mills scale output linearly with height (y/maxY), water mills require a
     * waterlogged wall block, egg mills require a dragon egg directly above and
     * decrement durability even when no egg is present (upstream quirk).
     */
    private static long dynatechMill(SlimefunStorage storage, ServerLevel level, String pos, GenCfg g) {
        CompoundTag state = storage.machineState(pos);
        int durability = state.getIntOr("durability", -1);
        if (durability < 0) {
            durability = g.durability();
            state.putInt("durability", durability);
        }
        long energy = 0;
        BlockPos bp = blockPos(pos);
        if (durability > 0) {
            switch (g.kind()) {
                case "windmill" -> {
                    // upstream: round((1 - y/maxY) * min + (y/maxY) * max)
                    int y = Math.max(bp.getY(), 1);
                    float percent = (float) y / (float) level.getMaxY();
                    energy = Math.round((1 - percent) * g.minRate() + percent * g.production());
                }
                case "watermill" -> {
                    // upstream: cobblestone/prismarine wall that is waterlogged
                    var bs = level.getBlockState(bp);
                    boolean wall = bs.is(Blocks.COBBLESTONE_WALL) || bs.is(Blocks.PRISMARINE_WALL);
                    boolean waterlogged = bs.hasProperty(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                            && bs.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
                    if (wall && waterlogged) {
                        energy = g.production();
                    }
                }
                case "eggmill" -> {
                    if (level.getBlockState(bp.above()).is(Blocks.DRAGON_EGG)) {
                        energy = g.production();
                    }
                }
                default -> { }
            }
        }
        // upstream decrements unconditionally on every generation tick — even when
        // the mill produces nothing because the condition (egg/water) is missing
        state.putInt("durability", Math.max(durability - 1, 0));
        return energy;
    }

    /** Degraded-drop lookup for broken mills: id + "_DEGRADED" when the placed mill
     *  exhausted its durability (upstream WaterMill/WindMill/EggMill break handlers). */
    public static String degradedDropFor(SlimefunStorage storage, String pos, String id) {
        GenCfg g = GENERATORS.get(id);
        if (g == null || g.durability() <= 0) {
            return null;
        }
        CompoundTag state = storage.machineState(pos);
        if (state.getIntOr("durability", g.durability()) > 0) {
            return null;
        }
        if (DEGRADED_DROPS == null) {
            DEGRADED_DROPS = loadDegradedDrops();
        }
        String degraded = DEGRADED_DROPS.get(id);
        if (degraded == null) {
            degraded = id + "_DEGRADED";
        }
        return com.slimefun.fabric.SlimefunItems.get(degraded) != null ? degraded : null;
    }

    /** BLOCK_DROP recipe mappings (mill id -> degraded id) loaded from addon data.
     *  Lazily initialized — SlimefunData.recipes is empty at class-load time. */
    private static volatile Map<String, String> DEGRADED_DROPS;

    private static Map<String, String> loadDegradedDrops() {
        Map<String, String> map = new HashMap<>();
        for (var el : com.slimefun.fabric.SlimefunData.recipes) {
            if (!el.isJsonObject()) continue;
            var obj = el.getAsJsonObject();
            if (!obj.has("type") || !"BLOCK_DROP".equals(obj.get("type").getAsString())) continue;
            if (!obj.has("out") || !obj.has("grid") || !obj.get("grid").isJsonArray()) continue;
            for (var g2 : obj.getAsJsonArray("grid")) {
                if (g2.isJsonObject() && g2.getAsJsonObject().has("sf")) {
                    map.put(g2.getAsJsonObject().get("sf").getAsString(), obj.get("out").getAsString());
                    break;
                }
            }
        }
        return map;
    }

    public static long tickGenerator(SlimefunStorage storage, ServerLevel level, String pos, String id) {
        GenCfg g = GENERATORS.get(id);
        // upstream providers that only export their own stored charge
        if (g == null || "buffer".equals(g.kind())) {
            return 0;
        }
        SupremeGeneration supreme = SupremeGeneration.forKind(g.kind());
        if (supreme != null) {
            return supreme.output(level, blockPos(pos), id, g);
        }
        if ("windmill".equals(g.kind()) || "watermill".equals(g.kind()) || "eggmill".equals(g.kind())) {
            return dynatechMill(storage, level, pos, g);
        }
        if ("solar".equals(g.kind())) {
            BlockPos p = blockPos(pos);
            if (g.litexDims()) {
                // upstream LiteXpansion AdvancedSolarPanel.getGeneratingAmount:
                // nether generates at the day rate unconditionally, end at the
                // night rate; overworld uses night rate on storm/thunder/
                // time>=13000/skylight!=15 (checked one block above the panel).
                if (level.dimension().equals(net.minecraft.world.level.Level.NETHER)) {
                    return g.day();
                }
                if (level.dimension().equals(net.minecraft.world.level.Level.END)) {
                    return g.night();
                }
                if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) {
                    return 0;
                }
                long lt = level.getOverworldClockTime() % 24000L;
                boolean litexNight = level.isThundering() || level.isRaining() || lt >= 13000
                        || level.getMaxLocalRawBrightness(p.above()) != 15;
                return litexNight ? g.night() : g.day();
            }
            // SF4 SolarGenerator.getGeneratedOutput: overworld only (the
            // other-dimensions-use-night-energy setting defaults to false),
            // skylight 15, and a fixed day window with no active storm.
            if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
                    || level.getBrightness(LightLayer.SKY, p.above()) < 15) {
                return 0;
            }
            long time = level.getOverworldClockTime() % 24000L;
            boolean day = !level.isRaining() && !level.isThundering()
                    && (time < 12300 || time > 23850);
            return day ? g.day() : g.night();
        }

        // InfinityExpansion GenerationType passive kinds (upstream-verified).
        if ("hydro".equals(g.kind())) {
            // HYDROELECTRIC: generates only when the generator block itself is waterlogged.
            BlockPos p = blockPos(pos);
            var bs = level.getBlockState(p);
            boolean waterlogged = bs.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                    && bs.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
            return waterlogged || bs.getFluidState().is(net.minecraft.tags.FluidTags.WATER) ? g.production() : 0;
        }
        if ("geothermal".equals(g.kind())) {
            // GEOTHERMAL: nether 2x, overworld 1x, other dimensions 0.
            if (level.dimension().equals(net.minecraft.world.level.Level.NETHER)) {
                return g.production() * 2;
            }
            return level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) ? g.production() : 0;
        }
        if ("lunar".equals(g.kind())) {
            // LUNAR: always in nether/end; overworld at night or without skylight.
            if (level.dimension().equals(net.minecraft.world.level.Level.NETHER)
                    || level.dimension().equals(net.minecraft.world.level.Level.END)) {
                return g.production();
            }
            if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) {
                return 0;
            }
            BlockPos p = blockPos(pos);
            long time = level.getOverworldClockTime() % 24000L;
            if (time >= 13000 || level.getMaxLocalRawBrightness(p.above()) < 15) {
                return g.production();
            }
            return 0;
        }
        if ("infinity".equals(g.kind())) {
            // INFINITY: constant generation everywhere.
            return g.production();
        }
        CompoundTag state = storage.machineState(pos);
        if ("HZDysonUplink".equals(g.kind())) {
            if (!state.getBooleanOr("hz_formed", false)) {
                return 0;
            }
            String dim = pos.substring(0, pos.indexOf(';'));
            BlockPos bp = blockPos(pos);
            String owner = storage.blockOwner(dim, bp.getX(), bp.getY(), bp.getZ());
            if (owner.isEmpty()) {
                return 0;
            }
            try {
                return storage.orbitalSails(java.util.UUID.fromString(owner)) * 8_000L;
            } catch (IllegalArgumentException badUuid) {
                return 0;
            }
        }
        if ("HZZeroPointModule".equals(g.kind())) {
            // Horizons ZPMs are fuel-free while charged, decay after a long run,
            // and are rebuilt in place with one qubit rather than burning continuously.
            long zpmCharge = storage.charge(pos);
            if (g.capacity() - zpmCharge < g.production()) {
                return 0;
            }
            int decay = state.getIntOr("zpm_decay", 0);
            if (decay >= ZPM_CHARGE_TICKS) {
                Fuel rebuild = findFuel(state, id);
                if (rebuild == null) {
                    return 0;
                }
                decay = 0;
            }
            state.putInt("zpm_decay", decay + 1);
            return g.production();
        }
        if (("HZPenroseEngine".equals(g.kind()) || "HZWorldEngine".equals(g.kind())
                || "HZCelestialLoom".equals(g.kind()) || "HZOmegaSpire".equals(g.kind())
                || "HZContinuumEngine".equals(g.kind()) || "HZHorizonEngine".equals(g.kind()))
                && !state.getBooleanOr("hz_formed", false)) {
            return 0; // the controller only generates while the megastructure shell is formed
        }
        if ("HZWorldEngine".equals(g.kind())
                && state.getIntOr("hz_ceremony_remaining", 0) > 0) {
            return 0; // during Genesis the 8 G J/t output is diverted into the ceremony
        }
        if ("HZCelestialLoom".equals(g.kind()) && !state.getBooleanOr("hz_frontier_ready", false)) {
            return 0; // outer-End placement alone is inert without crystal resonance
        }
        if ("HZOmegaSpire".equals(g.kind()) && state.getIntOr("hz_void_mass", 0) <= 0) {
            return 0; // check before findFuel: an empty void-mass anchor must not eat fuel
        }
        if ("InfinityReactor".equals(g.kind())) {
            return infinityReactor(state, g);
        }
        if (com.slimefun.fabric.ChemReactions.isRtgKind(g.kind())) {
            return com.slimefun.fabric.ChemReactions.rtgTick(g.kind(), state);
        }
        boolean reactor = "NuclearReactor".equals(g.kind()) || "NetherStarReactor".equals(g.kind());
        int fuelLeft = state.getIntOr("fuelLeft", 0);
        if (fuelLeft <= 0) {
            // buffer-room check must precede fuel consumption — findFuel shrinks
            // the input stack, and returning early after that voided the fuel
            // with no generation (round-32 release blocker)
            long headroom = storage.charge(pos);
            if (g.capacity() - headroom < g.production()) {
                return 0;
            }
            Fuel fuel = findFuel(state, id);
            if (fuel == null) {
                return 0;
            }
            fuelLeft = fuel.seconds() * 2;
            state.putInt("reactor_progress", 0);
            if (fuel.byproduct() != null) {
                pushOutputs(state, List.of(fuel.byproduct().stack()), 6);
            }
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
        // upstream AGenerator.getGeneratedOutput: the fuel operation only
        // progresses when the generator buffer has room for the output — a
        // saturated network pauses the burn instead of wasting fuel.
        long genCharge = storage.charge(pos);
        if (g.capacity() - genCharge < g.production()) {
            return 0;
        }
        if ("HZOmegaSpire".equals(g.kind())) {
            int mass = state.getIntOr("hz_void_mass", 0);
            if (mass <= 0) {
                return 0;
            }
            int burn = state.getIntOr("hz_void_burn", 0) + 1;
            if (burn >= 20) {
                burn = 0;
                state.putInt("hz_void_mass", mass - 1);
            }
            state.putInt("hz_void_burn", burn);
        }
        state.putInt("fuelLeft", fuelLeft - 1);
        return g.production();
    }

    /**
     * InfinityExpansion InfinityReactor: consumes 1 INFINITE_INGOT + 1 VOID_INGOT to
     * start a 196000-tick cycle, then 1 more VOID_INGOT every 32000 ticks; generates
     * constantly while fueled (no coolant, no explosion — unlike NetherStarReactor).
     */
    private static long infinityReactor(CompoundTag state, GenCfg g) {
        int progress = state.getIntOr("ir_progress", 0);
        if (progress <= 0 || progress >= 196000) {
            // cycle start: need one of each ingot
            if (!takeOne(state, "INFINITE_INGOT") ) {
                state.putInt("ir_progress", 0);
                return 0;
            }
            if (!takeOne(state, "VOID_INGOT")) {
                // put the infinity ingot back — upstream consumes both atomically
                giveBack(state, "INFINITE_INGOT");
                state.putInt("ir_progress", 0);
                return 0;
            }
            state.putInt("ir_progress", 1);
            return g.production();
        }
        if (progress % 32000 == 0) {
            if (!takeOne(state, "VOID_INGOT")) {
                return 0; // starved: upstream generates nothing until void refueled
            }
        }
        state.putInt("ir_progress", progress + 1);
        return g.production();
    }

    /** Remove one of the named slimefun item from the input slots. */
    private static boolean takeOne(CompoundTag state, String sfId) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = decodeStack(inv.getCompoundOrEmpty(i));
            if (!stack.isEmpty() && sfId.equals(SlimefunItems.idOf(stack))) {
                stack.shrink(1);
                writeSlot(inv, i, stack);
                state.put("in", inv);
                return true;
            }
        }
        return false;
    }

    private static void giveBack(CompoundTag state, String sfId) {
        ListTag inv = state.getListOrEmpty("in");
        com.slimefun.fabric.crafting.Ingredient ing =
                com.slimefun.fabric.crafting.Ingredient.sf(sfId, 1);
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty() || (sfId.equals(SlimefunItems.idOf(stack)) && stack.getCount() < 64)) {
                ItemStack merged = stack.isEmpty() ? ing.stack() : stack.copy();
                if (!stack.isEmpty()) {
                    merged.grow(1);
                }
                writeSlot(inv, i, merged);
                state.put("in", inv);
                return;
            }
        }
        // no room: drop the refund semantics — extremely unlikely; document via state flag
        state.putBoolean("ir_refund_lost", true);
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

    /** NuclearReactor needs REACTOR_COOLANT_CELL (upstream id typo);
     *  NetherStarReactor needs NETHER_ICE_COOLANT_CELL. */
    private static boolean consumeCoolant(CompoundTag state, boolean netherStar) {
        String want = netherStar ? "NETHER_ICE_COOLANT_CELL" : "REACTOR_COOLANT_CELL";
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

    private static Fuel findFuel(CompoundTag state, String genId) {
        ListTag inv = state.getListOrEmpty("in");
        List<Fuel> fuels = fuelsFor(genId);
        boolean chipping = "ChippingGenerator".equals(GENERATORS.get(genId).kind());
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            if (chipping) {
                int duration = stack.getMaxDamage() - stack.getDamageValue();
                if (!stack.has(DataComponents.MAX_DAMAGE) || stack.has(DataComponents.UNBREAKABLE)
                        || duration <= 0) {
                    continue;
                }
                stack.shrink(1);
                writeSlot(inv, i, stack);
                state.put("in", inv);
                return new Fuel(null, null, null, duration);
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

    public static boolean tickMachine(SlimefunStorage storage, ServerLevel level, String pos, String id,
            MachineCfg cfg) {
        return tickMachine(storage, level, pos, id, cfg, true);
    }

    private static boolean tickMachine(SlimefunStorage storage, ServerLevel level, String pos, String id,
            MachineCfg cfg, boolean powered) {
        // These block tickers spend their local buffer independently of their EnergyNet.
        if (TranscendenceMachines.isConsumer(id) || SELF_TICKING.contains(id)) {
            return false;
        }
        CompoundTag state = storage.machineState(pos);
        if ("ELECTRIC_GOLD_REFINERY".equals(id)) {
            return com.slimefun.fabric.FoxyProduction.tickRefinery(storage, state, powered);
        }
        if (SupremeMechanics.isQuarry(id)) {
            return SupremeMechanics.tick(storage, level, pos, id, cfg.speed());
        }
        if (com.slimefun.fabric.addons.GeneticChickengineering.ownsMachine(id)) {
            return !com.slimefun.fabric.SlimefunItems.disabledFor(level.getServer(), id)
                    && com.slimefun.fabric.addons.GeneticChickengineering.tickMachine(
                    storage, level, blockPos(pos), id, cfg, state);
        }
        if (com.slimefun.fabric.ChemReactions.isMachine(id)) {
            return com.slimefun.fabric.ChemReactions.tick(id, state, level.getRandom());
        }
        // Upstream-special-only machines are not recipe-driven; their typed
        // recipes in data are guide displays. Matching them as machine recipes
        // would consume inputs before the special logic runs.
        String cls = classOf(id);
        boolean growthChamber = "DynaTechGrowthChamber".equals(cls);
        int active = state.getIntOr("active", -1);
        if (MachineSpecials.isCoreTimed(id) && active < 0) {
            return MachineSpecials.tickCoreTimed(storage, level, pos, id, cls, cfg.speed(), state, powered);
        }
        if (SupremeMobTechCards.isSupremeMachine(id) && active < 0) {
            if (SupremeMobTechMenu.kindOf(id) != SupremeMobTechMenu.Kind.MOB_COLLECTOR) {
                storage.touchMachines();
                return SupremeMobTechCards.tickTechMachine(id, state, powered);
            }
            return (powered || !SupremeMobTechCards.requiresPower(id, state))
                    && MachineSpecials.tick(storage, level, pos, id, cfg, state);
        }
        if (!powered) {
            return false;
        }
        // Upstream-special-only machines have guide-display recipes in data;
        // the generic recipe engine must not intercept them before MachineSpecials runs.
        if (isSpecialOnlyClass(cls)) {
            return MachineSpecials.tick(storage, level, pos, id, cfg, state);
        }

        if (active >= 0) {
            List<MRecipe> recipes = recipesFor(id);
            List<SavedOutput> outputs = readJobSnapshot(state);
            int seconds;
            int chance;
            if (outputs.isEmpty()) {
                // Jobs saved before recipe snapshots existed only carry the list index.
                if (active >= recipes.size()) {
                    state.putInt("active", -1);
                    return false;
                }
                MRecipe legacy = recipes.get(active);
                seconds = legacy.seconds();
                chance = legacy.chance();
                for (Ingredient output : legacy.out()) {
                    outputs.add(new SavedOutput(output.stack(), output.weight()));
                }
            } else {
                seconds = state.getIntOr("job_seconds", 0);
                chance = state.getIntOr("job_chance", 100);
            }
            // upstream registerRecipe(seconds) — the extraction copies the SECONDS
            // constructor argument raw (verified: furnace 4, carbon press 15,
            // bullet press 10, boominator 600 all match upstream call sites).
            // MachineRecipe doubles seconds into slimefun-tick targets and progress
            // advances by machine speed per tick, so completion is at
            // seconds*2 slimefun ticks accumulated at speed-per-tick.
            int target = state.getIntOr("apiary_seconds", seconds) * 2;
            if (growthChamber) target /= cfg.speed();
            state.putInt("progress_max", target);
            int progress = state.getIntOr("progress", 0);
            if (!growthChamber) progress += cfg.speed();
            if (progress >= target) {
                // upstream supreme TechMutation chance recipes: failure consumes inputs,
                // produces nothing (upgradeLuck tier multiplier handled via cfg.speed-independent luck)
                if (chance < 100) {
                    int effChance = chance * luckOf(id);
                    if (level.getRandom().nextInt(100) >= Math.min(100, effChance)) {
                        state.putInt("progress", 0);
                        state.putInt("active", -1);
                        clearJobSnapshot(state);
                        return true;
                    }
                }
                // upstream supreme weighted outputs: exactly one output is chosen
                // weighted-random per craft when weights are present
                boolean weighted = outputs.stream().anyMatch(o -> o.weight() > 0);
                List<ItemStack> results = new ArrayList<>();
                if (weighted) {
                    int total = outputs.stream().mapToInt(o -> Math.max(o.weight(), 0)).sum();
                    int roll = total > 0 ? level.getRandom().nextInt(total) : 0;
                    int acc = 0;
                    for (SavedOutput out : outputs) {
                        acc += Math.max(out.weight(), 0);
                        if (roll < acc) {
                            results.add(out.stack().copy());
                            break;
                        }
                    }
                } else {
                    for (SavedOutput out : outputs) {
                        results.add(out.stack().copy());
                    }
                }
                // Keep the job active until the whole batch can be committed.
                var mobTechKind = SupremeMobTechMenu.kindOf(id);
                int outputSlots = mobTechKind == null ? 6 : SupremeMobTechMenu.outputCount(mobTechKind);
                if (!pushOutputs(state, results, outputSlots)) {
                    return true; // stay active at full progress; re-checked next tick
                }
                state.putInt("progress", 0);
                state.putInt("active", -1);
                clearJobSnapshot(state);
            } else {
                state.putInt("progress", growthChamber ? progress + 1 : progress);
            }
            return true;
        }

        // Find the most-demanding recipe matching the input slots (multiset match)
        // so no subset recipe can shadow a multi-ingredient or higher-count recipe,
        // without reordering recipesFor(id) (which preserves saved 'active' indices).
        List<ItemStack> ins = inputStacks(state);
        List<MRecipe> recipes = recipesFor(id);
        int bestIdx = -1;
        int bestTotal = -1;
        int bestCount = -1;
        for (int r = 0; r < recipes.size(); r++) {
            MRecipe recipe = recipes.get(r);
            if (matchesMultiset(recipe.in(), ins)) {
                int total = 0;
                for (Ingredient in : recipe.in()) total += in.count();
                if (total > bestTotal || (total == bestTotal && recipe.in().size() > bestCount)) {
                    bestIdx = r;
                    bestTotal = total;
                    bestCount = recipe.in().size();
                }
            }
        }
        if (bestIdx >= 0) {
            MRecipe recipe = recipes.get(bestIdx);
            if ((growthChamber || id.endsWith("MINERALIZED_APIARY"))
                    && !pushOutputs(state.copy(), recipe.out().stream().map(Ingredient::stack).toList(), 6)) {
                return false;
            }
            consumeInputs(state, recipe.in());
            state.putInt("active", bestIdx);
            writeJobSnapshot(state, recipe);
            state.putInt("progress", 0);
            if (id.endsWith("MINERALIZED_APIARY")) {
                state.putInt("apiary_seconds", apiarySeconds(level, pos, recipe.seconds()));
            }
            return !growthChamber;
        }

        // Machines whose recipes aren't in tables.
        return MachineSpecials.tick(storage, level, pos, id, cfg, state);
    }

    public static boolean matchesMultiset(List<Ingredient> want, List<ItemStack> have) {
        // count-aware multiset matching aggregated across slots: a recipe ingredient
        // requiring N items must not match smaller or split stacks totalling less —
        // otherwise multi-count recipes (supreme tier upgrades, claytech rocket parts)
        // craft nearly free. Repeated entries draw from the same stacks, as in
        // consumeInputs and upstream Supreme GenericMachine#matchingRecipe.
        int[] left = have.stream().mapToInt(ItemStack::getCount).toArray();
        for (Ingredient w : want) {
            int needed = w.count();
            for (int i = 0; i < left.length && needed > 0; i++) {
                if (left[i] > 0 && w.matchesIgnoreCount(have.get(i))) {
                    int take = Math.min(needed, left[i]);
                    left[i] -= take;
                    needed -= take;
                }
            }
            if (needed > 0) {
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
    public static final int ZPM_CHARGE_TICKS = 4096;
    private static final java.util.regex.Pattern ZPM_LORE = java.util.regex.Pattern.compile(
            "Zero-point charge: (\\d+) / " + ZPM_CHARGE_TICKS);

    /** Reads the ZPM's vanilla-visible remaining charge lore; full when absent. */
    public static int zeroPointRemaining(net.minecraft.world.item.ItemStack stack) {
        var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore != null) {
            for (net.minecraft.network.chat.Component line : lore.lines()) {
                var matcher = ZPM_LORE.matcher(line.getString());
                if (matcher.matches()) {
                    return Integer.parseInt(matcher.group(1));
                }
            }
        }
        return ZPM_CHARGE_TICKS;
    }

    /** Writes the ZPM's remaining charge solely into visible lore (vanilla-client rule). */
    public static void writeZeroPointRemaining(net.minecraft.world.item.ItemStack stack, int remaining) {
        remaining = Math.max(0, Math.min(ZPM_CHARGE_TICKS, remaining));
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore != null) {
            lines.addAll(lore.lines());
        }
        net.minecraft.network.chat.Component line = net.minecraft.network.chat.Component.literal(
                "Zero-point charge: " + remaining + " / " + ZPM_CHARGE_TICKS).withColor(0xAA00FF);
        boolean replaced = false;
        for (int i = 0; i < lines.size(); i++) {
            if (ZPM_LORE.matcher(lines.get(i).getString()).matches()) {
                lines.set(i, line);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            lines.add(line);
        }
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
    }

    /** ZPM drops carry their decay visibly on the item, so moving one cannot reset it. */
    public static net.minecraft.world.item.ItemStack decorateZeroPointDrop(
            net.minecraft.world.item.ItemStack drop, CompoundTag state) {
        int decay = state == null ? 0 : state.getIntOr("zpm_decay", 0);
        if (decay > 0) {
            writeZeroPointRemaining(drop, ZPM_CHARGE_TICKS - decay);
        }
        return drop;
    }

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
            int needed = w.count();
            for (int i = 0; i < inv.size() && needed > 0; i++) {
                ItemStack s = decodeStack(inv.getCompoundOrEmpty(i));
                if (!s.isEmpty() && w.matchesIgnoreCount(s)) {
                    int take = Math.min(needed, s.getCount());
                    s.shrink(take);
                    needed -= take;
                    writeSlot(inv, i, s);
                }
            }
        }
        state.put("in", inv);
    }

    private static boolean pushOutputs(CompoundTag state, List<ItemStack> stacks, int outputSlots) {
        ListTag out = state.getListOrEmpty("out").copy();
        for (ItemStack stack : stacks) {
            if (insertOutput(out, stack, outputSlots) > 0) return false;
        }
        state.put("out", out);
        return true;
    }

    /** Merge into matching stacks first, then empty slots. Returns the number left over. */
    public static int insertOutput(ListTag out, ItemStack stack, int slots) {
        int remaining = stack.getCount();
        for (int i = 0; i < Math.min(slots, out.size()) && remaining > 0; i++) {
            ItemStack cur = decodeStack(out.getCompoundOrEmpty(i));
            if (cur.isEmpty() || !ItemStack.isSameItemSameComponents(cur, stack)) continue;
            int added = Math.min(remaining, stack.getMaxStackSize() - cur.getCount());
            if (added <= 0) continue;
            writeSlot(out, i, stack.copyWithCount(cur.getCount() + added));
            remaining -= added;
        }
        for (int i = 0; i < slots && remaining > 0; i++) {
            if (!decodeStack(out.getCompoundOrEmpty(i)).isEmpty()) continue;
            int added = Math.min(remaining, stack.getMaxStackSize());
            writeSlot(out, i, stack.copyWithCount(added));
            remaining -= added;
        }
        return remaining;
    }

    // ---------------- helpers ----------------

    public static BlockPos blockPos(String key) {
        // indexOf parsing: this runs per machine per slimefun tick, so the
        // former substring+split String[] allocation showed up in jstack samples
        int s0 = key.indexOf(';');
        int s1 = key.indexOf(';', s0 + 1);
        int s2 = key.indexOf(';', s1 + 1);
        int s3 = key.indexOf(';', s2 + 1);
        return new BlockPos(
                Integer.parseInt(key.substring(s0 + 1, s1)),
                Integer.parseInt(key.substring(s1 + 1, s2)),
                Integer.parseInt(s3 < 0 ? key.substring(s2 + 1) : key.substring(s2 + 1, s3)));
    }

    public static String posKey(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        return com.slimefun.fabric.ChunkGate.levelFor(server, key);
    }

    // Menus query decodeStack for every slot on every player tick; the codec
    // parse is expensive enough to send the server into a tick catch-up spiral
    // (100% CPU, build hangs). Memoize on the tag's content hash and hand out
    // copies so callers can't corrupt the shared instance.
    // keyed by the identity hash of the state tag; machine writes always encode
    // fresh tag objects, so a repeated decode of the SAME tag object is safe to
    // serve from cache. entries store the tag reference to rule out collisions.
    private static final java.util.concurrent.ConcurrentHashMap<Integer, Object[]> DECODE_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static ItemStack decodeStack(CompoundTag tag) {
        if (tag.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int hash = System.identityHashCode(tag);
        Object[] hit = DECODE_CACHE.get(hash);
        if (hit != null && hit[0] == tag) {
            return ((ItemStack) hit[1]).copy();
        }
        ItemStack decoded = ItemStackNbt.decode(tag).orElse(ItemStack.EMPTY);
        if (!decoded.isEmpty()) {
            if (com.slimefun.fabric.LegacyCompat.normalizeStack(decoded)) {
                CompoundTag migrated = encodeStack(decoded);
                for (String key : java.util.List.copyOf(tag.keySet())) {
                    tag.remove(key);
                }
                migrated.forEach((key, value) -> tag.put(key, value));
            }
            if (DECODE_CACHE.size() > 8192) {
                DECODE_CACHE.clear();
            }
            DECODE_CACHE.put(hash, new Object[] {tag, decoded.copy()});
        }
        return decoded;
    }

    public static CompoundTag encodeStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        return ItemStackNbt.encode(stack).orElseGet(CompoundTag::new);
    }

    public static void writeSlot(ListTag list, int i, ItemStack stack) {
        while (list.size() <= i) {
            list.add(new CompoundTag());
        }
        list.set(i, encodeStack(stack));
    }

    private Electric() {}
}
