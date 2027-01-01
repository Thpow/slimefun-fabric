package com.slimefun.fabric.horizons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.SlimefunMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Slimetech New Horizons palette: the tier ladder and discipline accents,
 * loaded from the generated horizons/palette.json (source of truth:
 * tools/guitex/snh/palette.py). Read-only art data; no mechanics.
 */
public final class Palette {

    public record Tier(int tier, String name, String body, String frame, String glow) {}

    private static final Map<Integer, Tier> TIERS = new LinkedHashMap<>();
    private static final Map<String, String> DISCIPLINES = new LinkedHashMap<>();
    private static boolean loaded = false;

    private Palette() {}

    public static synchronized void init() {
        if (loaded) return;
        InputStream stream = Palette.class.getResourceAsStream("/slimefun/horizons/palette.json");
        if (stream == null) {
            throw new IllegalStateException("Missing generated data file: horizons/palette.json");
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("tiers")) {
                JsonObject t = el.getAsJsonObject();
                Tier tier = new Tier(t.get("tier").getAsInt(), t.get("name").getAsString(),
                        t.get("body").getAsString(), t.get("frame").getAsString(),
                        t.get("glow").getAsString());
                TIERS.put(tier.tier(), tier);
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("disciplines").entrySet()) {
                DISCIPLINES.put(e.getKey(), e.getValue().getAsJsonObject().get("accent").getAsString());
            }
            loaded = true;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read horizons/palette.json", e);
        }
    }

    public static int tierCount() {
        init();
        return TIERS.size();
    }

    public static Tier tier(int tier) {
        init();
        return TIERS.get(tier);
    }

    public static boolean isDiscipline(String key) {
        init();
        return DISCIPLINES.containsKey(key);
    }

    public static Map<String, String> disciplines() {
        init();
        return DISCIPLINES;
    }

    static {
        try {
            init();
        } catch (RuntimeException e) {
            SlimefunMod.LOGGER.warn("Palette failed to load", e);
        }
    }
}
