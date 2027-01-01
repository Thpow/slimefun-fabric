package com.slimefun.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads the JSON data extracted from the Slimefun4 sources at build time. */
public final class SlimefunData {

    public static JsonArray atlas;
    public static JsonObject items;
    public static JsonObject groups;
    public static JsonArray recipes;
    public static JsonObject machineDefaults;
    public static JsonObject machines;
    public static JsonArray researches;
    public static JsonObject backpacks;
    public static JsonObject electric;
    public static JsonObject talismans;
    public static JsonObject singularities;

    /** Upstream Rechargeable capacity lookup: {@code charge_capacity} item field. */
    public static float chargeCapacity(String itemId) {
        if (items != null && items.has(itemId)) {
            com.google.gson.JsonObject def = items.getAsJsonObject(itemId);
            if (def.has("charge_capacity")) {
                return def.get("charge_capacity").getAsFloat();
            }
        }
        return 0;
    }

    public static void init() {
        atlas = loadArray("horizons/atlas.json");
        items = loadObject("items.json");
        groups = loadObject("groups.json");
        recipes = loadArray("recipes.json");
        machineDefaults = loadObject("machine_defaults.json");
        machines = loadObject("machines.json");
        researches = loadArray("researches.json");
        backpacks = loadObject("backpacks.json");
        electric = loadObject("electric.json");
        talismans = loadObject("talismans.json");
        singularities = new JsonObject();

        // The index partitions the source data for maintenance. Every part is
        // required, since a recipe in any one can depend on items from another.
        for (JsonElement entry : loadArray("addons/index.json")) {
            String id = entry.getAsString();
            JsonObject section = loadObject("addons/" + id + ".json");
            if ("foxymachines".equals(id)) FoxyGhostBlocks.addDefinitions(section);
            Addons.registerAndMerge(section, id);
        }

        applyBridgeOverlay();
    }

    /** Overlay application problems, drained into DataLint errors by {@link DataLint#run()}. */
    public static final java.util.List<String> bridgeErrors = new java.util.ArrayList<>();

    /**
     * Horizons bridge overlay ({@code horizons/bridges.json}), applied after every
     * catalog has merged: {@code replace} rewrites the grid of exactly one existing
     * recipe matched by out+type, {@code add} appends new recipes, {@code guideOnly}
     * flags matching recipes as display-only. All matching problems are reported
     * through {@link #bridgeErrors} so bad overlay data fails the build instead of
     * silently not applying.
     */
    private static void applyBridgeOverlay() {
        bridgeErrors.clear();
        java.io.InputStream stream = SlimefunData.class.getResourceAsStream("/slimefun/horizons/bridges.json");
        if (stream == null) {
            return;
        }
        JsonObject overlay;
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            overlay = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            bridgeErrors.add("could not read horizons/bridges.json: " + e.getMessage());
            return;
        }

        if (overlay.has("replace")) {
            for (JsonElement el : overlay.getAsJsonArray("replace")) {
                JsonObject rep = el.getAsJsonObject();
                String out = rep.has("out") ? rep.get("out").getAsString() : "?";
                String type = rep.has("type") ? rep.get("type").getAsString() : "?";
                if (!rep.has("grid") || rep.getAsJsonArray("grid").size() != 9) {
                    bridgeErrors.add(out + "/" + type + ": replace entry needs a 9-cell grid");
                    continue;
                }
                String matchContains = rep.has("matchContains")
                        ? rep.get("matchContains").getAsString() : null;
                List<JsonObject> matches = new ArrayList<>();
                for (JsonElement r : recipes) {
                    JsonObject recipe = r.getAsJsonObject();
                    if (recipe.has("out") && recipe.get("out").isJsonPrimitive()
                            && out.equals(recipe.get("out").getAsString())
                            && type.equals(recipe.get("type").getAsString())) {
                        if (matchContains != null && !gridContains(recipe, matchContains)) {
                            continue;
                        }
                        matches.add(recipe);
                    }
                }
                if (matches.size() != 1) {
                    bridgeErrors.add(out + "/" + type + ": replace matched " + matches.size()
                            + " recipes (must be exactly one)");
                    continue;
                }
                matches.get(0).add("grid", rep.getAsJsonArray("grid").deepCopy());
            }
        }

        if (overlay.has("add")) {
            for (JsonElement el : overlay.getAsJsonArray("add")) {
                recipes.add(el.deepCopy());
            }
        }

        if (overlay.has("guideOnly")) {
            for (JsonElement el : overlay.getAsJsonArray("guideOnly")) {
                JsonObject mark = el.getAsJsonObject();
                String out = mark.has("out") ? mark.get("out").getAsString() : "?";
                String type = mark.has("type") ? mark.get("type").getAsString() : null;
                int matched = 0;
                for (JsonElement r : recipes) {
                    JsonObject recipe = r.getAsJsonObject();
                    if (recipe.has("out") && recipe.get("out").isJsonPrimitive()
                            && out.equals(recipe.get("out").getAsString())
                            && (type == null || type.equals(recipe.get("type").getAsString()))) {
                        recipe.addProperty("guideOnly", true);
                        matched++;
                    }
                }
                if (matched == 0) {
                    bridgeErrors.add(out + "/" + type + ": guideOnly matched no recipe");
                }
            }
        }
    }

    /** True when the recipe's grid has at least one cell referencing sf item {@code sfId}. */
    private static boolean gridContains(JsonObject recipe, String sfId) {
        if (!recipe.has("grid") || !recipe.get("grid").isJsonArray()) {
            return false;
        }
        for (JsonElement cell : recipe.getAsJsonArray("grid")) {
            if (cell.isJsonObject() && cell.getAsJsonObject().has("sf")
                    && sfId.equals(cell.getAsJsonObject().get("sf").getAsString())) {
                return true;
            }
        }
        return false;
    }

    /** Import additional data from servers running the original Fabric port. */
    public static void loadLegacyContent() {
        int addons = 0;
        try {
            var urls = SlimefunData.class.getClassLoader().getResources("slimefun-addon.json");
            while (urls.hasMoreElements()) {
                try (var in = urls.nextElement().openStream()) {
                    Addons.registerAndMerge(JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject(),
                            "classpath-addon");
                    addons++;
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Failed to load embedded slimefun-addon.json", e);
        }

        java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir()
                .resolve("slimefun-addons");
        if (java.nio.file.Files.isDirectory(dir)) {
            try (var files = java.nio.file.Files.list(dir)) {
                for (java.nio.file.Path file : (Iterable<java.nio.file.Path>)
                        files.filter(f -> f.toString().endsWith(".json"))::iterator) {
                    try (var in = java.nio.file.Files.newInputStream(file)) {
                        String fileId = file.getFileName().toString()
                                .replaceAll("\\.json$", "");
                        Addons.registerAndMerge(JsonParser.parseReader(
                                new InputStreamReader(in, StandardCharsets.UTF_8))
                                .getAsJsonObject(), fileId);
                        addons++;
                    } catch (Exception e) {
                        SlimefunMod.LOGGER.warn("Failed to load addon {}", file, e);
                    }
                }
            } catch (Exception e) {
                SlimefunMod.LOGGER.warn("Failed to list addon directory {}", dir, e);
            }
        }
        if (addons > 0) {
            SlimefunMod.LOGGER.info("Imported {} legacy catalog file(s)", addons);
        }
    }

    public static void merge(JsonObject addon) {
        mergeObject(items, addon, "items");
        mergeObject(groups, addon, "groups");
        mergeObject(machineDefaults, addon, "machine_defaults");
        mergeObject(machines, addon, "machines");
        mergeObject(backpacks, addon, "backpacks");
        mergeObject(talismans, addon, "talismans");
        mergeObject(singularities, addon, "singularities");
        // "electric" is itself a table of sections (machineConfig, generators,
        // capacitors, machineRecipes, fuels, classes, gadgets) — merge each
        // sub-section by key so addon machines become real powered devices.
        if (addon.has("electric") && addon.get("electric").isJsonObject()) {
            for (Map.Entry<String, JsonElement> sec
                    : addon.getAsJsonObject("electric").entrySet()) {
                if (sec.getValue().isJsonObject()
                        && electric.has(sec.getKey())
                        && electric.get(sec.getKey()).isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e
                            : sec.getValue().getAsJsonObject().entrySet()) {
                        electric.getAsJsonObject(sec.getKey())
                                .add(e.getKey(), e.getValue());
                    }
                } else {
                    electric.add(sec.getKey(), sec.getValue());
                }
            }
        }
        if (addon.has("recipes")) {
            for (JsonElement el : addon.getAsJsonArray("recipes")) {
                recipes.add(el);
            }
        }
        if (addon.has("researches")) {
            for (JsonElement el : addon.getAsJsonArray("researches")) {
                researches.add(el);
            }
        }
    }

    private static void mergeObject(JsonObject into, JsonObject addon, String key) {
        if (!addon.has(key)) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : addon.getAsJsonObject(key).entrySet()) {
            into.add(e.getKey(), e.getValue());
        }
    }

    private static JsonObject loadObject(String name) {
        return load(name).getAsJsonObject();
    }

    private static JsonArray loadArray(String name) {
        return load(name).getAsJsonArray();
    }

    private static JsonElement load(String name) {
        InputStream stream = SlimefunData.class.getResourceAsStream("/slimefun/" + name);
        if (stream == null) {
            throw new IllegalStateException("Missing generated data file: " + name);
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read " + name, e);
        }
    }
}
