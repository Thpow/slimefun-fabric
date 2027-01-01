package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Compatibility for pre-Horizons worlds. A few mechanics need the source of
 * a definition, and existing operators may have disabled parts of the old
 * catalog. New installations use the entire catalog automatically.
 */
public final class Addons {
    private static final Map<String, String> SOURCES = new HashMap<>();
    private static final Map<String, Boolean> LEGACY_OVERRIDES = new HashMap<>();

    private Addons() {}

    public static boolean isEnabled(String id) {
        return LEGACY_OVERRIDES.getOrDefault(id, true);
    }

    public static String addonOfItem(String id) {
        return SOURCES.get(id);
    }

    public static boolean disabled(String itemId) {
        return !isEnabled(SOURCES.get(itemId));
    }

    static void setEnabled(String id, boolean enabled) {
        LEGACY_OVERRIDES.put(id, enabled);
    }

    static void registerAndMerge(JsonObject section, String fallbackId) {
        String id = section.has("id") ? section.get("id").getAsString() : fallbackId;
        if (section.has("items")) {
            for (String item : section.getAsJsonObject("items").keySet()) {
                SOURCES.put(item, id);
            }
        }
        SlimefunData.merge(section);
    }

    static void loadToggles() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("slimefun/addons.json");
        if (!Files.isRegularFile(file)) return;
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet()
                    .forEach(e -> setEnabled(e.getKey(), e.getValue().getAsBoolean()));
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Could not import legacy overrides from {}", file, e);
        }
    }
}
