package com.slimefun.fabric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Modpack-style addon manager: every bundled/external addon pack declares an
 * {@code id}; servers toggle packs in {@code config/slimefun/addons.json} or via
 * {@code /sf addon <id> on|off}. Disabled packs keep their items registered —
 * admins can still {@code /sf give} them — but they vanish from the survival
 * guide and cannot be used or placed by players.
 */
public final class Addons {

    public record Addon(String id, String name, String description) {}

    private static final Map<String, Addon> ADDONS = new LinkedHashMap<>();
    private static final Map<String, String> ITEM_ADDON = new HashMap<>();
    private static final Map<String, String> GROUP_ADDON = new HashMap<>();
    private static final Map<String, Boolean> TOGGLES = new HashMap<>();

    private Addons() {}

    public static List<Addon> all() {
        return List.copyOf(ADDONS.values());
    }

    public static boolean exists(String addonId) {
        return ADDONS.containsKey(addonId);
    }

    public static boolean isEnabled(String addonId) {
        return TOGGLES.getOrDefault(addonId, true);
    }

    /** The addon an item id belongs to, or null for core Slimefun content. */
    public static String addonOfItem(String sfId) {
        return ITEM_ADDON.get(sfId);
    }

    public static String addonOfGroup(String group) {
        return GROUP_ADDON.get(group);
    }

    /** Whether a slimefun item id is disabled because its addon is off. */
    public static boolean disabled(String sfId) {
        String addon = ITEM_ADDON.get(sfId);
        return addon != null && !isEnabled(addon);
    }

    /** Whether a guide group belongs to a disabled addon. */
    public static boolean groupDisabled(String group) {
        String addon = GROUP_ADDON.get(group);
        return addon != null && !isEnabled(addon);
    }

    public static void setEnabled(String addonId, boolean enabled) {
        TOGGLES.put(addonId, enabled);
        saveToggles();
    }

    // ---------------- loading ----------------

    /** Loads every bundled pack from {@code /slimefun/addons/} (index.json). */
    public static void loadEmbedded() {
        List<String> ids = new ArrayList<>();
        try (InputStream in = Addons.class.getResourceAsStream("/slimefun/addons/index.json")) {
            if (in == null) {
                return;
            }
            for (JsonElement el : JsonParser
                    .parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonArray()) {
                ids.add(el.getAsString());
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Failed to read addon index", e);
        }
        int loaded = 0;
        for (String id : ids) {
            try (InputStream in = Addons.class
                    .getResourceAsStream("/slimefun/addons/" + id + ".json")) {
                if (in == null) {
                    SlimefunMod.LOGGER.warn("Addon {} listed but file missing", id);
                    continue;
                }
                JsonObject addon = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if ("foxymachines".equals(id)) FoxyGhostBlocks.addDefinitions(addon);
                registerAndMerge(addon, id);
                loaded++;
            } catch (Exception e) {
                SlimefunMod.LOGGER.warn("Failed to load embedded addon {}", id, e);
            }
        }
        SlimefunMod.LOGGER.info("Loaded {} bundled Slimefun addon pack(s)", loaded);
    }

    /** Registers an external pack ({@code slimefun-addon.json} / config file). */
    public static void registerAndMerge(JsonObject addon, String fallbackId) {
        String id = addon.has("id")
                ? addon.get("id").getAsString() : fallbackId;
        String name = addon.has("name") ? addon.get("name").getAsString() : id;
        String desc = addon.has("description")
                ? addon.get("description").getAsString() : "";
        ADDONS.putIfAbsent(id, new Addon(id, name, desc));

        if (addon.has("items")) {
            for (String sfId : addon.getAsJsonObject("items").keySet()) {
                ITEM_ADDON.put(sfId, id);
            }
        }
        if (addon.has("groups")) {
            for (String group : addon.getAsJsonObject("groups").keySet()) {
                GROUP_ADDON.put(group, id);
            }
        }
        SlimefunData.merge(addon);
    }

    /** Reads {@code config/slimefun/addons.json}; unknown ids default to on. */
    public static void loadToggles() {
        Path file = toggleFile();
        try {
            if (Files.isRegularFile(file)) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(Files.newInputStream(file),
                                StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                    TOGGLES.put(e.getKey(), e.getValue().getAsBoolean());
                }
            }
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Failed to read {}", file, e);
        }
        // Write back so admins see every known addon and can flip flags.
        saveToggles();
        int off = 0;
        for (var e : TOGGLES.entrySet()) {
            if (!e.getValue() && ADDONS.containsKey(e.getKey())) {
                off++;
            }
        }
        if (off > 0) {
            SlimefunMod.LOGGER.info("{} Slimefun addon(s) disabled via config", off);
        }
    }

    private static void saveToggles() {
        JsonObject root = new JsonObject();
        for (String id : ADDONS.keySet()) {
            root.addProperty(id, isEnabled(id));
        }
        for (var e : TOGGLES.entrySet()) {
            if (!root.has(e.getKey())) {
                root.addProperty(e.getKey(), e.getValue());
            }
        }
        Path file = toggleFile();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file,
                    new com.google.gson.GsonBuilder().setPrettyPrinting()
                            .create().toJson(root));
        } catch (Exception e) {
            SlimefunMod.LOGGER.warn("Failed to write {}", file, e);
        }
    }

    private static Path toggleFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("slimefun").resolve("addons.json");
    }
}
