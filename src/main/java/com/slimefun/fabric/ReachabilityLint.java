package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.crafting.Ingredient;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * Survival-production reachability over the data catalog. Vanilla items are
 * axioms; every recipe, electric machine recipe, megastructure recipe, GEO
 * resource and drop adds a production edge from its item inputs to its item
 * outputs. Non-consumed catalysts (the Horizons seals) are progression gates
 * rather than item-flow inputs and are deliberately excluded. The graph likewise
 * does not model power, research, dimensions or machine ownership.
 */
public final class ReachabilityLint {

    private record Edge(String type, List<String> inputs, List<String> outputs, boolean craftable) {}

    public record Report(Set<String> reachable, Set<String> unreachableCraftables,
            Map<String, String> missingTargets, Map<String, Integer> exemptedByCategory) {
        public boolean reachableItem(String id) {
            return reachable.contains(canonicalLooseRef(id));
        }
    }

    private ReachabilityLint() {}

    public static Report analyze() {
        return analyze(Set.of());
    }

    /** @param suppressedGeoItems item ids whose GEO sources are removed (used by regression tests). */
    public static Report analyze(Set<String> suppressedGeoItems) {
        List<Edge> edges = new ArrayList<>();
        addGridRecipes(edges);
        addMachineRecipes(edges);
        addFuelByproducts(edges);
        addMegastructureRecipes(edges);
        addWorkbenchRecipes(edges);
        addGeoResources(edges, suppressedGeoItems);
        addChemistryDecay(edges);
        addDissolutionEdges(edges);

        Set<String> reachable = new LinkedHashSet<>();
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
            reachable.add("mc:" + id);
        }

        // acquisition leaves: items produced by mechanics the item-flow graph
        // cannot model (capturing mobs, kill drops, generator-oscillator output,
        // collector machines, breeding interactions). Seeding them lets the
        // recipes that consume them cascade; the leaf list is explicit in
        // horizons/reachability_leaves.json with a reason per item.
        Map<String, Integer> exemptedByCategory = new LinkedHashMap<>();
        Leaves leaves = loadLeaves();
        for (var entry : leaves.seeded().entrySet()) {
            reachable.add(entry.getKey());
            exemptedByCategory.merge(entry.getValue(), 1, Integer::sum);
        }
        // filled soul jars are filled by the capture mechanic — every jar that
        // exists in the catalog is a capture-mechanic leaf
        if (SlimefunData.items != null) {
            for (String id : SlimefunData.items.keySet()) {
                if (id.startsWith("FILLED_") && id.endsWith("_SOUL_JAR")) {
                    reachable.add(canonicalLooseRef(id));
                }
            }
        }

        Map<String, List<Edge>> waiting = new LinkedHashMap<>();
        ArrayDeque<Edge> ready = new ArrayDeque<>();
        for (Edge edge : edges) {
            if (edge.inputs().isEmpty() || reachable.containsAll(edge.inputs())) {
                ready.add(edge);
            } else {
                for (String input : edge.inputs()) {
                    waiting.computeIfAbsent(input, k -> new ArrayList<>()).add(edge);
                }
            }
        }
        Set<Edge> fired = new HashSet<>();
        while (!ready.isEmpty()) {
            Edge edge = ready.removeFirst();
            if (!fired.add(edge)) {
                continue;
            }
            for (String output : edge.outputs()) {
                if (!reachable.add(output)) {
                    continue;
                }
                for (Edge downstream : waiting.getOrDefault(output, List.of())) {
                    if (!fired.contains(downstream) && reachable.containsAll(downstream.inputs())) {
                        ready.add(downstream);
                    }
                }
            }
        }

        Set<String> unreachableCraftables = new LinkedHashSet<>();
        for (Edge edge : edges) {
            if (!edge.craftable()) {
                continue;
            }
            for (String output : edge.outputs()) {
                if (output.startsWith("sf:") && !reachable.contains(output)
                        && !leaves.isVirtual(output.substring(3))) {
                    unreachableCraftables.add(output.substring(3));
                }
            }
        }

        Map<String, String> missingTargets = new LinkedHashMap<>();
        for (String target : targets()) {
            String canonical = canonicalLooseRef(target);
            if (!reachable.contains(canonical)) {
                missingTargets.put(target, canonical);
            }
        }
        return new Report(Set.copyOf(reachable), Set.copyOf(unreachableCraftables), missingTargets,
                Map.copyOf(exemptedByCategory));
    }

    public static List<String> targets() {
        List<String> fallback = List.of("INFINITE_INGOT");
        try (var in = ReachabilityLint.class.getResourceAsStream("/slimefun/horizons/reachability.json")) {
            if (in == null) {
                return fallback;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            List<String> out = new ArrayList<>();
            for (JsonElement target : root.getAsJsonArray("targets")) {
                out.add(target.getAsString());
            }
            return out.isEmpty() ? fallback : out;
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Failed to load horizons/reachability.json; using default targets", e);
            return fallback;
        }
    }

    private static void addGridRecipes(List<Edge> edges) {
        if (SlimefunData.recipes == null) {
            return;
        }
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            String type = recipe.has("type") ? recipe.get("type").getAsString() : "?";
            if ("GUIDE".equals(type) || "TINKERS_DUMMY".equals(type) || !recipe.has("grid")
                    || (recipe.has("guideOnly") && recipe.get("guideOnly").getAsBoolean())) {
                continue;
            }
            List<String> inputs = new ArrayList<>();
            boolean altarRitual = "ANCIENT_ALTAR".equals(type);
            for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                String input = typedRef(cell);
                if (input != null && (altarRitual || !isNonConsumedCatalyst(input))
                        && !inputs.contains(input)) {
                    inputs.add(input);
                }
            }
            List<String> outputs = new ArrayList<>();
            for (String field : new String[] {"out", "out2", "out3"}) {
                if (recipe.has(field)) {
                    String output = outputRef(recipe.get(field));
                    if (output != null && !outputs.contains(output)) {
                        outputs.add(output);
                    }
                }
            }
            if (!outputs.isEmpty()) {
                boolean craftable = !inputs.isEmpty() && !isDropType(type);
                edges.add(new Edge(type, inputs, outputs, craftable));
            }
        }
    }

    private static void addMachineRecipes(List<Edge> edges) {
        if (SlimefunData.electric != null && SlimefunData.electric.has("machineRecipes")) {
            for (var table : SlimefunData.electric.getAsJsonObject("machineRecipes").entrySet()) {
                if (!table.getValue().isJsonArray()) {
                    continue;
                }
                for (JsonElement el : table.getValue().getAsJsonArray()) {
                    JsonObject recipe = el.getAsJsonObject();
                    List<String> inputs = typedRefs(recipe.getAsJsonArray("in"));
                    List<String> outputs = typedRefs(recipe.getAsJsonArray("out"));
                    if (!outputs.isEmpty() && (!inputs.isEmpty() || recipe.has("passive"))) {
                        edges.add(new Edge("machine:" + table.getKey(), inputs, outputs, !inputs.isEmpty()));
                    }
                }
            }
        }
        // Runtime-derived machine recipes (ore-grinder/smeltery post-setup and
        // per-id overrides) are part of the production graph too.
        if (SlimefunData.electric != null && SlimefunData.electric.has("machineConfig")) {
            Set<String> seen = new HashSet<>();
            for (String machine : SlimefunData.electric.getAsJsonObject("machineConfig").keySet()) {
                for (var recipe : com.slimefun.fabric.electric.Electric.recipesFor(machine)) {
                    List<String> inputs = ingredientRefs(recipe.in());
                    List<String> outputs = ingredientRefs(recipe.out());
                    String fingerprint = machine + inputs + "->" + outputs;
                    if (!outputs.isEmpty() && seen.add(fingerprint)) {
                        edges.add(new Edge("machine:" + machine, inputs, outputs, !inputs.isEmpty()));
                    }
                }
            }
        }
    }

    /** Generator fuel byproducts are real item flow: RTG-style burns consume
     *  the input isotope and push the configured decay product into the output
     *  slots. Without these edges the transuranic cyclotron chain is wrongly
     *  judged unreachable. */
    private static void addFuelByproducts(List<Edge> edges) {
        if (SlimefunData.electric == null || !SlimefunData.electric.has("fuels")) {
            return;
        }
        for (var table : SlimefunData.electric.getAsJsonObject("fuels").entrySet()) {
            if (!table.getValue().isJsonArray()) {
                continue;
            }
            for (JsonElement el : table.getValue().getAsJsonArray()) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject fuel = el.getAsJsonObject();
                String input = typedRef(fuel);
                String output = fuel.has("byproduct") ? typedRef(fuel.get("byproduct")) : null;
                if (input != null && output != null) {
                    edges.add(new Edge("generatorFuel:" + table.getKey(),
                            List.of(input), List.of(output), true));
                }
            }
        }
    }

    /** Horizons megastructures are real production machines: their buffered
     *  input item is transformed into the configured output once the structure
     *  forms. Attunement items are progression gates, not item-flow inputs. */
    private static void addMegastructureRecipes(List<Edge> edges) {
        try (var in = ReachabilityLint.class.getResourceAsStream("/slimefun/horizons/structures.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var structure : root.entrySet()) {
                if (!structure.getValue().isJsonObject()
                        || !structure.getValue().getAsJsonObject().has("recipes")) {
                    continue;
                }
                for (JsonElement el : structure.getValue().getAsJsonObject()
                        .getAsJsonArray("recipes")) {
                    JsonObject recipe = el.getAsJsonObject();
                    if (!recipe.has("in") || !recipe.has("out")) {
                        continue;
                    }
                    edges.add(new Edge("megastructure:" + structure.getKey(),
                            List.of(canonicalLooseRef(recipe.get("in").getAsString())),
                            List.of(canonicalLooseRef(recipe.get("out").getAsString())), true));
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Reachability lint could not read horizons/structures.json", e);
        }
    }

    private static void addWorkbenchRecipes(List<Edge> edges) {
        if (SlimefunData.items == null) {
            return;
        }
        for (var item : SlimefunData.items.entrySet()) {
            if (!item.getValue().isJsonObject()) {
                continue;
            }
            JsonObject def = item.getValue().getAsJsonObject();
            for (String field : new String[] {"infinityWorkbench", "assembly6"}) {
                if (!def.has(field) || !def.get(field).isJsonObject()) {
                    continue;
                }
                JsonObject book = def.getAsJsonObject(field);
                if (!book.has("key") || !book.has("recipes")) {
                    continue;
                }
                JsonObject key = book.getAsJsonObject("key");
                for (var recipe : book.getAsJsonObject("recipes").entrySet()) {
                    List<String> inputs = new ArrayList<>();
                    for (char c : recipe.getValue().getAsString().toCharArray()) {
                        JsonElement ref = key.get(String.valueOf(c));
                        if (ref == null) {
                            continue;
                        }
                        String input = explicitRef(ref.getAsString());
                        if (input != null && !inputs.contains(input)) {
                            inputs.add(input);
                        }
                    }
                    String output = canonicalLooseRef(recipe.getKey());
                    edges.add(new Edge(field, inputs, List.of(output), true));
                }
            }
        }
    }

    /** Leaves from horizons/reachability_leaves.json: seeded acquisition items
     *  per category, plus virtual items that never enter an inventory. */
    private record Leaves(Map<String, String> seeded, List<String> virtualPatterns) {
        boolean isVirtual(String sfId) {
            for (String pattern : virtualPatterns) {
                if (globMatches(pattern, sfId)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static boolean globMatches(String pattern, String value) {
        StringBuilder regex = new StringBuilder();
        for (char c : pattern.toCharArray()) {
            if (c == '*') {
                regex.append(".*");
            } else {
                regex.append(java.util.regex.Pattern.quote(String.valueOf(c)));
            }
        }
        return value.matches(regex.toString());
    }

    private static Leaves loadLeaves() {
        Map<String, String> seeded = new LinkedHashMap<>();
        List<String> virtualPatterns = new ArrayList<>();
        try (var in = ReachabilityLint.class.getResourceAsStream("/slimefun/horizons/reachability_leaves.json")) {
            if (in == null) {
                return new Leaves(seeded, virtualPatterns);
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var category : root.entrySet()) {
                if (category.getKey().startsWith("_") || !category.getValue().isJsonObject()) {
                    continue;
                }
                if ("virtual".equals(category.getKey())) {
                    // virtual items never enter an inventory: excluded from the
                    // report without being seeded, so they cannot falsely cascade
                    if (category.getValue().getAsJsonObject().has("_patterns")) {
                        for (JsonElement pattern
                                : category.getValue().getAsJsonObject().getAsJsonArray("_patterns")) {
                            virtualPatterns.add(pattern.getAsString());
                        }
                    }
                    continue;
                }
                if ("upstream-dead-end".equals(category.getKey())) {
                    // items whose only recipe is uncompletable in upstream too
                    // (self-referential inputs, radioactive end-products): excluded
                    // without seeding, exact ids act as exact globs
                    for (var item : category.getValue().getAsJsonObject().entrySet()) {
                        if (!item.getKey().startsWith("_")) {
                            virtualPatterns.add(item.getKey());
                        }
                    }
                    continue;
                }
                for (var item : category.getValue().getAsJsonObject().entrySet()) {
                    if (!item.getKey().startsWith("_")) {
                        seeded.put(canonicalLooseRef(item.getKey()), category.getKey());
                    }
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Reachability lint could not read reachability_leaves.json", e);
        }
        return new Leaves(seeded, virtualPatterns);
    }

    /** SlimeChem RTGs convert one radioactive isotope into its data-driven decay
     *  product; RTG_2 also captures the decay particles. Mirrors the pacing
     *  report's chemistry edges so decay products are not false positives. */
    /**
     * Chemical Dissolution (ChemReactions.rollDissolution): vanilla ores, ancient
     * debris and farm/wood inputs dissolve into molecules/elements, and dissolving
     * a molecule yields one of its Chemical Combiner constituents. These edges must
     * track ChemReactions' branch table — the lint only needs reachability, so the
     * weighted probabilities collapse to one edge per possible product and one
     * representative vanilla input per tag branch.
     */
    private static void addDissolutionEdges(List<Edge> edges) {
        String[][] vanillaBranches = {
            {"minecraft:coal_ore", "ELEMENT_CARBON", "MOLECULE_SILICON_DIOXIDE"},
            {"minecraft:iron_ore", "MOLECULE_IRON_III_OXIDE", "MOLECULE_IRON_II_OXIDE",
                "MOLECULE_SILICON_DIOXIDE", "MOLECULE_IRON_PERSULFIDE", "MOLECULE_COPPER_IRON_SULFIDE"},
            {"minecraft:gold_ore", "MOLECULE_GOLD_TELLURIDE", "MOLECULE_GOLD_ANTIMONIDE",
                "MOLECULE_SILICON_DIOXIDE"},
            {"minecraft:redstone_ore", "MOLECULE_COPPER_I_OXIDE", "MOLECULE_PENTACOPPER_IRON_TETRASULFIDE",
                "MOLECULE_COPPER_II_OXIDE", "MOLECULE_SILICON_DIOXIDE"},
            {"minecraft:emerald_ore", "MOLECULE_BERYLLIUM_ALUMINUM_CYCLOSILICATE", "MOLECULE_SILICATE"},
            {"minecraft:ancient_debris", "MOLECULE_SEABORGIUM_III_OXIDE", "MOLECULE_SILICON_DIOXIDE"},
            {"minecraft:wheat", "MOLECULE_CELLULOSE", "MOLECULE_PROTEIN"},
            // tag branches: one representative member each — every vanilla item is
            // an axiom, so any member proves the product reachable
            {"minecraft:stick", "MOLECULE_CELLULOSE"},
        };
        for (String[] branch : vanillaBranches) {
            List<String> outputs = new ArrayList<>();
            for (int i = 1; i < branch.length; i++) {
                outputs.add(canonicalLooseRef(branch[i]));
            }
            edges.add(new Edge("dissolution", List.of("mc:" + branch[0]), List.copyOf(outputs), false));
        }
        // molecule dissolution: a dissolved molecule yields one of its combiner
        // constituents, so every combiner input is a dissolution product of the output
        if (SlimefunData.recipes != null) {
            for (JsonElement el : SlimefunData.recipes) {
                JsonObject recipe = el.getAsJsonObject();
                if (!recipe.has("type") || !"CHEMICAL_COMBINER".equals(recipe.get("type").getAsString())
                        || !recipe.has("grid")) {
                    continue;
                }
                String output = outputRef(recipe.get("out"));
                if (output == null) {
                    continue;
                }
                List<String> outputs = new ArrayList<>();
                for (JsonElement cell : recipe.getAsJsonArray("grid")) {
                    String input = typedRef(cell);
                    if (input != null && !outputs.contains(input)) {
                        outputs.add(input);
                    }
                }
                if (!outputs.isEmpty()) {
                    edges.add(new Edge("dissolution", List.of(output), List.copyOf(outputs), false));
                }
            }
        }
    }

    private static void addChemistryDecay(List<Edge> edges) {
        try (var in = ReachabilityLint.class.getResourceAsStream("/slimefun/addons/slimechem.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("chemistry") || !root.getAsJsonObject("chemistry").has("isotopes")) {
                return;
            }
            for (var entry : root.getAsJsonObject("chemistry").getAsJsonObject("isotopes").entrySet()) {
                JsonObject isotope = entry.getValue().getAsJsonObject();
                if (!isotope.has("product")) {
                    continue;
                }
                List<String> outputs = new ArrayList<>();
                outputs.add(canonicalLooseRef(isotope.get("product").getAsString()));
                if (isotope.has("particles")) {
                    for (JsonElement particle : isotope.getAsJsonArray("particles")) {
                        String ref = "sf:" + particle.getAsJsonObject().get("sf").getAsString();
                        if (!outputs.contains(ref)) {
                            outputs.add(ref);
                        }
                    }
                }
                edges.add(new Edge("rtg-decay",
                        List.of(canonicalLooseRef(entry.getKey())), List.copyOf(outputs), true));
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Reachability lint could not read SlimeChem decay data", e);
        }
    }

    private static void addGeoResources(List<Edge> edges, Set<String> suppressedGeoItems) {
        Set<String> seen = new HashSet<>();
        for (var resource : com.slimefun.fabric.gps.GeoResources.all().values()) {
            if (!suppressedGeoItems.contains(resource.itemId()) && seen.add(resource.itemId())) {
                edges.add(new Edge("geo:" + resource.key(), List.of(),
                        List.of(canonicalLooseRef(resource.itemId())), false));
            }
        }
        // Read geo_resources.json explicitly as well: runtime resources can be
        // extended or reweighted by mechanics, but the static file remains an
        // authoritative source table for the lint.
        try (var in = ReachabilityLint.class.getResourceAsStream("/slimefun/geo_resources.json")) {
            if (in == null) {
                return;
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String key : root.keySet()) {
                String item = root.getAsJsonObject(key).get("item").getAsString();
                if (!suppressedGeoItems.contains(item) && seen.add(item)) {
                    edges.add(new Edge("geo_resources:" + key, List.of(),
                            List.of(canonicalLooseRef(item)), false));
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Reachability lint could not read geo_resources.json", e);
        }
    }

    private static List<String> typedRefs(com.google.gson.JsonArray array) {
        List<String> out = new ArrayList<>();
        if (array == null) {
            return out;
        }
        for (JsonElement element : array) {
            String ref = typedRef(element);
            if (ref != null && !out.contains(ref)) {
                out.add(ref);
            }
        }
        return out;
    }

    private static List<String> ingredientRefs(List<Ingredient> ingredients) {
        List<String> out = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            String ref = ingredientRef(ingredient);
            if (ref != null && !out.contains(ref)) {
                out.add(ref);
            }
        }
        return out;
    }

    /** Type-aware JSON ingredient reference: {@code item} is vanilla even when an sf id collides. */
    private static String typedRef(JsonElement element) {
        if (!element.isJsonObject()) {
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("sf")) {
            return "sf:" + object.get("sf").getAsString();
        }
        if (object.has("item")) {
            return vanillaRef(object.get("item").getAsString());
        }
        return null;
    }

    /** Horizons seals are catalysts: real crafting leaves the seal in the grid,
     *  so requiring it does not consume one item-flow unit per output. */
    private static boolean isNonConsumedCatalyst(String ref) {
        return ref.startsWith("sf:")
                && com.slimefun.fabric.crafting.Machines.isNonConsumed(ref.substring(3));
    }

    private static String outputRef(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return "sf:" + element.getAsString();
        }
        return typedRef(element);
    }

    private static String ingredientRef(Ingredient ingredient) {
        if (ingredient.sfId() != null) {
            return "sf:" + ingredient.sfId();
        }
        var id = BuiltInRegistries.ITEM.getKey(ingredient.item());
        return id == null ? null : "mc:" + id;
    }

    /** Explicit workbench key references use minecraft: for vanilla and bare ids for sf items. */
    private static String explicitRef(String ref) {
        if (ref.startsWith("minecraft:")) {
            return "mc:" + ref.toLowerCase(Locale.ROOT);
        }
        return "sf:" + ref;
    }

    /** Loose lint/config reference: existing sf ids win; otherwise vanilla ids are namespaced. */
    private static String canonicalLooseRef(String ref) {
        if (ref.startsWith("sf:") || ref.startsWith("mc:")) {
            return ref;
        }
        if (SlimefunItems.get(ref) != null) {
            return "sf:" + ref;
        }
        return vanillaRef(ref);
    }

    private static String vanillaRef(String ref) {
        String normalized = ref.toLowerCase(Locale.ROOT);
        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(normalized));
        return item == null ? "mc:" + normalized : "mc:" + BuiltInRegistries.ITEM.getKey(item);
    }

    private static boolean isDropType(String type) {
        return type.contains("DROP") || type.startsWith("GEO") || type.startsWith("HARVEST")
                || type.contains("FISHING") || "BREAKING_GRASS".equals(type)
                || "METEOR_ATTRACTOR".equals(type) || "BUCKETING".equals(type);
    }
}
