package com.slimefun.fabric.gps;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * GEO resources (Slimefun4 ResourceManager + AbstractResource port). Per-chunk
 * supplies are generated lazily from a biome map (default supply) plus a random
 * deviation, then persisted in {@link SlimefunStorage} under "geo". The scan
 * requires network complexity >= 600 like SF4's ResourceManager.scan.
 *
 * <p>Vanilla resources come from geo_resources.json (biome maps extracted from
 * SF4's biome-maps/*.json). Addon resources register GEO_MINER display recipes;
 * each output becomes a resource whose supply equals its duplicate count
 * (weight/amplifier) with deviation = max(1, weight/2).
 */
public final class GeoResources {

    public record Resource(String key, String name, String itemId, int deviation,
            boolean geoMiner, Map<String, Integer> biomes, int weight,
            Map<String, Integer> dimensions) {
        public Resource(String key, String name, String itemId, int deviation,
                boolean geoMiner, Map<String, Integer> biomes, int weight) {
            this(key, name, itemId, deviation, geoMiner, biomes, weight, Map.of());
        }
    }

    private static Map<String, Resource> resources;

    private GeoResources() {}

    public static Map<String, Resource> all() {
        if (resources == null) {
            resources = new LinkedHashMap<>();
            try (var in = GeoResources.class.getResourceAsStream("/slimefun/geo_resources.json")) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String key : root.keySet()) {
                    JsonObject r = root.getAsJsonObject(key);
                    Map<String, Integer> biomes = new LinkedHashMap<>();
                    for (var e : r.getAsJsonObject("biomes").entrySet()) {
                        biomes.put(e.getKey(), e.getValue().getAsInt());
                    }
                    Map<String, Integer> dimensions = new LinkedHashMap<>();
                    if (r.has("dimensions")) {
                        for (var e : r.getAsJsonObject("dimensions").entrySet()) {
                            dimensions.put(e.getKey(), e.getValue().getAsInt());
                        }
                    }
                    resources.put(key, new Resource(key, r.get("name").getAsString(),
                            r.get("item").getAsString(), r.get("deviation").getAsInt(),
                            r.get("geoMiner").getAsBoolean(), biomes, 0, dimensions));
                }
            } catch (Exception e) {
                throw new IllegalStateException("Failed to load geo_resources.json", e);
            }
            // SlimefunWarfare's Arsenic and Monazite have their own supply rules
            // (see defaultSupply/maxDeviation).
            resources.put("arsenic", new Resource("arsenic", "Arsenic", "ARSENIC",
                    1, true, Map.of("*", 1), 0));
            resources.put("monazite", new Resource("monazite", "Monazite", "MONAZITE",
                    3, true, Map.of("minecraft:basalt_deltas", 4), 0));
            // Addon-style resources: every GEO_MINER recipe output not already a
            // vanilla resource gets a supply weighted by its duplicate count.
            Map<String, Integer> weights = new LinkedHashMap<>();
            for (var r : SlimefunRecipes.gridRecipes("GEO_MINER")) {
                var out = r.out();
                String key = out.sfId() != null ? out.sfId()
                        : net.minecraft.core.registries.BuiltInRegistries.ITEM
                                .getKey(out.item()).toString();
                weights.merge(key, 1, Integer::sum);
            }
            for (var e : weights.entrySet()) {
                String itemId = e.getKey();
                boolean vanilla = resources.values().stream()
                        .anyMatch(r -> r.itemId().equals(itemId));
                if (vanilla) {
                    continue;
                }
                String key = itemId.toLowerCase(Locale.ROOT);
                int weight = e.getValue();
                resources.put(key, new Resource(key, humanize(itemId), itemId,
                        Math.max(1, weight / 2), true, Map.of("*", weight), weight));
            }
        }
        return resources;
    }

    private static String humanize(String id) {
        StringBuilder sb = new StringBuilder();
        for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    public static int defaultSupply(Resource res, ResourceKey<Level> dimension, String biomeId) {
        if ("arsenic".equals(res.key()) && dimension == Level.END) {
            return 5;
        }
        if ("monazite".equals(res.key()) && !res.biomes().containsKey(biomeId)) {
            return 0;
        }
        if ("monazite".equals(res.key()) && Addons.isEnabled("infinityexpansion")) {
            return 1;
        }
        // SF4 ResourceManager order: biome-specific entries override the
        // dimension-wide (environment) supply, which overrides the "*" fallback.
        Integer v = res.biomes().get(biomeId);
        if (v != null) {
            return v;
        }
        Integer dim = res.dimensions().get(dimension.identifier().toString());
        return dim != null ? dim : res.biomes().getOrDefault("*", 0);
    }

    private static int maxDeviation(Resource res) {
        if ("monazite".equals(res.key()) && Addons.isEnabled("infinityexpansion")) {
            return 2;
        }
        return res.deviation();
    }

    /** Lazily generate the chunk supply for a resource (biome sampled at pos' corner). */
    private static int supply(Level level, BlockPos pos, Resource res) {
        if (Addons.disabled(res.itemId())) {
            return 0;
        }
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        int stored = st.geoSupply(dimKey(level), cx, cz, res.key());
        if (stored >= 0) {
            return stored;
        }
        String genesisProfile = st.genesisProfileAt(dimKey(level), cx, cz);
        int value;
        if (genesisProfile != null) {
            // Genesis planets use the exact fixed table chosen at creation; the
            // resource's normal deviation is the only variance, as with normal GEO chunks.
            value = com.slimefun.fabric.horizons.GenesisPrestige.resourceSupply(genesisProfile, res.key());
        } else {
            BlockPos corner = new BlockPos(cx << 4, pos.getY(), cz << 4);
            String biomeId = level.getBiome(corner).unwrapKey()
                    .map(k -> k.identifier().toString()).orElse("");
            value = Math.max(0, defaultSupply(res, level.dimension(), biomeId));
        }
        if (value > 0) {
            value += ThreadLocalRandom.current().nextInt(Math.max(1, maxDeviation(res)));
        }
        st.setGeoSupply(dimKey(level), cx, cz, res.key(), value);
        return value;
    }

    public static int supply(Level level, BlockPos pos, String resKey) {
        Resource res = all().get(resKey);
        return res == null ? 0 : supply(level, pos, res);
    }

    /** Consume n units of a resource at pos' chunk. Returns false if supply &lt; n. */
    public static boolean consume(ServerLevel level, BlockPos pos, String resKey, int n) {
        Resource res = all().get(resKey);
        if (res == null) {
            return false;
        }
        int have = supply(level, pos, res);
        if (have < n) {
            return false;
        }
        SlimefunStorage.get(level.getServer()).setGeoSupply(dimKey(level),
                pos.getX() >> 4, pos.getZ() >> 4, res.key(), have - n);
        return true;
    }

    /** First geo-miner resource with supply left (SF4 GEOMiner registry order). */
    public static Resource nextMinable(ServerLevel level, BlockPos pos) {
        for (Resource res : all().values()) {
            if (res.geoMiner() && supply(level, pos, res) > 0) {
                return res;
            }
        }
        return null;
    }

    /** GEOScanner/PortableGEOScanner: complexity >= 600 required. */
    public static void scan(Player player, BlockPos pos) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        int complexity = Gps.complexity(st, player.getUUID());
        if (complexity < 600) {
            player.sendSystemMessage(Component.literal(
                    "Insufficient GPS network complexity (requires 600, have " + complexity + ")"));
            return;
        }
        Level level = player.level();
        player.sendSystemMessage(Component.literal(
                "GEO-Scan results for chunk [" + (pos.getX() >> 4) + ", " + (pos.getZ() >> 4) + "]:"));
        List<Resource> sorted = new ArrayList<>(all().values());
        sorted.sort(Comparator.comparing(r -> r.name().toLowerCase(Locale.ROOT)));
        for (Resource res : sorted) {
            player.sendSystemMessage(Component.literal(
                    "  " + res.name() + ": " + supply(level, pos, res) + " units"));
        }
    }

}
