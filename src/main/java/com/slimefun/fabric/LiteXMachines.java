package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * LiteXpansion's custom electric machines, ported from upstream machine classes.
 *
 * <p>Unlike the generic recipe-table runtime, these machines keep an internal
 * charge buffer filled by LiteXGen's EnergyNet slice and consume charge in their
 * own block tickers. The odd upstream details are deliberate:</p>
 *
 * <ul>
 *   <li>Recycler: one item at a time, ten progress steps, one scrap output;
 *       the completion tick also draws power.</li>
 *   <li>Mass Fabricator: consumes one scrap on each of 200 progress ticks;
 *       completion needs yet another powered tick and (upstream quirk) at
 *       least one scrap still present in an input slot.</li>
 *   <li>Macerator, Converter and Rubber Synthesizer use AContainer timing:
 *       starting an operation is free, each progress tick draws power, and
 *       the completion tick draws power too.</li>
 * </ul>
 *
 * <p>LiteXpansion has no Thermal Centrifuge implementation upstream.</p>
 *
 * <p>Wiring needed by the integrator: invoke
 * {@code new LiteXMachines().onInitialize()} after {@code Electric.register()}.</p>
 */
public final class LiteXMachines implements ModInitializer {

    public static final String RECYCLER = "SCRAP_MACHINE";
    public static final String MASS_FABRICATOR = "MASS_FABRICATOR_MACHINE";
    public static final String RUBBER_SYNTHESIZER = "RUBBER_SYNTHESIZER";
    public static final String MACERATOR = "MACERATOR";
    public static final String CONVERTER = "CONVER";

    private static final Set<String> MACHINE_IDS = Set.of(
            RECYCLER, MASS_FABRICATOR, RUBBER_SYNTHESIZER, MACERATOR, CONVERTER);

    /** Upstream default energy consumption doubled by options.nerf-other-addons=true. */
    private static final Map<String, Integer> ENERGY = Map.of(
            RECYCLER, 400,
            MASS_FABRICATOR, 33_332,
            RUBBER_SYNTHESIZER, 1_538,
            MACERATOR, 1_538,
            CONVERTER, 1_538);

    /** Upstream capacities; note integer arithmetic: 20_000 / 26 = 769. */
    private static final Map<String, Integer> CAPACITY = Map.of(
            RECYCLER, 600,
            MASS_FABRICATOR, 49_998,
            RUBBER_SYNTHESIZER, 3_845,
            MACERATOR, 3_845,
            CONVERTER, 3_845);

    private static final int RECYCLER_PROGRESS = 10;
    private static final int MASS_PROGRESS = 200;

    private record MRecipe(int seconds, List<Ingredient> in, List<Ingredient> out) {}

    private static final Map<String, List<MRecipe>> RECIPE_CACHE = new HashMap<>();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                tick(server);
            }
        });
    }

    public static boolean isLiteXMachine(String id) {
        return MACHINE_IDS.contains(id);
    }

    public static int capacity(String id) {
        return CAPACITY.getOrDefault(id, 0);
    }

    public static int energyConsumption(String id) {
        return ENERGY.getOrDefault(id, 0);
    }

    /** Finds and ticks every placed LiteXpansion custom machine. */
    public static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (Map.Entry<String, String> entry : storage.blockMap().entrySet()) {
            String id = entry.getValue();
            if (!isLiteXMachine(id) || !Addons.isEnabled("litexpansion")
                    || SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.isLoaded(pos) || !id.equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            tickMachine(storage, entry.getKey(), id);
        }
    }

    /** One upstream Slimefun tick (0.5 seconds) of one machine. */
    public static boolean tickMachine(SlimefunStorage storage, String key, String id) {
        CompoundTag state = storage.machineState(key);
        boolean worked = switch (id) {
            case RECYCLER -> tickRecycler(storage, key, state);
            case MASS_FABRICATOR -> tickMassFabricator(storage, key, state);
            case MACERATOR -> tickContainer(storage, key, state, "LiteXMacerator");
            case CONVERTER -> tickContainer(storage, key, state, "LiteXConverter");
            case RUBBER_SYNTHESIZER -> tickContainer(storage, key, state, "LiteXRubberSynthesizer");
            default -> false;
        };
        if (worked) {
            storage.touchMachines();
        }
        return worked;
    }

    /** Data table key for the machine recipes consumed by this runtime. */
    public static List<MRecipe> recipes(String tableKey) {
        return RECIPE_CACHE.computeIfAbsent(tableKey, LiteXMachines::loadRecipes);
    }

    /** Recipe-table size for tests and lint diagnostics. */
    public static int recipeCount(String tableKey) {
        return recipes(tableKey).size();
    }

    private static List<MRecipe> loadRecipes(String tableKey) {
        JsonObject tables = SlimefunData.electric.getAsJsonObject("machineRecipes");
        if (tables == null || !tables.has(tableKey)) {
            return List.of();
        }
        List<MRecipe> out = new ArrayList<>();
        for (JsonElement element : tables.getAsJsonArray(tableKey)) {
            JsonObject recipe = element.getAsJsonObject();
            List<Ingredient> in = ingredients(recipe.getAsJsonArray("in"));
            List<Ingredient> output = ingredients(recipe.getAsJsonArray("out"));
            if (!in.isEmpty() && !output.isEmpty() && recipe.has("seconds")) {
                out.add(new MRecipe(recipe.get("seconds").getAsInt(), in, output));
            }
        }
        return List.copyOf(out);
    }

    private static List<Ingredient> ingredients(com.google.gson.JsonArray array) {
        List<Ingredient> out = new ArrayList<>();
        for (JsonElement element : array) {
            Ingredient ingredient = Ingredient.parse(element.getAsJsonObject());
            if (ingredient != null) {
                out.add(ingredient);
            }
        }
        return out;
    }

    /** Integrator/test hook after reloading addon data. */
    public static void reloadRecipes() {
        RECIPE_CACHE.clear();
    }

    // ---------------- Recycler ----------------

    /**
     * Upstream Recycler.tick. Any non-empty input item is valid. Starting a
     * recipe consumes one item immediately; ten progress increments follow;
     * the completion tick draws power as well and produces one SCRAP.
     */
    private static boolean tickRecycler(SlimefunStorage storage, String key, CompoundTag state) {
        ItemStack scrap = SlimefunItems.stack("SCRAP");
        if (!fitsInOutput(state, 0, scrap)) {
            return false;
        }
        // Upstream has exactly one Recycler input slot, unlike the two-input
        // AContainer/MassFabricator layouts.
        ListTag recyclerInput = state.getListOrEmpty("in");
        int input = !recyclerInput.isEmpty()
                && !Electric.decodeStack(recyclerInput.getCompoundOrEmpty(0)).isEmpty() ? 0 : -1;
        if (input < 0) {
            return false;
        }

        int progress = state.contains("lx_progress") ? state.getIntOr("lx_progress", -1) : -1;
        if (progress == -1) {
            if (!takeCharge(storage, key, RECYCLER)) {
                return false;
            }
            consumeOne(state, input);
            state.putInt("lx_progress", 0);
            state.putInt("progress", 0);
            state.putInt("progress_max", RECYCLER_PROGRESS);
            return true;
        }
        if (!takeCharge(storage, key, RECYCLER)) {
            return false;
        }
        if (progress == RECYCLER_PROGRESS) {
            pushIntoOutput(state, 0, scrap);
            state.remove("lx_progress");
            state.putInt("progress", 0);
        } else {
            progress++;
            state.putInt("lx_progress", progress);
            state.putInt("progress", progress);
            state.putInt("progress_max", RECYCLER_PROGRESS);
        }
        return true;
    }

    // ---------------- Mass Fabricator ----------------

    /**
     * Upstream MassFabricator.tick. Scrap is consumed continuously, once per
     * powered progress tick, until progress reaches 200. Completion happens on
     * a later powered tick. Faithful to upstream, completion is still gated by
     * the presence of at least one scrap even though that scrap is not consumed.
     */
    private static boolean tickMassFabricator(SlimefunStorage storage, String key, CompoundTag state) {
        ItemStack uu = SlimefunItems.stack("UU_MATTER");
        if (!fitsInOutput(state, 0, uu)) {
            return false;
        }
        int input = findInput(state, stack -> "SCRAP".equals(SlimefunItems.idOf(stack)));
        if (input < 0) {
            return false;
        }
        if (!takeCharge(storage, key, MASS_FABRICATOR)) {
            return false;
        }

        int progress = state.getIntOr("lx_progress", 0);
        state.putInt("progress_max", MASS_PROGRESS);
        if (progress != MASS_PROGRESS) {
            consumeOne(state, input);
            progress++;
            state.putInt("lx_progress", progress);
            state.putInt("progress", progress);
        } else {
            pushIntoOutput(state, 0, uu);
            state.remove("lx_progress");
            state.putInt("progress", 0);
        }
        return true;
    }

    // ---------------- AContainer-style machines ----------------

    /**
     * AContainer tick semantics used by Macerator, Converter and
     * RubberSynthesizer: operation startup consumes inputs but no energy;
     * progress and completion ticks each consume energy. Recipes and their
     * upstream second counts live in electric.machineRecipes.
     */
    private static boolean tickContainer(SlimefunStorage storage, String key,
            CompoundTag state, String tableKey) {
        List<MRecipe> recipes = recipes(tableKey);
        int active = state.getIntOr("lx_active", -1);
        if (active >= 0) {
            if (active >= recipes.size()) {
                state.putInt("lx_active", -1);
                state.putInt("progress", 0);
                return false;
            }
            String machineId = machineId(key, storage);
            if (!takeCharge(storage, key, machineId)) {
                return false;
            }
            MRecipe recipe = recipes.get(active);
            int total = recipe.seconds() * 2;
            int progress = state.getIntOr("lx_progress", 0);
            state.putInt("progress_max", total);
            if (progress >= total) {
                for (Ingredient output : recipe.out()) {
                    pushOutputAContainer(state, output.stack());
                }
                state.putInt("lx_active", -1);
                state.putInt("lx_progress", 0);
                state.putInt("progress", 0);
            } else {
                progress++;
                state.putInt("lx_progress", progress);
                state.putInt("progress", progress);
            }
            return true;
        }

        ListTag inv = state.getListOrEmpty("in");
        for (int r = 0; r < recipes.size(); r++) {
            MRecipe recipe = recipes.get(r);
            if (!matchesInputs(recipe.in(), inv) || !fitsOutputs(state, recipe.out(), 2)) {
                continue;
            }
            consumeInputs(state, recipe.in());
            state.putInt("lx_active", r);
            state.putInt("lx_progress", 0);
            state.putInt("progress", 0);
            state.putInt("progress_max", recipe.seconds() * 2);
            return true;
        }
        return false;
    }

    /** The block id is needed only to select the correct upstream energy constant. */
    private static String machineId(String key, SlimefunStorage storage) {
        String dim = key.substring(0, key.indexOf(';'));
        BlockPos pos = Electric.blockPos(key);
        String id = storage.idAt(dim, pos.getX(), pos.getY(), pos.getZ());
        return id == null ? "" : id;
    }

    // ---------------- inventory helpers ----------------

    private static int findInput(CompoundTag state, java.util.function.Predicate<ItemStack> predicate) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < Math.min(2, inv.size()); i++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (predicate.test(stack)) {
                return i;
            }
        }
        return -1;
    }

    private static void consumeOne(CompoundTag state, int slot) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
        stack.shrink(1);
        LiteXGen.writeSlot(inv, slot, stack);
        state.put("in", inv);
    }

    private static boolean matchesInputs(List<Ingredient> ingredients, ListTag inv) {
        boolean[] used = new boolean[Math.min(2, inv.size())];
        for (Ingredient ingredient : ingredients) {
            boolean found = false;
            for (int i = 0; i < used.length; i++) {
                ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (!used[i] && ingredient.matches(stack)) {
                    used[i] = true;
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

    private static void consumeInputs(CompoundTag state, List<Ingredient> ingredients) {
        ListTag inv = state.getListOrEmpty("in");
        for (Ingredient ingredient : ingredients) {
            for (int i = 0; i < Math.min(2, inv.size()); i++) {
                ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (!stack.isEmpty() && ingredient.matches(stack)) {
                    stack.shrink(ingredient.count());
                    LiteXGen.writeSlot(inv, i, stack);
                    break;
                }
            }
        }
        state.put("in", inv);
    }

    /** Upstream custom machines have one output slot. */
    private static boolean fitsInOutput(CompoundTag state, int slot, ItemStack output) {
        ListTag out = state.getListOrEmpty("out");
        ItemStack current = slot < out.size()
                ? Electric.decodeStack(out.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
        if (current.isEmpty()) {
            return true;
        }
        return ItemStack.isSameItemSameComponents(current, output)
                && current.getCount() + output.getCount() <= current.getMaxStackSize();
    }

    private static void pushIntoOutput(CompoundTag state, int slot, ItemStack output) {
        ListTag out = state.getListOrEmpty("out");
        ItemStack current = slot < out.size()
                ? Electric.decodeStack(out.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
        if (current.isEmpty()) {
            LiteXGen.writeSlot(out, slot, output.copy());
        } else if (ItemStack.isSameItemSameComponents(current, output)
                && current.getCount() + output.getCount() <= current.getMaxStackSize()) {
            current.grow(output.getCount());
            LiteXGen.writeSlot(out, slot, current);
        }
        state.put("out", out);
    }

    /** Simulates whether every result fits into the two upstream AContainer output slots. */
    private static boolean fitsOutputs(CompoundTag state, List<Ingredient> outputs, int slots) {
        ItemStack[] simulated = new ItemStack[slots];
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < slots; i++) {
            simulated[i] = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)).copy() : ItemStack.EMPTY;
        }
        for (Ingredient ingredient : outputs) {
            ItemStack needed = ingredient.stack();
            int remaining = needed.getCount();
            for (int i = 0; i < slots && remaining > 0; i++) {
                ItemStack current = simulated[i];
                if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, needed)
                        && current.getCount() < current.getMaxStackSize()) {
                    int moved = Math.min(remaining, current.getMaxStackSize() - current.getCount());
                    current.grow(moved);
                    remaining -= moved;
                }
            }
            for (int i = 0; i < slots && remaining > 0; i++) {
                if (simulated[i].isEmpty()) {
                    int moved = Math.min(remaining, needed.getMaxStackSize());
                    ItemStack placed = needed.copy();
                    placed.setCount(moved);
                    simulated[i] = placed;
                    remaining -= moved;
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    /** Pushes into the two upstream AContainer output slots (24/25 in the standard GUI). */
    private static void pushOutputAContainer(CompoundTag state, ItemStack output) {
        ListTag out = state.getListOrEmpty("out");
        int remaining = output.getCount();
        for (int i = 0; i < 2 && remaining > 0; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, output)
                    && current.getCount() < current.getMaxStackSize()) {
                int moved = Math.min(remaining, current.getMaxStackSize() - current.getCount());
                current.grow(moved);
                remaining -= moved;
                LiteXGen.writeSlot(out, i, current);
            }
        }
        for (int i = 0; i < 2 && remaining > 0; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                int moved = Math.min(remaining, output.getMaxStackSize());
                ItemStack placed = output.copy();
                placed.setCount(moved);
                remaining -= moved;
                LiteXGen.writeSlot(out, i, placed);
            }
        }
        state.put("out", out);
    }

    // ---------------- charge / position helpers ----------------

    private static boolean takeCharge(SlimefunStorage storage, String key, String id) {
        int energy = energyConsumption(id);
        int charge = storage.charge(key);
        if (charge < energy) {
            return false;
        }
        storage.setCharge(key, charge - energy);
        return true;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        try {
            return server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, Identifier.parse(dim)));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
