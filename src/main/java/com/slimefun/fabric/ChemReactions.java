package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * SlimeChem's chemistry runtime. The upstream addon is a WIP: the dissolver,
 * cyclotron and RTGs have real implementations, while ChemicalCombiner is an
 * unfinished TODO. The combiner behavior here therefore follows upstream's
 * displayed stoichiometric recipes exactly (including split 64+n stacks), and
 * the other machines follow the upstream machine loops. Isotope masses,
 * proton counts, decay products, radiation levels and emitted particles are
 * data-extracted from upstream Element.java + isotopes.json into
 * addons/slimechem.json.
 */
public final class ChemReactions {
    private ChemReactions() {}

    private static final String CHEMISTRY_RESOURCE = "/slimefun/addons/slimechem.json";

    private record Particle(String id, int count) {
        ItemStack stack() {
            return SlimefunItems.stack(id, count);
        }
    }

    private record Isotope(String id, int number, int mass, int radiation, String decay,
            boolean radioactive, String product, int ticks, List<Particle> particles) {}

    private static volatile Map<String, Isotope> isotopes;
    private static volatile Map<String, Isotope> isotopesByMass;

    public static boolean isMachine(String id) {
        return "CHEMICAL_DISSOLVER".equals(id)
                || "CHEMICAL_COMBINER".equals(id)
                || "CYCLOTRON".equals(id);
    }

    public static boolean isRtgKind(String kind) {
        return "RTG1".equals(kind) || "RTG2".equals(kind);
    }

    /** One electric-consumer tick for a SlimeChem machine. */
    public static boolean tick(String id, CompoundTag state, RandomSource random) {
        return switch (id) {
            case "CHEMICAL_DISSOLVER" -> dissolve(state, random);
            case "CHEMICAL_COMBINER" -> combine(state);
            case "CYCLOTRON" -> cyclotron(state);
            default -> false;
        };
    }

    // ---------------- chemical dissolver ----------------

    /**
     * Upstream ChemicalDissolver.process: find the first non-empty input slot,
     * then dissolve up to 16 copies in one machine tick. Every molecule has
     * weight 100 for every logical constituent, so the choice is uniform; ore
     * and plant inputs use their upstream weighted tables. Upstream returns
     * busy whenever an input item occupies the first non-empty slot, even if
     * that item cannot dissolve or the output inventory is full.
     */
    private static boolean dissolve(CompoundTag state, RandomSource random) {
        ListTag in = state.getListOrEmpty("in");
        for (int i = 0; i < in.size(); i++) {
            ItemStack input = stackAt(in, i);
            if (input.isEmpty()) {
                continue;
            }
            int before = input.getCount();
            for (int n = 0; n < Math.min(16, before); n++) {
                Ingredient product = rollDissolution(input, random);
                if (product == null || !push(state, product.stack(), 10)) {
                    break;
                }
                input.shrink(1);
            }
            if (before != input.getCount()) {
                writeSlot(in, i, input);
                state.put("in", compact(in));
            }
            return true;
        }
        return false;
    }

    private static Ingredient rollDissolution(ItemStack stack, RandomSource random) {
        String id = SlimefunItems.idOf(stack);
        if (id != null) {
            for (Electric.MRecipe recipe : Electric.recipesFor("CHEMICAL_COMBINER")) {
                if (recipe.out().isEmpty() || !id.equals(recipe.out().get(0).sfId())) {
                    continue;
                }
                // getNewItems()[0] is upstream's dissolution output. For a
                // 72-count ingredient encoded as 64+8 this keeps the first
                // 64-count stack and treats the two data rows as one logical
                // molecule constituent.
                Map<String, Ingredient> choices = new LinkedHashMap<>();
                for (Ingredient ingredient : recipe.in()) {
                    choices.putIfAbsent(ingredientKey(ingredient), ingredient);
                }
                if (choices.isEmpty()) {
                    return null;
                }
                return new ArrayList<>(choices.values()).get(random.nextInt(choices.size()));
            }
            return null;
        }

        int p = random.nextInt(100);
        if (stack.is(Items.COAL_ORE)) {
            return p < 90 ? Ingredient.sf("ELEMENT_CARBON", 12) : molecule("SILICON_DIOXIDE", 5);
        }
        if (stack.is(Items.IRON_ORE)) {
            if (p < 50) return molecule("IRON_III_OXIDE", 4);
            if (p < 80) return molecule("IRON_II_OXIDE", 4);
            if (p < 90) return molecule("SILICON_DIOXIDE", 5);
            return p < 96 ? molecule("IRON_PERSULFIDE", 7) : molecule("COPPER_IRON_SULFIDE", 6);
        }
        if (stack.is(Items.GOLD_ORE)) {
            return p < 70 ? molecule("GOLD_TELLURIDE", 4)
                    : p < 90 ? molecule("GOLD_ANTIMONIDE", 4) : molecule("SILICON_DIOXIDE", 5);
        }
        if (stack.is(Items.REDSTONE_ORE)) {
            if (p < 60) return molecule("COPPER_I_OXIDE", 4);
            if (p < 80) return molecule("PENTACOPPER_IRON_TETRASULFIDE", 3);
            return p < 90 ? molecule("COPPER_II_OXIDE", 3) : molecule("SILICON_DIOXIDE", 5);
        }
        if (stack.is(Items.EMERALD_ORE)) {
            return p < 90 ? molecule("BERYLLIUM_ALUMINUM_CYCLOSILICATE", 6) : molecule("SILICATE", 9);
        }
        if (stack.is(Items.ANCIENT_DEBRIS)) {
            return p < 80 ? molecule("SEABORGIUM_III_OXIDE", 4) : molecule("SILICON_DIOXIDE", 25);
        }
        if (stack.is(Items.WHEAT)) {
            return molecule(p < 90 ? "CELLULOSE" : "PROTEIN", 2);
        }
        if (stack.is(ItemTags.BOATS)) return molecule("CELLULOSE", 10);
        if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.FENCE_GATES)) return molecule("CELLULOSE", 8);
        if (stack.is(ItemTags.SIGNS) || stack.is(ItemTags.WOODEN_PRESSURE_PLATES)) {
            return molecule("CELLULOSE", 4);
        }
        if (stack.is(ItemTags.WOODEN_STAIRS) || stack.is(ItemTags.WOODEN_FENCES)) {
            return molecule("CELLULOSE", 3);
        }
        if (stack.is(ItemTags.PLANKS) || stack.is(ItemTags.WOODEN_BUTTONS)
                || stack.is(ItemTags.WOODEN_DOORS)) {
            return molecule("CELLULOSE", 2);
        }
        if (stack.is(ItemTags.WOODEN_SLABS) || stack.is(Items.STICK)) return molecule("CELLULOSE", 1);
        return null;
    }

    private static Ingredient molecule(String name, int amount) {
        return Ingredient.sf("MOLECULE_" + name, amount);
    }

    // ---------------- chemical combiner ----------------

    /**
     * The upstream combiner class is explicitly unfinished. Its displayed
     * recipes are nevertheless exact stoichiometric slot counts, so this port
     * completes that intended path conservatively: all required atom/molecule
     * counts must be present exactly, split across the six upstream input
     * slots if necessary, and one molecule is synthesized per machine tick.
     */
    private static boolean combine(CompoundTag state) {
        List<ItemStack> inputs = inputStacks(state);
        if (inputs.isEmpty()) {
            return false;
        }
        Map<String, Integer> have = new LinkedHashMap<>();
        for (ItemStack stack : inputs) {
            have.merge(stackKey(stack), stack.getCount(), Integer::sum);
        }

        // subset match: stoichiometric counts must be present, surplus inputs
        // may sit in the machine. Among all covered recipes pick the one with
        // the largest total consumption — otherwise small recipes shadow larger
        // ones (e.g. peroxide over water) since iteration order is arbitrary.
        Electric.MRecipe best = null;
        int bestTotal = -1;
        for (Electric.MRecipe recipe : Electric.recipesFor("CHEMICAL_COMBINER")) {
            Map<String, Integer> need = new LinkedHashMap<>();
            for (Ingredient ingredient : recipe.in()) {
                need.merge(ingredientKey(ingredient), ingredient.count(), Integer::sum);
            }
            boolean covered = !need.isEmpty();
            int total = 0;
            for (var en : need.entrySet()) {
                total += en.getValue();
                if (have.getOrDefault(en.getKey(), 0) < en.getValue()) {
                    covered = false;
                    break;
                }
            }
            if (!covered || recipe.out().isEmpty()) {
                continue;
            }
            if (total > bestTotal) {
                bestTotal = total;
                best = recipe;
            }
        }
        if (best != null) {
            ItemStack result = best.out().get(0).stack();
            if (!push(state, result, 1)) {
                return false;
            }
            consumeExact(state, best.in());
            return true;
        }
        return false;
    }

    private static void consumeExact(CompoundTag state, List<Ingredient> ingredients) {
        Map<String, Integer> remaining = new HashMap<>();
        Map<String, Ingredient> byKey = new HashMap<>();
        for (Ingredient ingredient : ingredients) {
            String key = ingredientKey(ingredient);
            remaining.merge(key, ingredient.count(), Integer::sum);
            byKey.putIfAbsent(key, ingredient);
        }
        ListTag in = state.getListOrEmpty("in");
        for (var entry : remaining.entrySet()) {
            int left = entry.getValue();
            Ingredient wanted = byKey.get(entry.getKey());
            for (int i = 0; i < in.size() && left > 0; i++) {
                ItemStack stack = stackAt(in, i);
                if (stack.isEmpty() || !wanted.matchesIgnoreCount(stack)) {
                    continue;
                }
                int used = Math.min(left, stack.getCount());
                stack.shrink(used);
                left -= used;
                writeSlot(in, i, stack);
            }
        }
        state.put("in", compact(in));
    }

    private static ListTag compact(ListTag list) {
        ListTag out = new ListTag();
        for (net.minecraft.nbt.Tag tag : list) {
            CompoundTag compound = tag.asCompound().orElse(new CompoundTag());
            if (!compound.isEmpty()
                    && !Electric.decodeStack(compound).isEmpty()) {
                out.add(compound);
            }
        }
        return out;
    }

    // ---------------- cyclotron / isotope enrichment ----------------

    /**
     * Upstream Cyclotron.process: two isotope items (element items represent
     * their main isotopes) are consumed immediately; after the eight-step
     * progress countdown and the following output tick, the exact isotope at
     * summed proton count and summed mass is emitted. Invalid pairs do nothing.
     */
    private static boolean cyclotron(CompoundTag state) {
        String resultId = state.getStringOr("chem_result", "");
        if (!resultId.isEmpty()) {
            int stage = state.getIntOr("chem_stage", 0);
            if (stage < 8) {
                stage++;
                state.putInt("chem_stage", stage);
                state.putInt("progress_max", 9);
                state.putInt("progress", stage);
                return true;
            }
            Isotope result = isotopes().get(resultId);
            if (result != null) {
                push(state, SlimefunItems.stack(result.id()), 2);
            }
            state.remove("chem_result");
            state.remove("chem_stage");
            state.putInt("progress", 0);
            return true;
        }

        ListTag in = state.getListOrEmpty("in");
        if (in.size() < 2) {
            return false;
        }
        ItemStack firstStack = stackAt(in, 0);
        ItemStack secondStack = stackAt(in, 1);
        Isotope first = isotopeOf(firstStack);
        Isotope second = isotopeOf(secondStack);
        if (first == null || second == null) {
            return false;
        }
        Isotope result = isotopesByMass().get((first.number() + second.number())
                + ":" + (first.mass() + second.mass()));
        if (result == null) {
            return false;
        }
        firstStack.shrink(1);
        secondStack.shrink(1);
        writeSlot(in, 0, firstStack);
        writeSlot(in, 1, secondStack);
        state.put("in", in);
        state.putString("chem_result", result.id());
        state.putInt("chem_stage", 0);
        state.putInt("progress_max", 9);
        state.putInt("progress", 0);
        return true;
    }

    // ---------------- radioisotope thermoelectric generators ----------------

    /**
     * Upstream RTG.getGeneratedOutput. A radioactive isotope in either input
     * slot is consumed, generates {@code 8 * radiationLevel} per machine tick
     * for {@code max(1, 25 - radiationLevel) * 10} ticks, then emits its decay
     * product. RTG_2 additionally emits the upstream DecayType particles.
     * Upstream does not scale power by tier; RTG_2's advantage is capture.
     */
    public static int rtgTick(String kind, CompoundTag state) {
        int left = state.getIntOr("rtg_left", 0);
        if (left > 0) {
            left--;
            state.putInt("rtg_left", left);
            int total = state.getIntOr("rtg_total", 0);
            if (total > 0) {
                state.putInt("progress_max", total);
                state.putInt("progress", total - left);
            }
            return 8 * state.getIntOr("rtg_power", 0);
        }

        String fuelId = state.getStringOr("rtg_fuel", "");
        if (!fuelId.isEmpty()) {
            Isotope fuel = isotopes().get(fuelId);
            if (fuel != null && fuel.product() != null) {
                push(state, SlimefunItems.stack(fuel.product()), 9);
                if ("RTG2".equals(kind)) {
                    for (Particle particle : fuel.particles()) {
                        push(state, particle.stack(), 9);
                    }
                }
            }
            state.remove("rtg_fuel");
            state.remove("rtg_power");
            state.remove("rtg_total");
            state.putInt("progress", 0);
            return 0;
        }

        ListTag in = state.getListOrEmpty("in");
        for (int slot = 0; slot < Math.min(2, in.size()); slot++) {
            ItemStack stack = stackAt(in, slot);
            Isotope isotope = isotopeOf(stack);
            if (isotope == null || !isotope.radioactive()) {
                continue;
            }
            stack.shrink(1);
            writeSlot(in, slot, stack);
            state.put("in", in);
            state.putString("rtg_fuel", isotope.id());
            state.putInt("rtg_power", isotope.radiation());
            state.putInt("rtg_total", isotope.ticks());
            state.putInt("rtg_left", isotope.ticks());
            state.putInt("progress_max", isotope.ticks());
            state.putInt("progress", 0);
            return 0;
        }
        return 0;
    }

    // ---------------- chemistry metadata ----------------

    private static Isotope isotopeOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String id = SlimefunItems.idOf(stack);
        return id == null ? null : isotopes().get(id);
    }

    private static Map<String, Isotope> isotopes() {
        load();
        return isotopes;
    }

    private static Map<String, Isotope> isotopesByMass() {
        load();
        return isotopesByMass;
    }

    private static synchronized void load() {
        if (isotopes != null) {
            return;
        }
        InputStream stream = ChemReactions.class.getResourceAsStream(CHEMISTRY_RESOURCE);
        if (stream == null) {
            throw new IllegalStateException("Missing SlimeChem data " + CHEMISTRY_RESOURCE);
        }
        JsonObject root;
        try (InputStream in = stream) {
            root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Unable to read SlimeChem data", e);
        }
        if (!root.has("chemistry") || !root.get("chemistry").isJsonObject()
                || !root.getAsJsonObject("chemistry").has("isotopes")) {
            throw new IllegalStateException("slimechem.json has no chemistry.isotopes table");
        }

        Map<String, Isotope> byId = new HashMap<>();
        Map<String, Isotope> byMass = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("chemistry")
                .getAsJsonObject("isotopes").entrySet()) {
            JsonObject o = entry.getValue().getAsJsonObject();
            List<Particle> particles = new ArrayList<>();
            if (o.has("particles")) {
                for (JsonElement pel : o.getAsJsonArray("particles")) {
                    JsonObject po = pel.getAsJsonObject();
                    particles.add(new Particle(po.get("sf").getAsString(),
                            po.has("count") ? po.get("count").getAsInt() : 1));
                }
            }
            String decay = o.get("decay").getAsString();
            boolean radioactive = !"stable".equals(decay);
            String product = o.has("product") ? o.get("product").getAsString() : null;
            int radiation = o.get("radiation").getAsInt();
            int ticks = o.has("ticks") ? o.get("ticks").getAsInt()
                    : Math.max(1, 25 - radiation) * 10;
            Isotope isotope = new Isotope(entry.getKey(), o.get("number").getAsInt(),
                    o.get("mass").getAsInt(), radiation, decay, radioactive, product,
                    ticks, List.copyOf(particles));
            byId.put(isotope.id(), isotope);
            byMass.put(isotope.number() + ":" + isotope.mass(), isotope);
        }
        isotopes = Map.copyOf(byId);
        isotopesByMass = Map.copyOf(byMass);
    }

    /** Registry cross-checks used by DataLint; no silent chemistry fallbacks. */
    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (String machine : List.of("CHEMICAL_DISSOLVER", "CHEMICAL_COMBINER", "CYCLOTRON")) {
            if (Electric.machine(machine) == null) {
                errors.add(machine + ": missing electric machineConfig entry");
            }
        }
        for (String generator : List.of("RTG_1", "RTG_2")) {
            if (Electric.generator(generator) == null) {
                errors.add(generator + ": missing electric generator config entry");
            }
        }
        Map<String, Isotope> table = isotopes();
        if (table.size() != 3097) {
            errors.add("chemistry.isotopes should contain upstream's 3097 isotopes, got " + table.size());
        }
        for (Isotope isotope : table.values()) {
            if (SlimefunItems.get(isotope.id()) == null) {
                errors.add(isotope.id() + ": chemistry isotope has no registered item");
            }
            if (isotope.number() < 1 || isotope.number() > 120 || isotope.mass() <= 0) {
                errors.add(isotope.id() + ": invalid proton/mass numbers");
            }
            if (isotope.radioactive()) {
                Isotope product = isotope.product() == null ? null : table.get(isotope.product());
                if (product == null) {
                    errors.add(isotope.id() + ": unknown decay product " + isotope.product());
                } else if (SlimefunItems.get(product.id()) == null) {
                    errors.add(isotope.id() + ": decay product has no registered item " + product.id());
                }
                int expectedTicks = Math.max(1, 25 - isotope.radiation()) * 10;
                if (isotope.ticks() != expectedTicks) {
                    errors.add(isotope.id() + ": RTG duration " + isotope.ticks()
                            + " != upstream " + expectedTicks);
                }
                for (Particle particle : isotope.particles()) {
                    if (particle.count() < 1 || SlimefunItems.get(particle.id()) == null) {
                        errors.add(isotope.id() + ": bad decay particle " + particle.id());
                    }
                }
            } else if (isotope.radiation() != 0 || isotope.product() != null) {
                errors.add(isotope.id() + ": stable isotope carries decay data");
            }
        }
        Isotope hydrogen = table.get("ELEMENT_HYDROGEN");
        Isotope helium2 = hydrogen == null ? null
                : isotopesByMass().get((hydrogen.number() * 2) + ":" + (hydrogen.mass() * 2));
        if (helium2 == null || !"ISOTOPE_HELIUM_2".equals(helium2.id())) {
            errors.add("upstream cyclotron probe failed: H-1 + H-1 should yield He-2");
        }
        Isotope francium = table.get("ISOTOPE_FRANCIUM_200");
        if (francium == null || francium.radiation() != 39 || francium.ticks() != 10
                || !"ISOTOPE_ASTATINE_196".equals(francium.product())) {
            errors.add("upstream RTG probe failed for Fr-200 alpha decay");
        }
        return errors;
    }

    // ---------------- inventory helpers ----------------

    private static List<ItemStack> inputStacks(CompoundTag state) {
        List<ItemStack> out = new ArrayList<>();
        for (net.minecraft.nbt.Tag tag : state.getListOrEmpty("in")) {
            ItemStack stack = Electric.decodeStack(tag.asCompound().orElse(new CompoundTag()));
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    private static ItemStack stackAt(ListTag list, int index) {
        return index < list.size()
                ? Electric.decodeStack(list.getCompoundOrEmpty(index))
                : ItemStack.EMPTY;
    }

    private static void writeSlot(ListTag list, int index, ItemStack stack) {
        while (list.size() <= index) {
            list.add(new CompoundTag());
        }
        list.set(index, Electric.encodeStack(stack));
    }

    /** All-or-nothing output insertion into the machine's real output-slot count. */
    private static boolean push(CompoundTag state, ItemStack result, int slots) {
        if (result.isEmpty()) {
            return false;
        }
        ListTag out = state.getListOrEmpty("out");
        int target = -1;
        for (int i = 0; i < slots; i++) {
            ItemStack current = stackAt(out, i);
            if (current.isEmpty()) {
                if (target < 0) {
                    target = i;
                }
                continue;
            }
            if (ItemStack.isSameItemSameComponents(current, result)
                    && current.getCount() + result.getCount() <= current.getMaxStackSize()) {
                current.grow(result.getCount());
                writeSlot(out, i, current);
                state.put("out", out);
                return true;
            }
        }
        if (target < 0) {
            return false;
        }
        writeSlot(out, target, result);
        state.put("out", out);
        return true;
    }

    private static String ingredientKey(Ingredient ingredient) {
        if (ingredient.sfId() != null) {
            return "sf:" + ingredient.sfId();
        }
        return "item:" + BuiltInRegistries.ITEM.getKey(ingredient.item());
    }

    private static String stackKey(ItemStack stack) {
        String sf = SlimefunItems.idOf(stack);
        if (sf != null) {
            return "sf:" + sf;
        }
        return "item:" + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
