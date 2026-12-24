package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Upstream SlimeTinker smeltery data and tank logic: melting recipes derived
 * from material forms, alloy recipes, and cast/die casting recipes, all
 * extracted from the upstream TinkerMaterial definitions into
 * tinker_smeltery.json. Tank state lives in machineState NBT (lava level +
 * insertion-ordered metal map), matching upstream BlockStorage persistence.
 */
public final class TinkerSmeltery {

    public static final int LAVA_MAX = 1000;
    public static final int LAVA_PER_BUCKET = 250;
    public static final int METALS_MAX = 1000;

    public record MeltResult(String metal, int amount) {}
    public record CastRecipe(int amount, boolean burns, Map<String, String> outputs) {}

    private static final Map<String, MeltResult> MELTING = new LinkedHashMap<>();
    private static final Map<String, Map<String, Integer>> ALLOYS = new LinkedHashMap<>();
    private static final Map<String, CastRecipe> CASTS = new LinkedHashMap<>();
    private static boolean loaded;

    private TinkerSmeltery() {}

    public static void init() {
        if (loaded) {
            return;
        }
        loaded = true;
        try (InputStream in = TinkerSmeltery.class.getResourceAsStream("/slimefun/tinker_smeltery.json")) {
            if (in == null) {
                SlimefunMod.LOGGER.warn("tinker_smeltery.json missing");
                return;
            }
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in)).getAsJsonObject();
            for (var entry : root.getAsJsonObject("melting").entrySet()) {
                var obj = entry.getValue().getAsJsonObject();
                MELTING.put(entry.getKey(), new MeltResult(
                        obj.get("metal").getAsString(), obj.get("amount").getAsInt()));
            }
            for (var entry : root.getAsJsonObject("alloys").entrySet()) {
                Map<String, Integer> inputs = new LinkedHashMap<>();
                for (var in2 : entry.getValue().getAsJsonObject().entrySet()) {
                    inputs.put(in2.getKey(), in2.getValue().getAsInt());
                }
                ALLOYS.put(entry.getKey(), inputs);
            }
            for (var entry : root.getAsJsonObject("casts").entrySet()) {
                var obj = entry.getValue().getAsJsonObject();
                Map<String, String> outputs = new LinkedHashMap<>();
                for (var out : obj.getAsJsonObject("outputs").entrySet()) {
                    outputs.put(out.getKey(), out.getValue().getAsString());
                }
                CASTS.put(entry.getKey(), new CastRecipe(
                        obj.get("amount").getAsInt(), obj.get("burns").getAsBoolean(), outputs));
            }
            SlimefunMod.LOGGER.info("Tinker smeltery: {} melts, {} alloys, {} casts",
                    MELTING.size(), ALLOYS.size(), CASTS.size());
        } catch (Exception e) {
            SlimefunMod.LOGGER.error("Failed to load tinker_smeltery.json", e);
        }
    }

    /** Validation for DataLint: every sf: reference must resolve to a real item. */
    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (String key : MELTING.keySet()) {
            if (!resolvable(key)) {
                errors.add("melting input " + key + " does not resolve to a registered item");
            }
        }
        for (var entry : CASTS.entrySet()) {
            if (!resolvable(entry.getKey())) {
                errors.add("cast input " + entry.getKey() + " does not resolve to a registered item");
            }
            for (var out : entry.getValue().outputs().entrySet()) {
                if (!TinkerMaterials.isMaterial(out.getKey())) {
                    errors.add("cast " + entry.getKey() + " output metal " + out.getKey() + " is not a material");
                }
                if (!resolvable(out.getValue())) {
                    errors.add("cast " + entry.getKey() + " output " + out.getValue()
                            + " does not resolve to a registered item");
                }
            }
        }
        for (var entry : ALLOYS.entrySet()) {
            if (!TinkerMaterials.isMaterial(entry.getKey())) {
                errors.add("alloy output " + entry.getKey() + " is not a material");
            }
            for (String input : entry.getValue().keySet()) {
                if (!TinkerMaterials.isMaterial(input)) {
                    errors.add("alloy " + entry.getKey() + " input " + input + " is not a material");
                }
            }
        }
        for (MeltResult melt : MELTING.values()) {
            if (!TinkerMaterials.isMaterial(melt.metal())) {
                errors.add("melt metal " + melt.metal() + " is not a material");
            }
        }
        return errors;
    }

    private static boolean resolvable(String ref) {
        if (ref.startsWith("mc:")) {
            String id = ref.substring(3).toLowerCase(java.util.Locale.ROOT);
            return BuiltInRegistries.ITEM.containsKey(
                    net.minecraft.resources.Identifier.withDefaultNamespace(id));
        }
        return SlimefunItems.get(ref.substring(3)) != null;
    }

    private static String refOf(ItemStack stack) {
        String sf = SlimefunItems.idOf(stack);
        if (sf != null && MELTING.containsKey("sf:" + sf)) {
            return "sf:" + sf;
        }
        if (sf != null && CASTS.containsKey("sf:" + sf)) {
            return "sf:" + sf;
        }
        if (sf == null) {
            String mc = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                    .toUpperCase(java.util.Locale.ROOT);
            return "mc:" + mc;
        }
        String mc = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                .toUpperCase(java.util.Locale.ROOT);
        return "mc:" + mc;
    }

    public static MeltResult meltOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String sf = SlimefunItems.idOf(stack);
        if (sf != null) {
            MeltResult result = MELTING.get("sf:" + sf);
            if (result != null) {
                return result;
            }
        }
        String mc = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                .toUpperCase(java.util.Locale.ROOT);
        return MELTING.get("mc:" + mc);
    }

    public static CastRecipe castOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String sf = SlimefunItems.idOf(stack);
        if (sf != null) {
            CastRecipe result = CASTS.get("sf:" + sf);
            if (result != null) {
                return result;
            }
        }
        String mc = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                .toUpperCase(java.util.Locale.ROOT);
        return CASTS.get("mc:" + mc);
    }

    public static ItemStack resolveOutput(String ref) {
        if (ref.startsWith("mc:")) {
            String id = ref.substring(3).toLowerCase(java.util.Locale.ROOT);
            var item = BuiltInRegistries.ITEM.getValue(
                    net.minecraft.resources.Identifier.withDefaultNamespace(id));
            return item != null && item != Items.AIR ? new ItemStack(item) : ItemStack.EMPTY;
        }
        ItemStack stack = SlimefunItems.stack(ref.substring(3));
        return stack != null ? stack : ItemStack.EMPTY;
    }

    // ---------------- tank state (machineState NBT) ----------------

    public static int lava(CompoundTag state) {
        return state.getIntOr("tnk_lava", 0);
    }

    public static void setLava(CompoundTag state, int amount) {
        state.putInt("tnk_lava", amount);
    }

    /** Insertion-ordered metal tank contents, matching upstream LinkedHashMap. */
    public static Map<String, Integer> metals(CompoundTag state) {
        Map<String, Integer> metals = new LinkedHashMap<>();
        int count = state.getIntOr("tnk_metal_count", 0);
        for (int i = 0; i < count; i++) {
            String key = state.getStringOr("tnk_metal_key_" + i, "");
            int amount = state.getIntOr("tnk_metal_amt_" + i, 0);
            if (!key.isEmpty() && amount > 0) {
                metals.put(key, amount);
            }
        }
        return metals;
    }

    public static void writeMetals(CompoundTag state, Map<String, Integer> metals) {
        int i = 0;
        for (var entry : metals.entrySet()) {
            state.putString("tnk_metal_key_" + i, entry.getKey());
            state.putInt("tnk_metal_amt_" + i, entry.getValue());
            i++;
        }
        // Clear any stale indexed entries beyond the new size.
        int old = state.getIntOr("tnk_metal_count", 0);
        for (int j = i; j < old; j++) {
            state.remove("tnk_metal_key_" + j);
            state.remove("tnk_metal_amt_" + j);
        }
        state.putInt("tnk_metal_count", i);
    }

    public static int metalTotal(Map<String, Integer> metals) {
        return metals.values().stream().mapToInt(Integer::intValue).sum();
    }

    // ---------------- operations (exact upstream semantics) ----------------

    /**
     * One upstream process() tick: melt a single input item or input one lava
     * bucket. Input/output slots are persisted in machineState NBT.
     */
    public static void processTick(SlimefunStorage storage, String posKey) {
        CompoundTag state = storage.machineState(posKey);
        ItemStack input = Electric.decodeStack(state.getCompoundOrEmpty("smeltery_input"));
        if (input.isEmpty()) {
            return;
        }

        if (input.is(Items.LAVA_BUCKET)) {
            int lava = lava(state);
            ItemStack output = Electric.decodeStack(state.getCompoundOrEmpty("smeltery_output"));
            if (lava <= (LAVA_MAX - LAVA_PER_BUCKET) && canFit(output, new ItemStack(Items.BUCKET))) {
                input.shrink(1);
                state.put("smeltery_input", Electric.encodeStack(input));
                state.put("smeltery_output", Electric.encodeStack(
                        pushItem(output, new ItemStack(Items.BUCKET))));
                setLava(state, lava + LAVA_PER_BUCKET);
            } else if (canFit(output, input.copyWithCount(1))) {
                input.shrink(1);
                state.put("smeltery_input", Electric.encodeStack(input));
                state.put("smeltery_output", Electric.encodeStack(
                        pushItem(output, input.copyWithCount(1))));
            }
            storage.touchMachines();
            return;
        }

        MeltResult melt = meltOf(input);
        if (melt == null) {
            return;
        }
        int lava = lava(state);
        Map<String, Integer> metals = metals(state);
        if (lava < melt.amount() || metalTotal(metals) + melt.amount() > METALS_MAX) {
            return;
        }
        metals.merge(melt.metal(), melt.amount(), Integer::sum);
        writeMetals(state, metals);
        setLava(state, lava - melt.amount());
        input.shrink(1);
        state.put("smeltery_input", Electric.encodeStack(input));
        storage.touchMachines();
    }

    static boolean canFit(ItemStack output, ItemStack incoming) {
        if (output.isEmpty()) {
            return true;
        }
        return ItemStack.isSameItemSameComponents(output, incoming)
                && output.getCount() + incoming.getCount() <= output.getMaxStackSize();
    }

    static ItemStack pushItem(ItemStack output, ItemStack incoming) {
        if (output.isEmpty()) {
            return incoming.copy();
        }
        ItemStack result = output.copy();
        result.grow(incoming.getCount());
        return result;
    }

    /** Upstream clickAlloy: exact keyset match, maximize batches. */
    public static void alloy(SlimefunStorage storage, String posKey) {
        CompoundTag state = storage.machineState(posKey);
        Map<String, Integer> metals = metals(state);
        boolean changed = false;
        for (var alloy : ALLOYS.entrySet()) {
            Map<String, Integer> recipe = alloy.getValue();
            if (!recipe.keySet().equals(metals.keySet())) {
                continue;
            }
            int maxPossible = 0;
            for (var entry : recipe.entrySet()) {
                int tankAmount = metals.getOrDefault(entry.getKey(), 0);
                if (tankAmount < entry.getValue()) {
                    maxPossible = -1;
                    break;
                }
                int possible = tankAmount / entry.getValue();
                if (maxPossible == 0 || maxPossible > possible) {
                    maxPossible = possible;
                }
            }
            if (maxPossible <= 0) {
                continue;
            }
            for (var entry : recipe.entrySet()) {
                int remaining = metals.get(entry.getKey()) - entry.getValue() * maxPossible;
                if (remaining <= 0) {
                    metals.remove(entry.getKey());
                } else {
                    metals.put(entry.getKey(), remaining);
                }
            }
            metals.merge(alloy.getKey(), maxPossible, Integer::sum);
            changed = true;
        }
        if (changed) {
            writeMetals(state, metals);
            storage.touchMachines();
        }
    }

    /** Upstream clickPurge: left click removes the first metal, right clears all. */
    public static void purge(SlimefunStorage storage, String posKey, boolean rightClick) {
        CompoundTag state = storage.machineState(posKey);
        Map<String, Integer> metals = metals(state);
        if (metals.isEmpty()) {
            return;
        }
        if (rightClick) {
            metals.clear();
        } else {
            String first = metals.keySet().iterator().next();
            metals.remove(first);
        }
        writeMetals(state, metals);
        storage.touchMachines();
    }

    /** Upstream clicking the metal info cycles the first metal to the end. */
    public static void cycleMetals(SlimefunStorage storage, String posKey) {
        CompoundTag state = storage.machineState(posKey);
        Map<String, Integer> metals = metals(state);
        if (metals.size() > 1) {
            String first = metals.keySet().iterator().next();
            int amount = metals.remove(first);
            metals.put(first, amount);
            writeMetals(state, metals);
            storage.touchMachines();
        }
    }

    /** Upstream clickPour. Returns an error message or null on success. */
    public static String pour(SlimefunStorage storage, String posKey) {
        CompoundTag state = storage.machineState(posKey);
        ItemStack cast = Electric.decodeStack(state.getCompoundOrEmpty("smeltery_cast"));
        CastRecipe recipe = castOf(cast);
        if (cast.isEmpty() || recipe == null) {
            return "Please input a valid cast before trying to pour metals.";
        }
        Map<String, Integer> metals = metals(state);
        if (metals.isEmpty()) {
            return "There isn't any metal to pour.";
        }
        String metalId = metals.keySet().iterator().next();
        String outputRef = recipe.outputs().get(metalId);
        if (outputRef == null) {
            return "The selected metal cannot be shaped into the selected cast.";
        }
        ItemStack outputItem = resolveOutput(outputRef);
        if (outputItem.isEmpty()) {
            return "The selected metal cannot be shaped into the selected cast.";
        }
        if (metals.get(metalId) < recipe.amount()) {
            return "You do not have enough metal to fill this cast";
        }
        ItemStack output = Electric.decodeStack(state.getCompoundOrEmpty("smeltery_output"));
        if (!canFit(output, outputItem)) {
            return "Please clear your casting table first";
        }
        int remaining = metals.get(metalId) - recipe.amount();
        if (remaining <= 0) {
            metals.remove(metalId);
        } else {
            metals.put(metalId, remaining);
        }
        writeMetals(state, metals);
        state.put("smeltery_output", Electric.encodeStack(pushItem(output, outputItem)));
        if (recipe.burns()) {
            cast.shrink(1);
            state.put("smeltery_cast", Electric.encodeStack(cast));
        }
        storage.touchMachines();
        return null;
    }

    // ---------------- ticking ----------------

    private static int tickCounter;

    /** Ticked from Tinker.register on END_SERVER_TICK; one melt per Slimefun tick. */
    public static void tick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 10 != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (String key : storage.keysWithId("SMELTERY_CONTROLLER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
            processTick(storage, key);
        }
    }

    /** Upstream multiblock validation: 3x3x3 around the controller in the XY
     *  or ZY plane with 6 seared brick blocks, 1 tank, 1 spout, 1 controller. */
    public static boolean validMultiblock(ServerLevel level, net.minecraft.core.BlockPos controller) {
        Map<String, Integer> xy = new LinkedHashMap<>();
        Map<String, Integer> zy = new LinkedHashMap<>();
        for (int a = -1; a <= 1; a++) {
            for (int y = -1; y <= 1; y++) {
                count(level, controller.offset(a, y, 0), xy);
                count(level, controller.offset(0, y, a), zy);
            }
        }
        return matches(xy) || matches(zy);
    }

    private static void count(ServerLevel level, net.minecraft.core.BlockPos pos, Map<String, Integer> map) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (id != null) {
            map.merge(id, 1, Integer::sum);
        }
    }

    private static boolean matches(Map<String, Integer> map) {
        return map.size() == 4
                && map.getOrDefault("SEARED_BRICK_BLOCK", 0) == 6
                && map.getOrDefault("SEARED_TANK", 0) == 1
                && map.getOrDefault("SPOUT", 0) == 1
                && map.getOrDefault("SMELTERY_CONTROLLER", 0) == 1;
    }
}
