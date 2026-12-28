package com.slimefun.fabric.horizons;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Slimetech New Horizons ambient machine signatures (art direction 4.5):
 * powered machines breathe their discipline — a sparse coloured drift while
 * idle, a denser working signature while running. Pure particle packets to
 * players within {@link FxTimeline#VIEW_RANGE}, nothing entity-backed, so
 * there is nothing to leak or clean up.
 *
 * <p>Signatures are data in {@code horizons/fx.json} under {@code ambient}:
 * per discipline an {@code idle} and a {@code working} spec of
 * particle/colour/count/spread/speed. Cadence and the per-chunk particle
 * budget are data too; the interval is the mean emission gap in offers
 * (the electric runtime offers every 10 ticks, so 2 ~= once every two
 * seconds per machine). DataLint validates the whole section.
 *
 * <p>Emission is stateless and spread: a machine emits when
 * {@code (tick + pos hash) % interval == 0}, so no per-machine bookkeeping
 * exists and a broken machine simply stops emitting. The per-chunk budget
 * caps total particles per chunk per tick — dense machine walls degrade to
 * fewer emitters rather than a particle flood.
 *
 * <p>Offered from the electric runtime where powered/running is already
 * computed; a no-op for non-carrier positions or machines without a visual
 * resolution. This class is a main initializer and must be instantiated by
 * the mod integrator (wiring report only — do not edit shared files).
 */
public final class AmbientFx implements ModInitializer {

    private static int interval = 14;
    private static int chunkBudget = 24;
    private static Map<String, JsonObject> specs = Map.of();
    private static JsonObject shimmer;
    private static volatile boolean loaded;

    /** Per-tick emission accounting, reset whenever the server tick advances. */
    private static long accountingTick = Long.MIN_VALUE;
    private static final Map<String, Integer> chunkCounts = new HashMap<>();
    private static long shimmerRotation;
    private static int lastTickEmissions;
    private static int lastTickOffers;

    @Override
    public void onInitialize() {
        load();
    }

    private static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        JsonObject root = FxTimeline.data();
        if (!root.has("ambient")) {
            return;
        }
        JsonObject ambient = root.getAsJsonObject("ambient");
        interval = ambient.has("interval") ? Math.max(1, ambient.get("interval").getAsInt()) : 14;
        chunkBudget = ambient.has("chunkBudget") ? Math.max(1, ambient.get("chunkBudget").getAsInt()) : 24;
        Map<String, JsonObject> map = new HashMap<>();
        for (String key : ambient.keySet()) {
            if (key.startsWith("_") || key.equals("interval") || key.equals("chunkBudget")
                    || key.equals("shimmer")) {
                continue;
            }
            map.put(key, ambient.getAsJsonObject(key));
        }
        specs = map;
        shimmer = ambient.has("shimmer") ? ambient.getAsJsonObject("shimmer") : null;
    }

    /** The parsed ambient section for DataLint; empty when absent. */
    public static synchronized JsonObject ambientData() {
        load();
        JsonObject root = FxTimeline.data();
        return root.has("ambient") ? root.getAsJsonObject("ambient") : new JsonObject();
    }

    /**
     * Offers one machine for ambient emission this tick. Called from the
     * electric tick where powered/running is already known. Cheap: most
     * ticks short-circuit on the cadence hash.
     */
    public static void offer(ServerLevel level, BlockPos pos, String sfId, boolean powered, boolean running) {
        if (!powered || sfId == null) {
            return;
        }
        load();
        long tick = level.getServer().getTickCount();
        // cadence is a per-offer random chance, not a modular schedule: callers
        // arrive on their own cadences (the electric runtime every 10 ticks,
        // structure validation on a spread queue), and any modular gate can
        // lockstep with one of them — a machine whose phase never aligns would
        // stay dark forever. A 1/interval chance per offer is starvation-proof
        // by construction and needs no shared counter.
        if (level.getRandom().nextInt(interval) != 0) {
            return;
        }
        Visuals.Look look = Visuals.of(sfId);
        if (look == null || look.discipline() == null) {
            return;
        }
        JsonObject spec = specs.get(look.discipline());
        if (spec == null) {
            return;
        }
        JsonObject variant = spec.getAsJsonObject(running ? "working" : "idle");
        if (variant == null) {
            return;
        }
        if (tick != accountingTick) {
            accountingTick = tick;
            chunkCounts.clear();
            lastTickEmissions = 0;
            lastTickOffers = 0;
        }
        lastTickOffers++;
        int count = variant.has("count") ? variant.get("count").getAsInt() : 1;
        // dimension is part of the key: chunks in different worlds budget separately
        String chunkKey = level.dimension().identifier() + ":"
                + (pos.getX() >> 4) + ":" + (pos.getZ() >> 4);
        int used = chunkCounts.getOrDefault(chunkKey, 0);
        if (used + count > chunkBudget) {
            return; // dense machine walls degrade to fewer emitters, never a flood
        }
        ParticleOptions particle = particle(variant);
        if (particle == null) {
            return;
        }
        chunkCounts.put(chunkKey, used + count);
        lastTickEmissions += count;
        double y = variant.has("y") ? variant.get("y").getAsDouble() : 1.05;
        double spread = variant.has("spread") ? variant.get("spread").getAsDouble() : 0.25;
        float speed = variant.has("speed") ? variant.get("speed").getAsFloat() : 0.01f;
        FxTimeline.send(level, particle,
                Vec3.atBottomCenterOf(pos).add(0, y, 0), spread, spread * 0.4, spread, speed, count);
        // audio identity: working machines occasionally breathe their run loop —
        // sparser than the particles, chunk-budgeted inside SnhSounds
        if (running && level.getRandom().nextInt(8) == 0) {
            SnhSounds.play(level, pos, "machine_run." + look.discipline());
        }
    }

    /**
     * Casing shimmer for formed megastructures (art direction 4.5): a few
     * casing positions sparkle in the tier glow per emission round, rotating
     * round-robin through the scanned shell so the whole structure breathes
     * over time. Shares the machine cadence counter and per-chunk budget —
     * dense machine rooms degrade holistically instead of per system.
     * Spec lives in fx.json {@code ambient.shimmer}: interval (offer rounds),
     * count, positionsPerRound, spread, speed, y.
     */
    public static void offerStructureShimmer(ServerLevel level, BlockPos controller,
            java.util.List<BlockPos> casings, int rgb) {
        load();
        if (shimmer == null || casings.isEmpty()) {
            return;
        }
        long tick = level.getServer().getTickCount();
        int shimmerInterval = shimmer.has("interval")
                ? Math.max(1, shimmer.get("interval").getAsInt()) : 3;
        // random per-offer chance: structure validation revisits controllers on
        // a stable schedule that can lockstep with any modular phase (six
        // controllers revisited every 3 ticks would forever hit the same phase
        // of a three-round cadence)
        if (level.getRandom().nextInt(shimmerInterval) != 0) {
            return;
        }
        if (tick != accountingTick) {
            accountingTick = tick;
            chunkCounts.clear();
            lastTickEmissions = 0;
            lastTickOffers = 0;
        }
        int count = shimmer.has("count") ? shimmer.get("count").getAsInt() : 2;
        int positions = shimmer.has("positionsPerRound")
                ? Math.max(1, shimmer.get("positionsPerRound").getAsInt()) : 3;
        double y = shimmer.has("y") ? shimmer.get("y").getAsDouble() : 0.6;
        double spread = shimmer.has("spread") ? shimmer.get("spread").getAsDouble() : 0.3;
        float speed = shimmer.has("speed") ? shimmer.get("speed").getAsFloat() : 0.005f;
        int start = (int) Math.floorMod(shimmerRotation++ * positions, casings.size());
        DustParticleOptions particle = new DustParticleOptions(rgb, 0.7f);
        for (int i = 0; i < positions; i++) {
            BlockPos pos = casings.get((start + i) % casings.size());
            String chunkKey = level.dimension().identifier() + ":"
                    + (pos.getX() >> 4) + ":" + (pos.getZ() >> 4);
            int used = chunkCounts.getOrDefault(chunkKey, 0);
            if (used + count > chunkBudget) {
                continue;
            }
            chunkCounts.put(chunkKey, used + count);
            lastTickEmissions += count;
            FxTimeline.send(level, particle,
                    Vec3.atBottomCenterOf(pos).add(0, y, 0), spread, spread * 0.4, spread, speed, count);
        }
    }

    private static ParticleOptions particle(JsonObject variant) {
        String name = variant.has("particle") ? variant.get("particle").getAsString() : "dust";
        if ("dust".equals(name) || "minecraft:dust".equals(name)) {
            int rgb = 0xFFFFFF;
            if (variant.has("colour")) {
                try {
                    rgb = Integer.parseInt(variant.get("colour").getAsString().replace("#", ""), 16);
                } catch (NumberFormatException ignored) {
                    // lint catches this; runtime falls back to white
                }
            }
            return new DustParticleOptions(rgb, 0.8f);
        }
        return FxTimeline.particle(name, variant);
    }

    /** Test hooks: particles actually emitted / machines considered last tick. */
    public static int lastTickEmissions() {
        return lastTickEmissions;
    }

    public static int lastTickOffers() {
        return lastTickOffers;
    }

    /** Test hook: the busiest chunk's emissions last tick (the budgeted quantity). */
    public static int lastTickPeakChunkEmissions() {
        int peak = 0;
        for (int used : chunkCounts.values()) {
            peak = Math.max(peak, used);
        }
        return peak;
    }

    public static int chunkBudget() {
        return chunkBudget;
    }
}
