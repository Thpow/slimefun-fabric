package com.slimefun.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Post-load data validation: checks every item base, recipe reference, effect
 * id, mob id, and mechanic annotation across the entire catalog
 * against the real registries. Runs at init (logs every issue) and is
 * re-checked by a GameTest so bad data fails the build instead of shipping.
 */
public final class DataLint {

    private static final java.util.Set<String> CRAFTING_TYPES = java.util.Set.of(
            "ENHANCED_CRAFTING_TABLE", "SMELTERY", "GRIND_STONE", "ORE_CRUSHER",
            "COMPRESSOR", "MAGIC_WORKBENCH", "ARMOR_FORGE", "PRESSURE_CHAMBER",
            "UU_CRAFTER", "MACERATOR", "TABLE_SAW", "ANCIENT_ALTAR");

    /** Shaped 3x3 crafting stations — the cost-dominance rule only compares these. */
    private static final Set<String> SHAPED_CRAFTING_TYPES = Set.of(
            "ENHANCED_CRAFTING_TABLE", "MAGIC_WORKBENCH", "ARMOR_FORGE", "ANCIENT_ALTAR",
            "NANOBOT_CRAFTER", "ELEMENT_FORGE", "ALCHEMIC_STATION", "KITCHEN",
            "REFINEDSMELTERY", "MANUALMILL", "METALFORGE",
            "SUPREME_CORE_FABRICATOR", "SUPREME_MAGICAL_FABRICATOR", "SUPREME_GEAR_FABRICATOR");

    private static final List<String> ERRORS = new ArrayList<>();

    public static List<String> run() {
        ERRORS.clear();
        if (SlimefunData.items == null) {
            ERRORS.add("SlimefunData.items was not loaded");
            return ERRORS;
        }
        lintItems();
        lintRecipes();
        for (String bridgeError : SlimefunData.bridgeErrors) {
            error("bridges", "horizons", bridgeError);
        }
        lintResearches();
        for (String issue : com.slimefun.fabric.guide.GuideIndex.validate()) {
            error("atlas", "horizons", issue);
        }
        lintElectric();
        lintSlimeChem();
        lintTinkerMaterials();
        lintTinkerSmeltery();
        for (String error : TinkerTraits.validate()) {
            error("tinker_trait_events", "slimetinker", error);
        }
        lintCrystamae();
        lintGeoResources();
        lintHorizonsFx();
        lintHorizonsRigs();
        lintHorizonsMaterials();
        lintMaterialFamilies();
        lintMushroomCarriers();
        lintModelData();
        for (String issue : com.slimefun.fabric.horizons.Visuals.validate()) {
            error("visual", "horizons", issue);
        }
        for (String issue : LegacyCompat.validate()) {
            error("legacy_main_presentation", "horizons", issue);
        }
        lintSingularities();
        lintReachability();
        for (String issue : PacingReport.validateConfig()) {
            error("pacing", "horizons", issue);
        }
        for (String issue : com.slimefun.fabric.horizons.Megastructures.validateData()) {
            error("structures", "horizons", issue);
        }
        for (String issue : com.slimefun.fabric.still.StillLint.validate()) {
            error("still_path", "stillpath", issue);
        }
        SlimefunMod.LOGGER.info("DataLint: {} issue(s) across {} items", ERRORS.size(),
                SlimefunData.items.size());
        return ERRORS;
    }

    public static List<String> errors() {
        return ERRORS;
    }

    private static void lintTinkerMaterials() {
        for (String error : TinkerMaterials.validate()) {
            error("tinker_materials", "slimetinker", error);
        }
        if (TinkerMaterials.materialCount() == 0 || TinkerMaterials.traitCount() == 0) {
            error("tinker_materials", "slimetinker", "material/trait metadata failed to load");
        }
    }

    private static void lintTinkerSmeltery() {
        TinkerSmeltery.init();
        for (String error : TinkerSmeltery.validate()) {
            error("tinker_smeltery", "slimetinker", error);
        }
    }

    private static void lintItems() {
        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            String id = e.getKey();
            JsonObject d = e.getValue().getAsJsonObject();
            String pack = Addons.addonOfItem(id);
            if (d.has("assembly6") || id.equals("GF_ASSEMBLY_TABLE")) {
                try {
                    GalactifunAssembly.parse(d.getAsJsonObject("assembly6"));
                } catch (RuntimeException ex) {
                    error(id, pack, "invalid assembly6: " + ex.getMessage());
                }
            }
            if (d.has("infinityWorkbench") || id.equals("INFINITY_FORGE")) {
                try {
                    InfinityExpansionMechanics.validate(id, d.getAsJsonObject("infinityWorkbench"));
                } catch (RuntimeException ex) {
                    error(id, pack, "invalid infinityWorkbench: " + ex.getMessage());
                }
            }

            // base must resolve to a real vanilla item
            if (!d.has("base")) {
                error(id, pack, "missing 'base'");
            } else {
                String base = d.get("base").getAsString();
                if (vanillaItem(base) == null) {
                    error(id, pack, "base '" + base + "' does not exist");
                }
            }

            if (d.has("guideHidden") && (!d.get("guideHidden").isJsonPrimitive()
                    || !d.get("guideHidden").getAsJsonPrimitive().isBoolean())) {
                error(id, pack, "guideHidden must be a boolean");
            }

            // charge_capacity must be a positive finite number when present
            if (d.has("charge_capacity")) {
                try {
                    float cap = d.get("charge_capacity").getAsFloat();
                    if (!(cap > 0) || Float.isNaN(cap) || Float.isInfinite(cap)) {
                        error(id, pack, "charge_capacity must be positive, got " + cap);
                    }
                } catch (RuntimeException ex) {
                    error(id, pack, "charge_capacity is not a number");
                }
            }

            // effect ids must resolve
            for (String key : new String[] {"effects", "armor_effects"}) {
                if (!d.has(key)) {
                    continue;
                }
                for (JsonElement el : d.getAsJsonArray(key)) {
                    JsonObject fo = el.getAsJsonObject();
                    String eff = fo.has("effect") ? fo.get("effect").getAsString()
                            : fo.has("id") ? fo.get("id").getAsString() : null;
                    if (eff == null || BuiltInRegistries.MOB_EFFECT.getValue(
                            Identifier.withDefaultNamespace(eff.toLowerCase())) == null) {
                        error(id, pack, key + ": unknown effect '" + eff + "'");
                    }
                }
            }

            // enchantment ids
            for (String key : new String[] {"enchantments", "enchants"}) {
                if (!d.has(key)) {
                    continue;
                }
                JsonElement enc = d.get(key);
                if (enc.isJsonArray()) {
                    for (JsonElement el : enc.getAsJsonArray()) {
                        checkEnchant(id, pack, key, el.getAsJsonObject().get("id").getAsString());
                    }
                } else if (enc.isJsonObject()) {
                    for (String k : enc.getAsJsonObject().keySet()) {
                        checkEnchant(id, pack, key, k);
                    }
                }
            }

            // entity refs
            for (String key : new String[] {"release"}) {
                if (d.has(key) && !isEntity(d.get(key).getAsString())) {
                    error(id, pack, key + ": unknown entity '" + d.get(key).getAsString() + "'");
                }
            }
            if (d.has("capture")) {
                JsonObject c = d.getAsJsonObject("capture");
                if (c.has("into") && SlimefunItems.get(c.get("into").getAsString()) == null) {
                    error(id, pack, "capture.into: unknown sf item '" + c.get("into").getAsString() + "'");
                }
                if (c.has("entities")) {
                    for (JsonElement en : c.getAsJsonArray("entities")) {
                        if (!isEntity(en.getAsString())) {
                            error(id, pack, "capture.entities: unknown entity '" + en.getAsString() + "'");
                        }
                    }
                }
            }
            if (d.has("soul_jar")) {
                JsonObject sj = d.getAsJsonObject("soul_jar");
                if (!isEntity(sj.get("mob").getAsString())) {
                    error(id, pack, "soul_jar.mob: unknown entity '" + sj.get("mob").getAsString() + "'");
                }
                if (sj.has("filled") && SlimefunItems.get(sj.get("filled").getAsString()) == null) {
                    error(id, pack, "soul_jar.filled: unknown sf item '" + sj.get("filled").getAsString() + "'");
                }
            }
            if (d.has("soul_jar_souls")) {
                JsonObject sj = d.getAsJsonObject("soul_jar_souls");
                if (!isEntity(sj.get("mob").getAsString())) {
                    error(id, pack, "soul_jar_souls.mob: unknown entity '" + sj.get("mob").getAsString() + "'");
                }
            }

            // plantable: produce + on
            if (d.has("plant")) {
                JsonObject pl = d.getAsJsonObject("plant");
                for (String key : new String[] {"produce", "into"}) {
                    if (pl.has(key)) {
                        for (JsonElement el : pl.getAsJsonArray(key)) {
                            String itemId = el.isJsonObject()
                                    ? el.getAsJsonObject().get("sf").getAsString()
                                    : el.getAsString();
                            if (SlimefunItems.get(itemId) == null && vanillaItem(itemId) == null) {
                                error(id, pack, "plant." + key + ": unknown item '" + itemId + "'");
                            }
                        }
                    }
                }
                if (pl.has("on")) {
                    for (JsonElement el : pl.getAsJsonArray("on")) {
                        String b = el.getAsString();
                        if (BuiltInRegistries.BLOCK.getValue(
                                Identifier.withDefaultNamespace(b.toLowerCase())) == null) {
                            error(id, pack, "plant.on: unknown block '" + b + "'");
                        }
                    }
                }
                if (pl.has("harvest")) {
                    String h = pl.get("harvest").getAsString();
                    boolean ok = h.startsWith("mc:")
                            ? vanillaItem(h.substring(3)) != null
                            : SlimefunItems.get(h) != null;
                    if (!ok) {
                        error(id, pack, "plant.harvest: unknown item '" + h + "'");
                    }
                }
                if (pl.has("harvest_pool")) {
                    for (JsonElement el : pl.getAsJsonArray("harvest_pool")) {
                        String h = el.getAsJsonObject().get("id").getAsString();
                        boolean ok = h.startsWith("mc:")
                                ? vanillaItem(h.substring(3)) != null
                                : SlimefunItems.get(h) != null;
                        if (!ok) {
                            error(id, pack, "plant.harvest_pool: unknown item '" + h + "'");
                        }
                    }
                }
            }

            // lucky table
            if (d.has("lucky")) {
                for (JsonElement le : d.getAsJsonArray("lucky")) {
                    JsonObject o = le.getAsJsonObject();
                    if (o.has("item") && SlimefunItems.get(o.get("item").getAsString()) == null
                            && vanillaItem(o.get("item").getAsString()) == null) {
                        error(id, pack, "lucky.item: unknown item '" + o.get("item").getAsString() + "'");
                    }
                    if (o.has("mob") && !isEntity(o.get("mob").getAsString())) {
                        error(id, pack, "lucky.mob: unknown entity '" + o.get("mob").getAsString() + "'");
                    }
                    if (o.has("effect") && BuiltInRegistries.MOB_EFFECT.getValue(
                            Identifier.withDefaultNamespace(
                                    o.get("effect").getAsString().toLowerCase())) == null) {
                        error(id, pack, "lucky.effect: unknown effect '" + o.get("effect").getAsString() + "'");
                    }
                }
            }

            // pet / pet_use / pet_produce
            for (String key : new String[] {"pet_produce", "produce"}) {
                if (d.has(key)) {
                    JsonElement p = d.get(key);
                    if (p.isJsonObject() && p.getAsJsonObject().has("item")
                            && SlimefunItems.get(p.getAsJsonObject().get("item").getAsString()) == null
                            && vanillaItem(p.getAsJsonObject().get("item").getAsString()) == null) {
                        error(id, pack, key + ".item: unknown item '"
                                + p.getAsJsonObject().get("item").getAsString() + "'");
                    }
                }
            }
        }
    }

    private static void lintRecipes() {
        if (SlimefunData.recipes == null) {
            return;
        }
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject r = el.getAsJsonObject();
            String type = r.has("type") ? r.get("type").getAsString() : "?";
            String group = r.has("group") ? r.get("group").getAsString() : "?";
            String label = type + "/" + group;

            if ("BUCKETING".equals(type)) {
                lintBucketRecipe(r, label);
            }
            if (r.has("out") && r.get("out").isJsonPrimitive()) {
                checkRef(label, "out", r.get("out").getAsString());
            } else if (r.has("out") && r.get("out").isJsonObject()) {
                JsonObject out = r.getAsJsonObject("out");
                if (out.has("sf")) {
                    checkSfRef(label, "out.sf", out.get("sf").getAsString());
                } else if (out.has("item")) {
                    checkVanillaRef(label, "out.item", out.get("item").getAsString());
                }
            }
            if (r.has("grid")) {
                boolean anyCell = false;
                int altarCell = 0;
                for (JsonElement cell : r.getAsJsonArray("grid")) {
                    if (cell.isJsonObject()) {
                        anyCell = true;
                        JsonObject g = cell.getAsJsonObject();
                        if (g.has("sf")) {
                            checkSfRef(label, "grid.sf", g.get("sf").getAsString());
                        } else if (g.has("item")) {
                            checkVanillaRef(label, "grid.item", g.get("item").getAsString());
                        }
                        // Ancient Altar pedestals and the hand-held catalyst move
                        // exactly one item per rite. Larger count requirements can
                        // never be satisfied physically (or would be under-consumed).
                        if ("ANCIENT_ALTAR".equals(type) && g.has("count")
                                && g.get("count").getAsInt() != 1) {
                            error(String.valueOf(r.get("out")), group,
                                    "Ancient Altar grid slot " + altarCell + " count must be 1, got "
                                            + g.get("count").getAsInt());
                        }
                    }
                    altarCell++;
                }
                // input-less recipe types (geo mining, guide info, mob drops)
                // legitimately have empty grids; crafting-machine types must not —
                // an empty crafting grid matches an empty dispenser and conjures
                // items from nothing.
                if (!anyCell && CRAFTING_TYPES.contains(type)) {
                    error(String.valueOf(r.get("out")), group,
                            "recipe type " + type + " has an all-empty grid"
                                    + " (would match an empty machine input)");
                }
            }
            if (r.has("in")) {
                checkRef(label, "in", r.get("in").getAsString());
            }
        }
        lintCostDominance();
    }

    /**
     * Horizons policy J2: when one output has two craftable recipes whose total
     * input counts differ by more than 4x, the cheaper one almost always is a
     * porting error (a Magic Workbench placeholder duplicating a fabricator or
     * altar recipe without its upstream stack counts). Guide-only recipes are
     * excluded — they are not craftable by definition.
     */
    private static void lintCostDominance() {
        Map<String, List<String>> costs = new java.util.HashMap<>();
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject r = el.getAsJsonObject();
            if (!r.has("grid") || !r.has("out") || !r.get("out").isJsonPrimitive()) {
                continue;
            }
            if (r.has("guideOnly") && r.get("guideOnly").getAsBoolean()) {
                continue;
            }
            int total = 0;
            boolean any = false;
            for (JsonElement cell : r.getAsJsonArray("grid")) {
                if (cell.isJsonObject()) {
                    any = true;
                    JsonObject g = cell.getAsJsonObject();
                    total += g.has("count") ? g.get("count").getAsInt() : 1;
                }
            }
            if (!any) {
                continue;
            }
            String type = r.has("type") ? r.get("type").getAsString() : "?";
            if (!SHAPED_CRAFTING_TYPES.contains(type)) {
                // process machines legitimately invert or recover shaped recipes at
                // a fraction of the input cost (decompressor, dissolver, salvager)
                continue;
            }
            costs.computeIfAbsent(r.get("out").getAsString(), k -> new ArrayList<>())
                    .add(type + "=" + total);
        }
        for (Map.Entry<String, List<String>> e : costs.entrySet()) {
            if (e.getValue().size() < 2) {
                continue;
            }
            int min = Integer.MAX_VALUE;
            int max = 0;
            for (String entry : e.getValue()) {
                int cost = Integer.parseInt(entry.substring(entry.indexOf('=') + 1));
                min = Math.min(min, cost);
                max = Math.max(max, cost);
            }
            if (min > 0 && max > 4 * min) {
                error(e.getKey(), Addons.addonOfItem(e.getKey()),
                        "cost-dominance: craftable recipes for one output differ in total"
                                + " input count by more than 4x " + e.getValue());
            }
        }
    }

    private static void lintBucketRecipe(JsonObject recipe, String label) {
        var out = recipe.get("out");
        if (out == null || !out.isJsonPrimitive() || !out.getAsJsonPrimitive().isString()
                || !SlimefunData.items.has(out.getAsString())) {
            error(label, "out", "BUCKETING requires a Slimefun item ID");
        }
        var chance = recipe.get("chance");
        if (chance == null || !chance.isJsonPrimitive() || !chance.getAsJsonPrimitive().isNumber()
                || !(chance.getAsDouble() > 0 && chance.getAsDouble() <= 1)) {
            error(label, "chance", "BUCKETING requires a probability in (0, 1]");
        }
        var sources = recipe.get("bucketSources");
        if (sources == null || !sources.isJsonArray() || sources.getAsJsonArray().isEmpty()) {
            error(label, "bucketSources", "BUCKETING requires at least one source block");
            return;
        }
        Set<Identifier> seen = new LinkedHashSet<>();
        for (JsonElement source : sources.getAsJsonArray()) {
            var id = source.isJsonPrimitive() && source.getAsJsonPrimitive().isString()
                    ? Identifier.tryParse(source.getAsString()) : null;
            if (id == null || !(BuiltInRegistries.BLOCK.getValue(id)
                    instanceof net.minecraft.world.level.block.BucketPickup) || !seen.add(id)) {
                error(label, "bucketSources", "expected a unique bucket-pickup block, got " + source);
            }
        }
    }

    private static void lintResearches() {
        if (SlimefunData.researches == null) {
            return;
        }
        Map<Integer, String> ids = new LinkedHashMap<>();
        Set<String> keys = new LinkedHashSet<>();
        for (JsonElement el : SlimefunData.researches) {
            JsonObject r = el.getAsJsonObject();
            String key = r.has("key") ? r.get("key").getAsString() : "?";
            if (!keys.add(key)) {
                error(key, "researches", "duplicate research key");
            }
            if (r.has("id")) {
                int numericId = r.get("id").getAsInt();
                String prior = ids.putIfAbsent(numericId, key);
                if (prior != null) {
                    error(key, "researches", "numeric id " + numericId + " already used by " + prior);
                }
            }
            if (r.has("items")) {
                for (JsonElement i : r.getAsJsonArray("items")) {
                    if (SlimefunItems.get(i.getAsString()) == null
                            && vanillaItem(i.getAsString()) == null) {
                        error(key, "researches", "unknown item '" + i.getAsString() + "'");
                    }
                }
            }
        }
    }

    private static void lintSlimeChem() {
        for (String error : ChemReactions.validate()) {
            error("slimechem chemistry", "slimechem", error);
        }
    }

    private static void lintElectric() {
        if (SlimefunData.electric == null || !SlimefunData.electric.has("machineConfig")) {
            return;
        }
        for (Map.Entry<String, JsonElement> e
                : SlimefunData.electric.getAsJsonObject("machineConfig").entrySet()) {
            if (SlimefunItems.get(e.getKey()) == null) {
                error(e.getKey(), "electric", "machineConfig references unknown item");
            }
            // Electric.init reads all four fields with no null tolerance — a missing
            // one crashes server startup (NPE), so this must fail the build.
            if (e.getValue().isJsonObject()) {
                for (String field : new String[] {"capacity", "energy", "speed", "class"}) {
                    if (!e.getValue().getAsJsonObject().has(field)) {
                        error(e.getKey(), "electric", "machineConfig missing required field '" + field + "'");
                    }
                }
                lintTier(e.getKey(), e.getValue().getAsJsonObject());
                // Fluffy* classes are dispatched by item id in FluffyElectric
                var cls = e.getValue().getAsJsonObject().get("class");
                if (cls != null && cls.getAsString().startsWith("Fluffy")
                        && !"FluffyChargingBench".equals(cls.getAsString())
                        && !com.slimefun.fabric.electric.FluffyElectric.owns(e.getKey())) {
                    error(e.getKey(), "electric", "no FluffyElectric behaviour for class " + cls.getAsString());
                }
            }
        }
        // machineRecipes ingredients: an "item" that is not a vanilla item resolves
        // to BARRIER at runtime (the vaporizer-salt bug class) — it was almost
        // certainly meant as an "sf" reference. Likewise dangling "sf" refs.
        if (SlimefunData.electric.has("machineRecipes")) {
            for (Map.Entry<String, JsonElement> cls
                    : SlimefunData.electric.getAsJsonObject("machineRecipes").entrySet()) {
                if (!cls.getValue().isJsonArray()) continue;
                for (JsonElement rEl : cls.getValue().getAsJsonArray()) {
                    if (!rEl.isJsonObject()) continue;
                    for (String side : new String[] {"in", "out"}) {
                        if (!rEl.getAsJsonObject().has(side)
                                || !rEl.getAsJsonObject().get(side).isJsonArray()) continue;
                        for (JsonElement ing : rEl.getAsJsonObject().getAsJsonArray(side)) {
                            if (!ing.isJsonObject()) continue;
                            JsonObject o = ing.getAsJsonObject();
                            if (o.has("unknown") && !"ElectricFurnace".equals(cls.getKey())) {
                                error(cls.getKey(), "electric", "machineRecipes " + side
                                        + " contains unparsed 'unknown' ingredient: " + o.get("unknown"));
                            }
                            if (o.has("item") && vanillaItem(o.get("item").getAsString()) == null) {
                                error(cls.getKey(), "electric", "machineRecipes " + side
                                        + " item '" + o.get("item").getAsString()
                                        + "' is not a vanilla item (meant as \"sf\"?)");
                            }
                            if (o.has("sf") && SlimefunItems.get(o.get("sf").getAsString()) == null) {
                                error(cls.getKey(), "electric", "machineRecipes " + side
                                        + " references unknown sf item '" + o.get("sf").getAsString() + "'");
                            }
                        }
                    }
                }
            }
        }
        // machineConfig class names must have a matching machineRecipes key when
        // class-driven recipes are the machine's only source (AVExpCrystallizer
        // vs EXPCrystallizer bug class: config class never matches recipe table).
        // Inverse direction: every machineRecipes key must be referenced by some
        // machineConfig class or machine id — orphaned recipe tables silently make
        // machines inert (the Vaporizer/GoldTransmuter/ConcreteFactory/CONVER
        // class-mismatch bug class, found 2026-12-24).
        if (SlimefunData.electric.has("machineRecipes")) {
            java.util.Set<String> referenced = new java.util.HashSet<>();
            for (Map.Entry<String, JsonElement> e
                    : SlimefunData.electric.getAsJsonObject("machineConfig").entrySet()) {
                referenced.add(e.getKey());
                if (e.getValue().isJsonObject() && e.getValue().getAsJsonObject().has("class")) {
                    referenced.add(e.getValue().getAsJsonObject().get("class").getAsString());
                }
            }
            for (Map.Entry<String, JsonElement> cls
                    : SlimefunData.electric.getAsJsonObject("machineRecipes").entrySet()) {
                if (!referenced.contains(cls.getKey())) {
                    error(cls.getKey(), "electric", "machineRecipes key is not referenced by any"
                            + " machineConfig class or id — recipes are orphaned and the machine is inert");
                }
            }
        }
        // Dead-machine detection (bug class): a typed machine recipe whose machine
        // item exists but has no machineConfig entry is INERT — the machine consumes
        // nothing and never runs. Warning-level until burn-down completes; flip to
        // error() once the list is empty.
        if (SlimefunData.electric.has("generators")) {
            for (Map.Entry<String, JsonElement> g
                    : SlimefunData.electric.getAsJsonObject("generators").entrySet()) {
                if (!g.getValue().isJsonObject()) continue;
                JsonObject go = g.getValue().getAsJsonObject();
                if (go.has("kind") && !com.slimefun.fabric.electric.Electric
                        .isSupportedGeneratorKind(go.get("kind").getAsString())) {
                    error(g.getKey(), "electric", "generator kind '" + go.get("kind").getAsString()
                            + "' is not handled by the runtime — generator is dead");
                }
                if (go.has("kind") && "supreme_mob".equals(go.get("kind").getAsString())
                        && com.slimefun.fabric.electric.Electric.parseGeneratorMobRange(go) == 0) {
                    error(g.getKey(), "electric", "supreme_mob generator requires a positive integer mobRange");
                }
                lintTier(g.getKey(), go);
            }
        }
        if (SlimefunData.electric.has("capacitors")) {
            for (Map.Entry<String, JsonElement> c
                    : SlimefunData.electric.getAsJsonObject("capacitors").entrySet()) {
                if (SlimefunItems.get(c.getKey()) == null) {
                    error(c.getKey(), "electric", "capacitor references unknown item");
                }
                if (c.getValue().isJsonObject()) {
                    JsonObject co = c.getValue().getAsJsonObject();
                    if (!co.has("capacity") || co.get("capacity").getAsLong() <= 0) {
                        error(c.getKey(), "electric", "capacitor object needs positive capacity");
                    }
                    lintTier(c.getKey(), co);
                } else if (!c.getValue().isJsonPrimitive() || c.getValue().getAsLong() <= 0) {
                    error(c.getKey(), "electric", "capacitor capacity must be positive");
                }
            }
        }
        java.util.Set<String> configured = new java.util.HashSet<>(
                SlimefunData.electric.getAsJsonObject("machineConfig").keySet());
        java.util.Set<String> deadTypes = new java.util.TreeSet<>();
        // types that are legitimately non-electric: multiblock machine types,
        // mob-drop/barter pseudo-types etc.
        java.util.Set<String> nonElectric = java.util.Set.of(
                "ENHANCED_CRAFTING_TABLE", "MAGIC_WORKBENCH", "ARMOR_FORGE", "ORE_CRUSHER",
                "COMPRESSOR", "PRESSURE_CHAMBER", "SMELTERY", "GRIND_STONE", "ORE_WASHER",
                "JUICER", "GOLD_PAN", "GEO_MINER", "OIL_PUMP", "ANCIENT_ALTAR", "FOOD_FABRICATOR",
                "FREEZER", "REFINERY", "HEATED_PRESSURE_CHAMBER", "FOOD_COMPOSTER", "AUTO_ENCHANTER",
                "AUTO_DISENCHANTER", "AUTO_ANVIL", "BOOK_BINDER", "XP_COLLECTOR", "PRODUCE_COLLECTOR",
                "REACTOR", "NUCLEAR_REACTOR", "NETHER_STAR_REACTOR", "MULTIBLOCK", "MOB_DROP",
                "KILLING", "BARTER", "VANILLA_CRAFTING_TABLE", "FURNACE", "BLAST_FURNACE", "SMOKER",
                "SMITHING_TABLE", "GRINDSTONE", "ANVIL", "BREWING_STAND", "CAULDRON", "COMPOSTER", "STORAGE_FORGE",
                "PICKAXE_OF_CONTAINMENT", "QUANTUM_WORKBENCH", TinkerWorkbenchMenu.RECIPE_TYPE,
                "METEOR_ATTRACTOR",
                // wired through dedicated mechanics classes rather than electric machineConfig:
                // AlchimiaVitaeMechanics STATIONS (click-activated altars), Cultivation kitchen
                // counters (KitchenMechanics/CultivationMechanics), and slimechem's RTG_1
                // isotope-decay pseudo-machine (recipes have empty grids by design — decay chains)
                "AV_ALTAR_OF_INFUSION", "AV_DIVINE_ALTAR", "AV_ORNATE_CAULDRON", "RTG_1",
                "CLT_COUNTER_CHOPPING", "CLT_COUNTER_MASHER", "CLT_COUNTER_SLICING",
                "CLT_COUNTER_GRINDER", "CLT_COUNTER_BLENDER");
        // multiblock machine types are non-electric by design: machines.json keys are
        // CamelCase (NanobotCrafter) — convert to UPPER_SNAKE for comparison with recipe types
        java.util.Set<String> multiblockTypes = new java.util.HashSet<>();
        if (SlimefunData.machines != null) {
            for (String key : SlimefunData.machines.keySet()) {
                multiblockTypes.add(key.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(java.util.Locale.ROOT));
                // multiblock grids are always 3x3 — a short grid crashes every
                // interact on the trigger block (exoticgarden Kitchen dedup
                // extraction bug: consecutive duplicate blocks collapsed)
                com.google.gson.JsonObject def = SlimefunData.machines.getAsJsonObject(key);
                if (def.has("grid") && def.getAsJsonArray("grid").size() != 9) {
                    error(key, "machines", "grid must have exactly 9 entries, found "
                            + def.getAsJsonArray("grid").size());
                }
            }
        }
        if (SlimefunData.recipes != null) {
            for (JsonElement el : SlimefunData.recipes) {
                com.google.gson.JsonObject r = el.getAsJsonObject();
                if (!r.has("type")) {
                    continue;
                }
                String type = r.get("type").getAsString();
                if (!configured.contains(type) && !nonElectric.contains(type) && !multiblockTypes.contains(type)
                        && SlimefunItems.get(type) != null
                        && type.chars().allMatch(ch -> ch == '_' || Character.isUpperCase(ch) || Character.isDigit(ch))) {
                    deadTypes.add(type);
                }
            }
        }
        for (String type : deadTypes) {
            SlimefunMod.LOGGER.warn("DataLint DEAD_MACHINE {}: typed recipes exist but machineConfig"
                    + " does not activate it — machine is inert", type);
        }
        if (!deadTypes.isEmpty()) {
            SlimefunMod.LOGGER.warn("DataLint: {} dead machine types (see DEAD_MACHINE warnings)", deadTypes.size());
        }
    }


    /** Horizons energy-tier metadata: absent means tier 0; present must be 0..11. */
    private static void lintTier(String id, JsonObject obj) {
        if (!obj.has("tier")) {
            return;
        }
        try {
            int tier = obj.get("tier").getAsInt();
            if (tier < 0 || tier > 11) {
                error(id, "electric", "tier must be in 0..11, got " + tier);
            }
        } catch (RuntimeException ex) {
            error(id, "electric", "tier is not an integer");
        }
    }

    /** CrystamaeHistoria additive annotations: liquefaction liquid tables and rune recipes. */
    private static void lintCrystamae() {
        Set<String> types = Set.of("ELEMENTAL", "MECHANICAL", "ALCHEMICAL", "HISTORICAL",
                "HUMAN", "ANIMAL", "CELESTIAL", "VOID", "PHILOSOPHICAL");
        Set<String> requirements = Set.of("day", "night", "clear_weather", "storm", "beach_biome",
                "christmas", "valentines", "birthday_cheesy", "birthday_bwhite", "birthday_decoy",
                "birthday_oddish", "tenth_anniversary", "max_story_rank", "max_spell_rank",
                "max_gilding_rank");
        if (SlimefunData.recipes != null) {
            for (JsonElement el : SlimefunData.recipes) {
                JsonObject r = el.getAsJsonObject();
                if (!r.has("liquefaction")) {
                    continue;
                }
                String out = r.has("out") ? r.get("out").getAsString() : "?";
                JsonObject liq = r.getAsJsonObject("liquefaction");
                if (!liq.has("liquid") || !liq.get("liquid").isJsonObject()) {
                    error(out, "crystamaehistoria", "liquefaction missing liquid object");
                    continue;
                }
                JsonObject liquid = liq.getAsJsonObject("liquid");
                if (liquid.size() != 3) {
                    error(out, "crystamaehistoria", "liquefaction must require exactly 3 crysta types");
                }
                for (Map.Entry<String, JsonElement> entry : liquid.entrySet()) {
                    if (!types.contains(entry.getKey())) {
                        error(out, "crystamaehistoria", "unknown liquefaction crysta type '"
                                + entry.getKey() + "'");
                    } else if (entry.getValue().getAsInt() <= 0) {
                        error(out, "crystamaehistoria", "liquefaction amount must be positive for "
                                + entry.getKey());
                    }
                }
                if (liq.has("requirement") && !requirements.contains(liq.get("requirement").getAsString())) {
                    error(out, "crystamaehistoria", "unknown liquefaction requirement '"
                            + liq.get("requirement").getAsString() + "'");
                }
                if (!r.has("grid") || !r.getAsJsonArray("grid").get(4).isJsonObject()) {
                    error(out, "crystamaehistoria", "liquefaction recipe has no center input");
                }
            }
        }
        for (String detail : CrystamaeRunes.validateRawData()) {
            error("crystamae_runes", "crystamaehistoria", detail);
        }
        lintRecipeMatchingInvariants();
    }

    /**
     * Scans every runtime recipe table for subset shadowing and exact-input
     * collisions that would make recipes uncraftable or steal inputs.
     */
    private static void lintRecipeMatchingInvariants() {
        // 1. Electric machines using the generic recipe loop: no earlier recipe's
        // input multiset may be a strict subset of a later recipe's input multiset.
        if (SlimefunData.electric != null && SlimefunData.electric.has("machineConfig")) {
            for (String id : SlimefunData.electric.getAsJsonObject("machineConfig").keySet()) {
                if (com.slimefun.fabric.electric.Electric.isRecipeEngineBypassed(id)) {
                    continue;
                }
                var recipes = com.slimefun.fabric.electric.Electric.recipesFor(id);
                List<Map<String, Integer>> bags = new ArrayList<>(recipes.size());
                for (var r : recipes) {
                    Map<String, Integer> bag = new java.util.HashMap<>();
                    for (var in : r.in()) {
                        bag.merge(ingredientKey(in), in.count(), Integer::sum);
                    }
                    bags.add(bag);
                }
                for (int i = 0; i < bags.size(); i++) {
                    Map<String, Integer> a = bags.get(i);
                    if (a.isEmpty()) continue;
                    int totalA = a.values().stream().mapToInt(Integer::intValue).sum();
                    int sizeA = recipes.get(i).in().size();
                    for (int j = 0; j < bags.size(); j++) {
                        if (i == j) continue;
                        Map<String, Integer> b = bags.get(j);
                        if (isStrictSubset(a, b)) {
                            int totalB = b.values().stream().mapToInt(Integer::intValue).sum();
                            int sizeB = recipes.get(j).in().size();
                            boolean bBeatsA = totalB > totalA
                                    || (totalB == totalA && (sizeB > sizeA || (sizeB == sizeA && j < i)));
                            if (!bBeatsA) {
                                error(id, "recipes", "electric recipe #" + i + " " + a
                                        + " shadows #" + j + " " + b);
                            }
                        }
                    }
                }
            }
        }
        // 2. Single-slot multiblocks: no two recipes may share the exact same
        // input (item + count) while producing different outputs.
        for (String type : List.of("GRIND_STONE", "ORE_CRUSHER", "COMPRESSOR", "PRESSURE_CHAMBER", "JUICER")) {
            Map<String, String> seen = new java.util.HashMap<>();
            for (var r : com.slimefun.fabric.crafting.SlimefunRecipes.singleRecipes(type)) {
                String inKey = ingredientKey(r.in()) + "x" + r.in().count();
                String outKey = ingredientKey(r.out()) + "x" + r.out().count();
                String prev = seen.putIfAbsent(inKey, outKey);
                if (prev != null && !prev.equals(outKey)) {
                    error(type, "recipes", "single-slot input " + inKey + " maps to both "
                            + prev + " and " + outKey);
                }
            }
        }
        // 3. Manual mill: no two recipes may share the exact same grid while
        // producing different outputs.
        Map<String, String> millSeen = new java.util.HashMap<>();
        for (var r : com.slimefun.fabric.crafting.SlimefunRecipes.gridRecipes("MANUALMILL")) {
            StringBuilder sb = new StringBuilder();
            for (var in : r.grid()) {
                sb.append(in == null ? "." : ingredientKey(in) + "x" + in.count()).append('|');
            }
            String outKey = ingredientKey(r.out()) + "x" + r.out().count();
            String prev = millSeen.putIfAbsent(sb.toString(), outKey);
            if (prev != null && !prev.equals(outKey)) {
                error("MANUALMILL", "recipes", "grid " + sb + " maps to both " + prev + " and " + outKey);
            }
        }
    }

    private static String ingredientKey(com.slimefun.fabric.crafting.Ingredient in) {
        if (in.sfId() != null) {
            return "sf:" + in.sfId();
        }
        return "item:" + BuiltInRegistries.ITEM.getKey(in.item()).getPath();
    }

    private static boolean isStrictSubset(Map<String, Integer> a, Map<String, Integer> b) {
        if (a.size() > b.size()) {
            return false;
        }
        boolean strictlyLess = false;
        for (var e : a.entrySet()) {
            int bv = b.getOrDefault(e.getKey(), 0);
            if (bv < e.getValue()) {
                return false;
            }
            if (bv > e.getValue()) {
                strictlyLess = true;
            }
        }
        return strictlyLess || b.size() > a.size();
    }

    private static void checkRef(String label, String field, String ref) {
        if (SlimefunItems.get(ref) == null && vanillaItem(ref) == null) {
            error(label + " " + field, "recipes", "unknown ref '" + ref + "'");
        }
    }

    private static void checkSfRef(String label, String field, String ref) {
        if (SlimefunItems.get(ref) == null) {
            error(label + " " + field, "recipes", "unknown slimefun ref '" + ref + "'");
        }
    }

    private static void checkVanillaRef(String label, String field, String ref) {
        if (vanillaItem(ref) == null) {
            error(label + " " + field, "recipes", "unknown vanilla item '" + ref + "'");
        }
    }

    private static void checkEnchant(String id, String pack, String key, String ench) {
        var access = SlimefunItems.registryAccess;
        if (access == null) {
            return;
        }
        boolean exists = access.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.ENCHANTMENT,
                        Identifier.withDefaultNamespace(ench.toLowerCase())))
                .isPresent();
        if (!exists) {
            error(id, pack, key + ": unknown enchantment '" + ench + "'");
        }
    }

    /** InfinityExpansion singularity costs are data-owned; validate the table,
     * duplicate inputs, outputs and guide recipe counts against that one source. */
    private static void lintSingularities() {
        var materials = InfinityExpansionMechanics.singularityMaterials();
        if (materials.isEmpty()) {
            error("singularities", "infinityexpansion", "missing singularity material table");
            return;
        }
        Set<String> inputs = new LinkedHashSet<>();
        for (var material : materials.values()) {
            String output = material.name() + "_SINGULARITY";
            if (!material.name().matches("[A-Z0-9]+")) {
                error(material.name(), "infinityexpansion", "singularity material key must be uppercase letters/digits");
            }
            if (material.cost() <= 0) {
                error(output, "infinityexpansion", "singularity cost must be positive");
            }
            boolean vanilla = material.input().startsWith("minecraft:");
            if (vanilla ? vanillaItem(material.input()) == null : SlimefunItems.get(material.input()) == null) {
                error(output, "infinityexpansion", "unknown singularity input '" + material.input() + "'");
            }
            if (!inputs.add(material.input())) {
                error(output, "infinityexpansion", "duplicate singularity input '" + material.input() + "'");
            }
            if (SlimefunItems.get(output) == null) {
                error(output, "infinityexpansion", "singularity output item does not exist");
            }
            if ("INFINITY".equals(material.name())) {
                continue; // the Infinity Constructor has no legacy 3x3 guide card
            }
            var recipes = com.slimefun.fabric.crafting.SlimefunRecipes.gridRecipes("SINGULARITY_CONSTRUCTOR")
                    .stream().filter(r -> output.equals(r.out().sfId())).toList();
            if (recipes.isEmpty()) {
                error(output, "infinityexpansion", "missing SINGULARITY_CONSTRUCTOR guide recipe");
                continue;
            }
            for (var recipe : recipes) {
                var input = recipe.grid()[0];
                if (input == null) {
                    error(output, "infinityexpansion", "constructor guide recipe has no input");
                    continue;
                }
                String actual = input.sfId() != null ? input.sfId()
                        : BuiltInRegistries.ITEM.getKey(input.item()).toString();
                if (!material.input().equals(actual)) {
                    error(output, "infinityexpansion", "guide input " + actual
                            + " does not match data input " + material.input());
                }
                if (input.count() != material.cost()) {
                    error(output, "infinityexpansion", "guide count " + input.count()
                            + " does not match data cost " + material.cost());
                }
            }
        }
    }

    /** Horizons production-spine invariant: configured capstones must remain
     * reachable when GEO sources, machine recipes, ordinary recipes and drops
     * are folded into one item-flow graph. Other unreachable productions are
     * warning-only while the catalog burn-down continues. */
    private static void lintReachability() {
        var report = ReachabilityLint.analyze();
        for (var missing : report.missingTargets().entrySet()) {
            error(missing.getKey(), "horizons", "unreachable from vanilla items through recipes,"
                    + " machine recipes, GEO resources and drops");
        }
        if (!report.exemptedByCategory().isEmpty()) {
            SlimefunMod.LOGGER.info("DataLint reachability: exempted by category {}", report.exemptedByCategory());
        }
        if (!report.unreachableCraftables().isEmpty()) {
            SlimefunMod.LOGGER.warn("DataLint reachability: {} unreachable craftable item(s): {}",
                    report.unreachableCraftables().size(), report.unreachableCraftables());
        }
    }

    /** geo_resources.json: every entry needs a resolvable item, sane numbers,
     * well-formed biome/dimension keys, and at least one supply entry. */
    /** Horizons fx.json (art direction 4.5): particles/sounds must resolve,
     *  colours must resolve in the palette, budgets must hold. */
    private static void lintHorizonsFx() {
        try {
            var root = com.slimefun.fabric.horizons.FxTimeline.data();
            var timelines = root.getAsJsonObject("timelines");
            if (timelines == null || timelines.size() == 0) {
                error("fx", "horizons", "fx.json has no timelines");
                return;
            }
            for (var e : timelines.entrySet()) {
                for (String issue : com.slimefun.fabric.horizons.FxTimeline.validate(
                        e.getKey(), e.getValue().getAsJsonObject())) {
                    error("fx/" + e.getKey(), "horizons", issue);
                }
            }
            // formation/collapse cinematics: every structure tier in
            // structures.json needs its formation timeline, and the ambient
            // section must stay inside the art vocabulary
            try (var structIn = DataLint.class.getResourceAsStream("/slimefun/horizons/structures.json")) {
                if (structIn != null) {
                    var structures = com.google.gson.JsonParser.parseReader(
                            new java.io.InputStreamReader(structIn, java.nio.charset.StandardCharsets.UTF_8))
                            .getAsJsonObject();
                    var tiers = new java.util.TreeSet<Integer>();
                    for (var se : structures.entrySet()) {
                        var sd = se.getValue().getAsJsonObject();
                        int tier = sd.has("tier") ? sd.get("tier").getAsInt() : -1;
                        if (tier < 1 || tier > 11) {
                            error("structures/" + se.getKey(), "horizons", "tier " + tier + " outside 1-11");
                        } else {
                            tiers.add(tier);
                        }
                    }
                    for (int tier : tiers) {
                        if (!timelines.has("formation_t" + tier)) {
                            error("fx/formation_t" + tier, "horizons",
                                    "no formation cinematic for structure tier " + tier);
                        }
                    }
                    if (!timelines.has("collapse")) {
                        error("fx/collapse", "horizons", "no unformation collapse timeline");
                    }
                }
            } catch (java.io.IOException io) {
                error("structures", "horizons", "could not read structures.json: " + io.getMessage());
            }
            if (root.has("ambient")) {
                var ambient = root.getAsJsonObject("ambient");
                var disciplines = com.slimefun.fabric.horizons.Palette.disciplines();
                if (!ambient.has("interval") || ambient.get("interval").getAsInt() < 1) {
                    error("fx/ambient", "horizons", "ambient interval must be a positive integer");
                }
                if (!ambient.has("chunkBudget") || ambient.get("chunkBudget").getAsInt() < 1
                        || ambient.get("chunkBudget").getAsInt() > 100) {
                    error("fx/ambient", "horizons", "ambient chunkBudget must be 1-100");
                }
                for (String key : ambient.keySet()) {
                    if (key.startsWith("_") || key.equals("interval") || key.equals("chunkBudget")) {
                        continue;
                    }
                    if (key.equals("shimmer")) {
                        var shimmer = ambient.getAsJsonObject(key);
                        for (String field : java.util.List.of("interval", "count", "positionsPerRound")) {
                            if (shimmer.has(field) && shimmer.get(field).getAsInt() < 1) {
                                error("fx/ambient/shimmer", "horizons",
                                        field + " must be a positive integer");
                            }
                        }
                        int shimmerCount = shimmer.has("count") ? shimmer.get("count").getAsInt() : 1;
                        if (shimmerCount > 8) {
                            error("fx/ambient/shimmer", "horizons",
                                    "count " + shimmerCount + " outside 1-8 (ambient must stay whisper-quiet)");
                        }
                        continue;
                    }
                    if (!disciplines.containsKey(key)) {
                        error("fx/ambient/" + key, "horizons", "unknown discipline '" + key + "'");
                        continue;
                    }
                    var spec = ambient.getAsJsonObject(key);
                    for (String variantName : java.util.List.of("idle", "working")) {
                        if (!spec.has(variantName)) {
                            error("fx/ambient/" + key, "horizons", "missing '" + variantName + "' variant");
                            continue;
                        }
                        var variant = spec.getAsJsonObject(variantName);
                        String particle = variant.has("particle") ? variant.get("particle").getAsString() : "dust";
                        if (com.slimefun.fabric.horizons.FxTimeline.particle(particle, variant) == null) {
                            error("fx/ambient/" + key, "horizons",
                                    variantName + " particle '" + particle + "' does not resolve");
                        }
                        int count = variant.has("count") ? variant.get("count").getAsInt() : 1;
                        if (count < 1 || count > 8) {
                            error("fx/ambient/" + key, "horizons",
                                    variantName + " count " + count + " outside 1-8 (ambient must stay whisper-quiet)");
                        }
                    }
                }
            }
            // multiblock dressing: machine names must be real multiblocks,
            // disciplines in the palette vocabulary, rigs present in rigs.json,
            // the shared timeline must exist
            if (root.has("multiblock")) {
                var mb = root.getAsJsonObject("multiblock");
                if (!mb.has("cooldown") || mb.get("cooldown").getAsInt() < 1) {
                    error("fx/multiblock", "horizons", "cooldown must be a positive integer");
                }
                String mbTimeline = mb.has("timeline") ? mb.get("timeline").getAsString() : "multiblock_craft";
                if (!timelines.has(mbTimeline)) {
                    error("fx/multiblock", "horizons", "timeline '" + mbTimeline + "' does not exist");
                }
                var disciplines = com.slimefun.fabric.horizons.Palette.disciplines();
                var rigsRoot = com.slimefun.fabric.horizons.Rigs.data();
                java.util.Set<String> machineNames = new java.util.HashSet<>();
                for (var me : SlimefunData.machines.entrySet()) {
                    machineNames.add(me.getKey());
                }
                if (!mb.has("machines")) {
                    error("fx/multiblock", "horizons", "no machines mapping");
                } else {
                    for (var me : mb.getAsJsonObject("machines").entrySet()) {
                        if (!machineNames.contains(me.getKey())) {
                            error("fx/multiblock/" + me.getKey(), "horizons", "not a multiblock machine");
                            continue;
                        }
                        var entry = me.getValue().getAsJsonObject();
                        if (!entry.has("discipline") || !disciplines.containsKey(entry.get("discipline").getAsString())) {
                            error("fx/multiblock/" + me.getKey(), "horizons", "unknown discipline");
                        }
                        if (entry.has("rig")) {
                            String rigName = entry.get("rig").getAsString();
                            var rigDef = rigsRoot.has(rigName) ? rigsRoot.getAsJsonObject(rigName) : null;
                            if (rigDef == null) {
                                error("fx/multiblock/" + me.getKey(), "horizons",
                                        "rig '" + rigName + "' not in rigs.json");
                            } else if (!rigDef.has("coreBlock")) {
                                error("fx/multiblock/" + me.getKey(), "horizons",
                                        "rig '" + rigName + "' has no coreBlock — the sweep could not "
                                                + "retire accents of broken multiblocks");
                            }
                        }
                    }
                }
            }
            lintHorizonsSounds();
            lintSealArt(root);
        } catch (RuntimeException ex) {
            error("fx", "horizons", "fx.json failed to load: " + ex.getMessage());
        }
    }

    /** Seal art data: every HZ_SEAL_* item has its seal_* palette key (the rite
     *  particles and the item icon both resolve from it — a missing key silently
     *  fell back to generic witch sparks before) and a custom-model-data entry
     *  for its animated icon. */
    private static void lintSealArt(com.google.gson.JsonObject fxRoot) {
        try (var in = DataLint.class.getResourceAsStream("/slimefun/addons/horizons.json")) {
            if (in == null) {
                return;
            }
            var addons = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            var items = addons.getAsJsonObject("items");
            if (items == null) {
                return;
            }
            var palette = fxRoot != null && fxRoot.has("palette") ? fxRoot.getAsJsonObject("palette") : null;
            com.google.gson.JsonObject modelData = null;
            try (var mdIn = DataLint.class.getResourceAsStream("/slimefun/model_data.json")) {
                if (mdIn != null) {
                    modelData = com.google.gson.JsonParser.parseReader(
                            new java.io.InputStreamReader(mdIn, java.nio.charset.StandardCharsets.UTF_8))
                            .getAsJsonObject();
                }
            }
            for (String id : items.keySet()) {
                if (!id.startsWith("HZ_SEAL_")) {
                    continue;
                }
                String key = "seal_" + id.substring("HZ_SEAL_".length())
                        .toLowerCase(java.util.Locale.ROOT);
                if (palette == null || !palette.has(key)) {
                    error("fx/palette", "horizons", id + " has no palette key " + key
                            + " — its rite and icon have no colour");
                }
                if (modelData == null || !modelData.has(id)) {
                    error("model_data", "slimefun", id + " has no custom model data entry"
                            + " — its animated seal icon cannot reach the client");
                }
            }
        } catch (java.io.IOException | RuntimeException ex) {
            error("seals", "horizons", "seal art lint failed to read data: " + ex.getMessage());
        }
    }

    /** Horizons materials.json (art direction 2.5): every icon assignment is a
     *  real item whose base matches, form/tier/discipline stay in the art
     *  vocabulary, and the item carries reserved-range custom model data. */
    private static JsonObject modelDataBaseline;

    private static JsonObject modelDataBaseline() {
        if (modelDataBaseline == null) {
            try (var in = DataLint.class.getResourceAsStream("/slimefun/model_data_baseline.json")) {
                if (in == null) {
                    error("model_data", "slimefun",
                            "model_data_baseline.json missing — without it reassignment checks are disabled");
                    return null;
                }
                modelDataBaseline = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            } catch (RuntimeException | java.io.IOException ex) {
                error("model_data", "slimefun", "could not read model_data_baseline.json: " + ex.getMessage());
                return null;
            }
        }
        return modelDataBaseline;
    }

    /** model_data.json is append-only: custom model data is baked into items
     *  already in player inventories, so reassigning an id silently re-skins
     *  or de-skins existing items. Guards: no duplicate keys in the raw file
     *  (Gson's last-wins parsing hides them) and every committed-baseline
     *  assignment survives with its exact value. New assignments append to
     *  both files together (tools/guitex/allocate_icon_cmd.py). */
    private static void lintModelData() {
        java.util.List<String> lines;
        try (var in = DataLint.class.getResourceAsStream("/slimefun/model_data.json")) {
            if (in == null) {
                error("model_data", "slimefun", "model_data.json missing");
                return;
            }
            lines = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    .lines().toList();
        } catch (java.io.IOException ex) {
            error("model_data", "slimefun", "could not read model_data.json: " + ex.getMessage());
            return;
        }
        var seen = new java.util.HashSet<String>();
        var duplicates = new java.util.TreeSet<String>();
        var keyPattern = java.util.regex.Pattern.compile("\"([^\"]+)\"\\s*:");
        String wholeFile = String.join("\n", lines);
        for (var m = keyPattern.matcher(wholeFile); m.find();) {
            if (!seen.add(m.group(1))) {
                duplicates.add(m.group(1));
            }
        }
        for (String dup : duplicates) {
            error("model_data", "slimefun",
                    "duplicate key '" + dup + "' — last-wins parsing silently reassigns custom model data");
        }
        // two ids sharing one number is a merge-time collision: parallel branches
        // each allocate the lowest free value, and last-wins in the item dispatch
        // then silently drops one icon
        JsonObject forValues = com.google.gson.JsonParser.parseString(wholeFile).getAsJsonObject();
        var byValue = new java.util.HashMap<Integer, String>();
        var valueCollisions = new java.util.TreeSet<String>();
        for (var e : forValues.entrySet()) {
            String prior = byValue.put(e.getValue().getAsInt(), e.getKey());
            if (prior != null) {
                valueCollisions.add(prior + " + " + e.getKey() + " = " + e.getValue().getAsInt());
            }
        }
        for (String collision : valueCollisions) {
            error("model_data", "slimefun",
                    "custom model data value collision: " + collision
                            + " — one of the two branches must be reallocated with tools/guitex/allocate_icon_cmd.py");
        }
        JsonObject baseline = modelDataBaseline();
        if (baseline != null) {
            JsonObject current = com.google.gson.JsonParser.parseString(String.join("\n", lines)).getAsJsonObject();
            for (var e : baseline.entrySet()) {
                if (!current.has(e.getKey())) {
                    error("model_data", "slimefun",
                            "baseline assignment '" + e.getKey() + "' removed — assignments are append-only");
                } else if (current.get(e.getKey()).getAsInt() != e.getValue().getAsInt()) {
                    error("model_data", "slimefun",
                            "baseline assignment '" + e.getKey() + "' changed " + e.getValue().getAsInt()
                                    + " -> " + current.get(e.getKey()).getAsInt()
                                    + " — items already in inventories carry the original value");
                }
            }
        }
    }

    private static void lintHorizonsMaterials() {
        java.util.Set<String> forms = java.util.Set.of(
                "ingot", "dust", "shard", "crystal", "core", "cell", "plate", "circuit", "wire");
        try {
            JsonObject root;
            try (var in = DataLint.class.getResourceAsStream("/slimefun/horizons/materials.json")) {
                if (in == null) {
                    return;
                }
                root = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
            JsonObject modelData;
            try (var in = DataLint.class.getResourceAsStream("/slimefun/model_data.json")) {
                modelData = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
            var paletteDisciplines = com.slimefun.fabric.horizons.Palette.disciplines();
            for (var e : root.getAsJsonObject("items").entrySet()) {
                String id = e.getKey();
                var spec = e.getValue().getAsJsonObject();
                if (!SlimefunData.items.has(id)) {
                    error("materials/" + id, "horizons", "unknown item id");
                    continue;
                }
                if (!forms.contains(spec.get("form").getAsString())) {
                    error("materials/" + id, "horizons", "unknown form '" + spec.get("form").getAsString() + "'");
                }
                int tier = spec.get("tier").getAsInt();
                if (tier < 0 || tier > 11) {
                    error("materials/" + id, "horizons", "tier " + tier + " outside 0-11");
                }
                if (spec.has("discipline") && !paletteDisciplines.containsKey(spec.get("discipline").getAsString())) {
                    error("materials/" + id, "horizons", "unknown discipline '" + spec.get("discipline").getAsString() + "'");
                }
                String realBase = SlimefunData.items.getAsJsonObject(id).get("base").getAsString().toLowerCase();
                if (!realBase.equals(spec.get("base").getAsString())) {
                    error("materials/" + id, "horizons",
                            "base '" + spec.get("base").getAsString() + "' != item base '" + realBase + "'");
                }
                if (!modelData.has(id)) {
                    error("materials/" + id, "horizons", "no custom model data entry in model_data.json");
                } else {
                    int cmd = modelData.get(id).getAsInt();
                    boolean snhRange = cmd >= 2400000 && cmd <= 2409999;
                    boolean legacyAssigned = !id.startsWith("HZ_") && !id.startsWith("SNH_")
                            && cmd >= 2200000 && cmd < 2400000;
                    if (!snhRange && !legacyAssigned) {
                        error("materials/" + id, "horizons", "custom model data outside the SNH reserved range");
                    }
                }
            }
        } catch (RuntimeException | java.io.IOException ex) {
            error("materials", "horizons", "could not validate materials.json: " + ex.getMessage());
        }
    }

    /** Horizons material_families.json (unified material families): every entry
     *  is a real item whose base matches, the form is in the icon vocabulary,
     *  the material hue is a hex colour, and the item carries custom model data
     *  (the dispatch re-point targets the same value — ids/CMDs append-only). */
    private static void lintMaterialFamilies() {
        java.util.Set<String> forms = java.util.Set.of(
                "ingot", "dust", "shard", "crystal", "core", "cell", "plate", "circuit", "wire");
        try {
            JsonObject root;
            try (var in = DataLint.class.getResourceAsStream("/slimefun/horizons/material_families.json")) {
                if (in == null) {
                    error("material_families", "horizons", "material_families.json missing");
                    return;
                }
                root = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
            JsonObject modelData;
            try (var in = DataLint.class.getResourceAsStream("/slimefun/model_data.json")) {
                modelData = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
            }
            for (var e : root.getAsJsonObject("items").entrySet()) {
                String id = e.getKey();
                var spec = e.getValue().getAsJsonObject();
                if (!SlimefunData.items.has(id)) {
                    error("material_families/" + id, "horizons", "unknown item id");
                    continue;
                }
                if (!forms.contains(spec.get("form").getAsString())) {
                    error("material_families/" + id, "horizons",
                            "unknown form '" + spec.get("form").getAsString() + "'");
                }
                String realBase = SlimefunData.items.getAsJsonObject(id).get("base").getAsString().toLowerCase();
                if (!realBase.equals(spec.get("base").getAsString())) {
                    error("material_families/" + id, "horizons",
                            "base '" + spec.get("base").getAsString() + "' != item base '" + realBase + "'");
                }
                if (!spec.get("material").getAsString().matches("#[0-9A-Fa-f]{6}")) {
                    error("material_families/" + id, "horizons",
                            "material hue '" + spec.get("material").getAsString() + "' is not a hex colour");
                }
                if (!modelData.has(id)) {
                    error("material_families/" + id, "horizons", "no custom model data entry in model_data.json");
                }
                if (id.startsWith("HZ_SEAL_") || id.startsWith("STILL_")) {
                    error("material_families/" + id, "horizons", "seal/still-path items must not enter the material grid");
                }
            }
        } catch (RuntimeException | java.io.IOException ex) {
            error("material_families", "horizons", "could not validate material_families.json: " + ex.getMessage());
        }
    }

    /** Mushroom multipart carrier allocations: ids must be real items whose
     *  vanilla base matches the allocated mushroom block type (placement rewrite
     *  keys off the placed base), face bits must stay inside 0-62 (63 is the
     *  all-true vanilla default state, never allocated), and (type, bits) pairs
     *  must be unique. */
    private static void lintMushroomCarriers() {
        var typeBases = Map.of(
                "brown", "BROWN_MUSHROOM_BLOCK",
                "red", "RED_MUSHROOM_BLOCK",
                "stem", "MUSHROOM_STEM");
        var combos = new java.util.HashSet<String>();
        for (var e : com.slimefun.fabric.MushroomCarriers.MAP.entrySet()) {
            String id = e.getKey();
            var carrier = e.getValue();
            if (!SlimefunData.items.has(id)) {
                error("mushroom_carriers/" + id, "horizons", "unknown item id");
                continue;
            }
            if (!typeBases.containsKey(carrier.block())) {
                error("mushroom_carriers/" + id, "horizons", "unknown mushroom type '" + carrier.block() + "'");
                continue;
            }
            String base = SlimefunData.items.get(id).getAsJsonObject().has("base")
                    ? SlimefunData.items.get(id).getAsJsonObject().get("base").getAsString() : "";
            if (!typeBases.get(carrier.block()).equals(base)) {
                error("mushroom_carriers/" + id, "horizons",
                        "base '" + base + "' does not match allocated type " + carrier.block()
                                + " (" + typeBases.get(carrier.block()) + ")");
            }
            if (carrier.bits() < 0 || carrier.bits() > 62) {
                error("mushroom_carriers/" + id, "horizons",
                        "face bits " + carrier.bits() + " outside 0-62 (63 is the vanilla default state)");
            }
            if (!combos.add(carrier.block() + ";" + carrier.bits())) {
                error("mushroom_carriers/" + id, "horizons",
                        "duplicate allocation " + carrier.block() + "/" + carrier.bits());
            }
            if (com.slimefun.fabric.Carriers.MAP.containsKey(id)) {
                error("mushroom_carriers/" + id, "horizons",
                        "id is allocated in both the note-block and mushroom carrier families");
            }
        }
    }

    /** Horizons sounds.json (audio identity): cue sound ids must be well-formed,
     *  categories inside the vocabulary, vanilla fallbacks must resolve in the
     *  sound registry, volumes/pitches positive, the chunk budget sane, and the
     *  per-discipline cue families must cover the palette disciplines. */
    private static void lintHorizonsSounds() {
        try {
            var root = com.slimefun.fabric.horizons.SnhSounds.data();
            var cues = root.getAsJsonObject("cues");
            if (cues == null || cues.size() == 0) {
                error("sounds", "horizons", "sounds.json has no cues");
                return;
            }
            if (!root.has("chunkBudget") || root.get("chunkBudget").getAsInt() < 1
                    || root.get("chunkBudget").getAsInt() > 100) {
                error("sounds", "horizons", "chunkBudget must be 1-100");
            }
            var categories = java.util.Set.of("critical", "ambience", "flourish");
            var disciplines = com.slimefun.fabric.horizons.Palette.disciplines();
            for (var e : cues.entrySet()) {
                String path = "sounds/" + e.getKey();
                var cue = e.getValue().getAsJsonObject();
                if (!cue.has("sound") || !cue.get("sound").getAsString().matches("[a-z0-9_]+:[a-z0-9_.]+")) {
                    error(path, "horizons", "sound id missing or malformed");
                    continue;
                }
                String sound = cue.get("sound").getAsString();
                if (sound.startsWith("minecraft:")
                        && net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(
                                Identifier.parse(sound)) == null) {
                    error(path, "horizons", "vanilla sound '" + sound + "' does not resolve");
                }
                if (!cue.has("category") || !categories.contains(cue.get("category").getAsString())) {
                    error(path, "horizons", "category must be critical|ambience|flourish");
                }
                if (cue.has("fallback")) {
                    String fb = cue.get("fallback").getAsString();
                    if (!fb.startsWith("minecraft:")) {
                        error(path, "horizons", "fallback must be a vanilla sound event");
                    } else if (net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(
                            Identifier.parse(fb)) == null) {
                        error(path, "horizons", "fallback '" + fb + "' does not resolve");
                    }
                }
                if (cue.has("volume") && cue.get("volume").getAsFloat() <= 0) {
                    error(path, "horizons", "volume must be positive");
                }
                if (cue.has("pitch") && cue.get("pitch").getAsFloat() <= 0) {
                    error(path, "horizons", "pitch must be positive");
                }
                if (cue.has("layers")) {
                    double raw = cue.get("layers").getAsDouble();
                    int layers = cue.get("layers").getAsInt();
                    if (raw != layers || layers < 1 || layers > 4) {
                        error(path, "horizons", "layers must be an integer in 1-4");
                    }
                }
            }
            for (String discipline : disciplines.keySet()) {
                for (String family : new String[]{"machine_run.", "craft_complete."}) {
                    if (!cues.has(family + discipline)) {
                        error("sounds/" + family + discipline, "horizons",
                                "no cue for discipline '" + discipline + "'");
                    }
                }
            }
        } catch (RuntimeException ex) {
            error("sounds", "horizons", "sounds.json failed to load: " + ex.getMessage());
        }
    }

    /** Horizons rigs.json (art direction 4.2 / 6): assigned item ids must exist,
     *  part items must be vanilla items or pack item_model ids, part counts
     *  and bound variables stay inside the rig budget. */
    private static void lintHorizonsRigs() {
        java.util.Set<String> boundVariables = java.util.Set.of("energyFraction", "progress", "fill");
        try {
            var root = com.slimefun.fabric.horizons.Rigs.data();
            java.util.Set<String> assigned = new java.util.HashSet<>();
            for (var e : root.entrySet()) {
                String rigName = e.getKey();
                var rig = e.getValue().getAsJsonObject();
                boolean retargetOnly = rig.has("retarget") && rig.get("retarget").getAsBoolean();
                if ((!rig.has("items") || rig.getAsJsonArray("items").isEmpty()) && !retargetOnly) {
                    error("rigs/" + rigName, "horizons", "rig has no items");
                } else if (!retargetOnly) {
                    for (var item : rig.getAsJsonArray("items")) {
                        String id = item.getAsString();
                        if (!SlimefunData.items.has(id)) {
                            error("rigs/" + rigName, "horizons", "unknown item id '" + id + "'");
                        }
                        if (!assigned.add(id)) {
                            error("rigs/" + rigName, "horizons", "item '" + id + "' has more than one rig");
                        }
                    }
                }
                if (rig.has("coreBlock")) {
                    // the block registry answers unknown ids with its air
                    // default rather than null — both mean "does not resolve"
                    var core = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                            Identifier.parse(rig.get("coreBlock").getAsString()));
                    if (core == null || core == net.minecraft.world.level.block.Blocks.AIR) {
                        error("rigs/" + rigName, "horizons",
                                "coreBlock '" + rig.get("coreBlock").getAsString() + "' does not resolve");
                    }
                }
                var parts = rig.getAsJsonArray("parts");
                if (parts == null || parts.isEmpty()) {
                    error("rigs/" + rigName, "horizons", "rig has no parts");
                    continue;
                }
                if (parts.size() > 9) {
                    error("rigs/" + rigName, "horizons",
                            parts.size() + " parts, budget 9 (1 shell + up to 8 parts)");
                }
                for (var partEl : parts) {
                    var part = partEl.getAsJsonObject();
                    if (!part.has("item")) {
                        error("rigs/" + rigName, "horizons", "part without item");
                        continue;
                    }
                    String item = part.get("item").getAsString();
                    if (item.startsWith("slimefun:")) {
                        // pack item_model ids are generated with the pack; they
                        // must carry the rig namespace prefix so they can be audited
                        if (!item.startsWith("slimefun:rig/")) {
                            error("rigs/" + rigName, "horizons",
                                    "pack item_model '" + item + "' must live under slimefun:rig/");
                        }
                    } else {
                        Item base = item.contains(":")
                                ? BuiltInRegistries.ITEM.getValue(Identifier.parse(item))
                                : vanillaItem(item);
                        if (base == null) {
                            error("rigs/" + rigName, "horizons", "part item '" + item + "' does not exist");
                        }
                    }
                    if (part.has("scale") && part.get("scale").getAsDouble() <= 0) {
                        error("rigs/" + rigName, "horizons", "part scale must be positive");
                    }
                    if (part.has("scaleFrom")
                            && !boundVariables.contains(part.get("scaleFrom").getAsString())) {
                        error("rigs/" + rigName, "horizons",
                                "unknown bound variable '" + part.get("scaleFrom").getAsString() + "'");
                    }
                    if (part.has("brightness")) {
                        int b = part.get("brightness").getAsInt();
                        if (b < 0 || b > 15) {
                            error("rigs/" + rigName, "horizons", "brightness must be 0-15");
                        }
                    }
                }
            }
        } catch (RuntimeException ex) {
            error("rigs", "horizons", "rigs.json failed to load: " + ex.getMessage());
        }
    }

    private static void lintGeoResources() {
        JsonObject root;
        try (var in = DataLint.class.getResourceAsStream("/slimefun/geo_resources.json")) {
            root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (Exception e) {
            error("geo_resources", "core", "failed to load: " + e.getMessage());
            return;
        }
        for (String key : root.keySet()) {
            JsonObject r = root.getAsJsonObject(key);
            if (!r.has("item")) {
                error(key, "geo_resources", "missing 'item'");
            } else {
                String item = r.get("item").getAsString();
                if (SlimefunItems.get(item) == null && vanillaItem(item) == null) {
                    error(key, "geo_resources", "unknown item '" + item + "'");
                }
            }
            if (!r.has("deviation") || r.get("deviation").getAsInt() < 0) {
                error(key, "geo_resources", "deviation must be a non-negative integer");
            }
            int entries = 0;
            for (String field : new String[] {"biomes", "dimensions"}) {
                if (!r.has(field)) {
                    continue;
                }
                for (var e : r.getAsJsonObject(field).entrySet()) {
                    entries++;
                    boolean star = "*".equals(e.getKey()) && "biomes".equals(field);
                    if (!star && net.minecraft.resources.Identifier.tryParse(e.getKey()) == null) {
                        error(key, "geo_resources",
                                field + ": malformed id '" + e.getKey() + "'");
                    }
                    if (e.getValue().getAsInt() < 0) {
                        error(key, "geo_resources",
                                field + "." + e.getKey() + ": negative supply");
                    }
                }
            }
            if (entries == 0) {
                error(key, "geo_resources", "no biome or dimension supply entries");
            }
        }
    }

    private static boolean isEntity(String id) {
        // ENTITY_TYPE is a defaulted registry: getValue() returns pig for an
        // unknown id, so existence must be checked by key rather than value.
        return BuiltInRegistries.ENTITY_TYPE.containsKey(
                Identifier.withDefaultNamespace(id.toLowerCase()));
    }

    private static Item vanillaItem(String id) {
        String normalized = id.toLowerCase();
        return BuiltInRegistries.ITEM.getValue(normalized.contains(":")
                ? Identifier.parse(normalized)
                : Identifier.withDefaultNamespace(normalized));
    }

    public static void error(String id, String pack, String detail) {
        String msg = "[" + (pack != null ? pack : "core") + "] " + id + ": " + detail;
        ERRORS.add(msg);
        SlimefunMod.LOGGER.warn("DataLint {}", msg);
    }
}
