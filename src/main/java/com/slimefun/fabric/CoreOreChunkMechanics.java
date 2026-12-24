package com.slimefun.fabric;

import com.slimefun.fabric.gps.GeoResources;
import java.util.Map;

/** Registers SlimefunOreChunks' exact overworld GEO supply ranges. */
public final class CoreOreChunkMechanics {
    private static final Map<String, Integer> AMPLIFIERS = Map.ofEntries(
            Map.entry("IRON_ORE_CHUNK", 4), Map.entry("GOLD_ORE_CHUNK", 2),
            Map.entry("COPPER_ORE_CHUNK", 5), Map.entry("TIN_ORE_CHUNK", 3),
            Map.entry("SILVER_ORE_CHUNK", 2), Map.entry("ALUMINUM_ORE_CHUNK", 4),
            Map.entry("LEAD_ORE_CHUNK", 2), Map.entry("ZINC_ORE_CHUNK", 3),
            Map.entry("MAGNESIUM_ORE_CHUNK", 4), Map.entry("NICKEL_ORE_CHUNK", 2),
            Map.entry("COBALT_ORE_CHUNK", 1));

    private CoreOreChunkMechanics() {}

    public static void register() {
        Map<String, GeoResources.Resource> resources = GeoResources.all();
        for (var entry : AMPLIFIERS.entrySet()) {
            String key = entry.getKey().toLowerCase(java.util.Locale.ROOT);
            GeoResources.Resource old = resources.get(key);
            if (old == null) throw new IllegalStateException("Missing GEO resource " + key);
            int amplifier = entry.getValue();
            // GeoResources adds [0,deviation), yielding upstream's [2a,18+4a).
            resources.put(key, new GeoResources.Resource(key, old.name(), old.itemId(),
                    18 + 2 * amplifier, true, Map.of("*", 2 * amplifier), amplifier));
        }
    }
}
