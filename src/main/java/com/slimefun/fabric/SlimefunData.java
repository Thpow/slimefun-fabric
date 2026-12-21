package com.slimefun.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Loads the JSON data extracted from the Slimefun4 sources at build time. */
public final class SlimefunData {

    public static JsonObject items;
    public static JsonObject groups;
    public static JsonArray recipes;
    public static JsonObject machineDefaults;
    public static JsonObject machines;
    public static JsonArray researches;
    public static JsonObject backpacks;
    public static JsonObject electric;
    public static JsonObject talismans;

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
        items = loadObject("items.json");
        groups = loadObject("groups.json");
        recipes = loadArray("recipes.json");
        machineDefaults = loadObject("machine_defaults.json");
        machines = loadObject("machines.json");
        researches = loadArray("researches.json");
        backpacks = loadObject("backpacks.json");
        electric = loadObject("electric.json");
        talismans = loadObject("talismans.json");
    }

    /**
     * Addon consumer: merges {@code slimefun-addon.json} resources embedded in
     * any mod jar on the classpath, plus every {@code *.json} file in
     * {@code config/slimefun-addons/}. All sections are optional and merge
     * into the built-in tables. Each file registers under its {@code "id"}
     * (or the file name) so it can be toggled in {@code config/slimefun/addons.json}.
     */
    public static void loadAddons() {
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
            SlimefunMod.LOGGER.info("Loaded {} Slimefun addon file(s)", addons);
        }
    }

    public static void merge(JsonObject addon) {
        mergeObject(items, addon, "items");
        mergeObject(groups, addon, "groups");
        mergeObject(machineDefaults, addon, "machine_defaults");
        mergeObject(machines, addon, "machines");
        mergeObject(backpacks, addon, "backpacks");
        mergeObject(talismans, addon, "talismans");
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
        return JsonParser.parseReader(reader(name)).getAsJsonObject();
    }

    private static JsonArray loadArray(String name) {
        return JsonParser.parseReader(reader(name)).getAsJsonArray();
    }

    private static InputStreamReader reader(String name) {
        InputStream stream = SlimefunData.class.getResourceAsStream("/slimefun/" + name);
        if (stream == null) {
            throw new IllegalStateException("Missing generated data file: " + name);
        }
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }
}
