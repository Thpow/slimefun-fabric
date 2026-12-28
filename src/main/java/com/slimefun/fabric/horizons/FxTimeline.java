package com.slimefun.fabric.horizons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Slimetech New Horizons particle choreography engine (art direction 4.5):
 * effects are data timelines in {@code slimefun/horizons/fx.json}, not inline
 * Java. One timeline is a list of cues; each cue fires a shape (ring, helix,
 * beam, burst, sphere, column, constellation, flash) or a sound at a tick,
 * optionally repeating. Particles go only to players within 32 blocks via
 * direct per-player packets.
 *
 * <p>Numeric cue fields accept three forms: a plain number, a time-interpolated
 * {@code {"from": x, "to": y}} over the timeline duration, or a
 * runtime-parameterised {@code {"base": x, "param": "name", "scale": s}}.
 *
 * <p>Budgets (enforced by DataLint): 40 particles per tick per timeline, 400
 * per timeline in total for one-shots (duration <= 100 ticks); longer ritual
 * loops are governed by the per-tick cap only.
 *
 * <p>This class is a main initializer and must be instantiated by the mod
 * integrator.
 */
public final class FxTimeline implements ModInitializer {

    public static final int PARTICLES_PER_TICK_BUDGET = 40;
    public static final int PARTICLES_TOTAL_BUDGET = 400;
    public static final int ONESHOT_DURATION_CAP = 100;
    public static final double VIEW_RANGE = 32.0;

    private static JsonObject data;
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static int nextHandle = 1;

    private record Active(int handle, ServerLevel level, Vec3 origin, String name,
            JsonObject def, Map<String, Double> params, int elapsed) {}

    private static boolean registered;

    /** Idempotent: safe for the integrator and for GameTests wiring themselves. */
    public static void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
    }

    @Override
    public void onInitialize() {
        registerOnce();
    }

    /** The parsed fx.json root, loaded lazily. */
    public static synchronized JsonObject data() {
        if (data == null) {
            InputStream stream = FxTimeline.class.getResourceAsStream("/slimefun/horizons/fx.json");
            if (stream == null) {
                throw new IllegalStateException("Missing generated data file: horizons/fx.json");
            }
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                data = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (java.io.IOException e) {
                throw new IllegalStateException("Could not read horizons/fx.json", e);
            }
        }
        return data;
    }

    public static JsonObject timeline(String name) {
        var timelines = data().getAsJsonObject("timelines");
        return timelines != null && timelines.has(name) ? timelines.getAsJsonObject(name) : null;
    }

    /** Starts a timeline at an origin; returns a handle for {@link #stop}. */
    public static int start(ServerLevel level, Vec3 origin, String name) {
        return start(level, origin, name, Map.of());
    }

    public static int start(ServerLevel level, Vec3 origin, String name, Map<String, Double> params) {
        JsonObject def = timeline(name);
        if (def == null) {
            return -1;
        }
        registerOnce(); // self-wire on first use; integrator instantiation stays a no-op
        int handle = nextHandle++;
        ACTIVE.add(new Active(handle, level, origin, name, def, params, 0));
        return handle;
    }

    /** Test hook: number of timelines currently advancing. */
    public static synchronized int activeCount() {
        return ACTIVE.size();
    }

    /** Test hook: active timelines whose name starts with the prefix — lets
     *  tests assert on their own timelines without cross-test interference. */
    public static synchronized int activeCount(String prefix) {
        int n = 0;
        for (Active a : ACTIVE) {
            if (a.name.startsWith(prefix)) {
                n++;
            }
        }
        return n;
    }

    /** Test hook: active nearby timelines of one prefix. Formation names are
     *  shared by every structure, so parallel GameTests must scope by origin. */
    public static synchronized int activeCountAt(String prefix, ServerLevel level,
            Vec3 origin, double radius) {
        int n = 0;
        double radiusSq = radius * radius;
        for (Active a : ACTIVE) {
            if (a.level == level && a.name.startsWith(prefix)
                    && a.origin.distanceToSqr(origin) <= radiusSq) {
                n++;
            }
        }
        return n;
    }

    /** Stops a running timeline (ritual cancellation); unknown handles are ignored. */
    public static void stop(int handle) {
        ACTIVE.removeIf(a -> a.handle == handle);
    }

    private static void tick() {
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            Active a = ACTIVE.get(i);
            int duration = (int) num(a.def.get("duration"), 0, 1, a.params, 20);
            if (a.level.isClientSide()) {
                ACTIVE.remove(i);
                continue;
            }
            fire(a, a.elapsed, duration);
            if (a.elapsed + 1 > duration) {
                ACTIVE.remove(i);
            } else {
                ACTIVE.set(i, new Active(a.handle, a.level, a.origin, a.name,
                        a.def, a.params, a.elapsed + 1));
            }
        }
    }

    private static void fire(Active a, int tick, int duration) {
        JsonArray cues = a.def.getAsJsonArray("cues");
        if (cues == null) {
            return;
        }
        for (JsonElement el : cues) {
            JsonObject cue = el.getAsJsonObject();
            int at = (int) num(cue.get("at"), tick, duration, a.params, 0);
            int every = cue.has("every") ? (int) num(cue.get("every"), tick, duration, a.params, 0) : 0;
            int until = cue.has("until")
                    ? (int) num(cue.get("until"), tick, duration, a.params, duration) : duration;
            if (tick < at || tick > until) {
                continue;
            }
            if (every <= 0 ? tick != at : (tick - at) % every != 0) {
                continue;
            }
            if (cue.has("sound")) {
                String soundId = cue.get("sound").getAsString();
                SoundEvent event = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(soundId));
                if (event == null && soundId.startsWith("slimefun:")) {
                    // pack-layered custom key: unregistered direct event, resolved
                    // client-side through the pack sounds.json; silent without the pack.
                    // custom keys are ambience/flourish, so they consume the shared
                    // per-chunk cue budget instead of bypassing it
                    if (!SnhSounds.budgetAllows(a.level, net.minecraft.core.BlockPos.containing(a.origin))) {
                        continue;
                    }
                    event = SnhSounds.eventFor(soundId);
                }
                if (event != null) {
                    float volume = (float) num(cue.get("volume"), tick, duration, a.params, 1.0);
                    float pitch = (float) num(cue.get("pitch"), tick, duration, a.params, 1.0);
                    var soundPos = net.minecraft.core.BlockPos.containing(a.origin);
                    if (soundId.startsWith("slimefun:")) {
                        SnhSounds.playLayered(a.level, soundPos, soundId,
                                SnhSounds.layersFor(soundId), volume, pitch);
                    } else {
                        a.level.playSound(null, soundPos, event, SoundSource.BLOCKS, volume, pitch);
                    }
                }
                continue;
            }
            fireCue(a, cue, tick, duration);
        }
    }

    private static void fireCue(Active a, JsonObject cue, int tick, int duration) {
        String shape = cue.has("shape") ? cue.get("shape").getAsString() : "burst";
        double y = num(cue.get("y"), tick, duration, a.params, 0);
        Vec3 center = a.origin.add(0, y, 0);
        int count = Math.max(1, (int) num(cue.get("count"), tick, duration, a.params, 8));
        String particleName = cue.has("particle") ? cue.get("particle").getAsString() : "glow";

        if ("burst".equals(shape) || "flash".equals(shape)) {
            ParticleOptions options = particle(particleName, cue, a.params);
            if (options == null) {
                return;
            }
            double spread = num(cue.get("spread"), tick, duration, a.params, 0.2);
            float speed = (float) num(cue.get("speed"), tick, duration, a.params, 0.0);
            send(a.level, options, center, spread, spread, spread, speed,
                    "flash".equals(shape) ? 1 : count);
            return;
        }

        ParticleOptions star = particle(particleName, cue, a.params);
        List<Vec3> points = new ArrayList<>();
        List<ParticleOptions> pointTypes = new ArrayList<>();
        double r = num(cue.get("r"), tick, duration, a.params, 1.0);
        double phase = num(cue.get("phase"), tick, duration, a.params, 0)
                + tick * num(cue.get("phasePerTick"), tick, duration, a.params, 0);
        switch (shape) {
            case "ring" -> {
                for (int i = 0; i < count; i++) {
                    double angle = phase + i * (Math.PI * 2.0 / count);
                    points.add(center.add(Math.cos(angle) * r, 0, Math.sin(angle) * r));
                    pointTypes.add(star);
                }
            }
            case "helix" -> {
                double h = num(cue.get("h"), tick, duration, a.params, 1.0);
                double turns = num(cue.get("turns"), tick, duration, a.params, 2.0);
                for (int i = 0; i < count; i++) {
                    double t = (double) i / count;
                    double angle = phase + t * Math.PI * 2.0 * turns;
                    points.add(center.add(Math.cos(angle) * r, t * h, Math.sin(angle) * r));
                    pointTypes.add(star);
                }
            }
            case "column" -> {
                double h = num(cue.get("h"), tick, duration, a.params, 2.0);
                for (int i = 0; i < count; i++) {
                    points.add(center.add(0, h * i / count, 0));
                    pointTypes.add(star);
                }
            }
            case "sphere" -> {
                for (int i = 0; i < count; i++) {
                    double theta = Math.PI * 2.0 * i / count;
                    double phi = Math.acos(1.0 - 2.0 * (i + 0.5) / count);
                    points.add(center.add(
                            r * Math.sin(phi) * Math.cos(theta + phase),
                            r * Math.cos(phi),
                            r * Math.sin(phi) * Math.sin(theta + phase)));
                    pointTypes.add(star);
                }
            }
            case "beam" -> {
                Vec3 target;
                if (a.params.containsKey("targetX")) {
                    target = new Vec3(a.params.get("targetX"), a.params.get("targetY"),
                            a.params.get("targetZ"));
                } else {
                    target = center.add(0, num(cue.get("toY"), tick, duration, a.params, 1.0) - y, 0);
                }
                for (int i = 0; i < count; i++) {
                    double t = count == 1 ? 0 : (double) i / (count - 1);
                    points.add(center.lerp(target, t));
                    pointTypes.add(star);
                }
            }
            case "constellation" -> {
                int total = count;
                int lit = Math.max(0, Math.min(total,
                        (int) num(cue.get("lit"), tick, duration, a.params, total)));
                SimpleParticleType lineType = simple(
                        cue.has("line") ? cue.get("line").getAsString() : particleName);
                int linePoints = Math.max(1,
                        (int) num(cue.get("linePoints"), tick, duration, a.params, 3));
                Vec3 previous = null;
                Vec3 first = null;
                for (int i = 0; i < lit; i++) {
                    double angle = phase + i * (Math.PI * 2.0 / total);
                    Vec3 point = center.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
                    points.add(point);
                    pointTypes.add(star);
                    if (previous != null) {
                        for (int j = 1; j <= linePoints; j++) {
                            points.add(previous.lerp(point, (double) j / (linePoints + 1)));
                            pointTypes.add(lineType);
                        }
                    }
                    if (first == null) {
                        first = point;
                    }
                    previous = point;
                }
                if (lit >= total && total > 2 && previous != null && first != null) {
                    for (int j = 1; j <= linePoints; j++) {
                        points.add(previous.lerp(first, (double) j / (linePoints + 1)));
                        pointTypes.add(lineType);
                    }
                }
            }
            default -> {
                return;
            }
        }
        if (star == null) {
            return;
        }
        double drop = num(cue.get("drop"), tick, duration, a.params, 0);
        for (int i = 0; i < points.size(); i++) {
            ParticleOptions type = pointTypes.get(i);
            if (type == null) {
                continue;
            }
            Vec3 p = points.get(i);
            if (drop != 0) {
                sendExact(a.level, type, p, 0, -drop, 0);
            } else {
                send(a.level, type, p, 0, 0, 0, 0, 1);
            }
        }
    }

    // ---------------- particle plumbing ----------------

    private static SimpleParticleType simple(String name) {
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(
                Identifier.parse(name.contains(":") ? name : "minecraft:" + name));
        return type instanceof SimpleParticleType simpleType ? simpleType : null;
    }

    /** Resolves a particle cue entry, applying colour where the particle type supports it. */
    public static ParticleOptions particle(String name, JsonObject cue) {
        return particle(name, cue, java.util.Map.of());
    }

    static ParticleOptions particle(String name, JsonObject cue, java.util.Map<String, Double> params) {
        String normalized = name.contains(":") ? name : "minecraft:" + name;
        if ("minecraft:flash".equals(normalized)) {
            return ColorParticleOption.create(ParticleTypes.FLASH, colour(cue, params));
        }
        if ("minecraft:dust".equals(normalized)) {
            return new net.minecraft.core.particles.DustParticleOptions(colour(cue, params), 1.0f);
        }
        if ("minecraft:dust_color_transition".equals(normalized)) {
            return new net.minecraft.core.particles.DustColorTransitionOptions(
                    colour(cue, params), 0xFFFFFF, 1.0f);
        }
        return simple(normalized);
    }

    /** A colour from the cue's {@code colour} field: hex string, palette key or
     *  {@code {"param": "colour"}} resolved from runtime params, default white. */
    static int colour(JsonObject cue) {
        return colour(cue, java.util.Map.of());
    }

    static int colour(JsonObject cue, java.util.Map<String, Double> params) {
        if (!cue.has("colour")) {
            return 0xFFFFFF;
        }
        if (cue.get("colour").isJsonObject()) {
            JsonObject spec = cue.getAsJsonObject("colour");
            if (spec.has("param")) {
                return (int) (double) params.getOrDefault(spec.get("param").getAsString(), (double) 0xFFFFFF);
            }
            return 0xFFFFFF;
        }
        String raw = cue.get("colour").getAsString();
        var palette = data().getAsJsonObject("palette");
        if (palette != null && palette.has(raw)) {
            raw = palette.get(raw).getAsString();
        }
        try {
            return Integer.parseInt(raw.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0xFFFFFF;
        }
    }

    static void send(ServerLevel level, ParticleOptions options, Vec3 pos,
            double dx, double dy, double dz, float speed, int count) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.x, pos.y, pos.z) > VIEW_RANGE * VIEW_RANGE) {
                continue;
            }
            player.connection.send(new ClientboundLevelParticlesPacket(
                    options, false, false, pos.x, pos.y, pos.z,
                    (float) dx, (float) dy, (float) dz, speed, count));
        }
    }

    /** count=0 packet: exactly one particle with an exact velocity. */
    private static void sendExact(ServerLevel level, ParticleOptions options, Vec3 pos,
            double vx, double vy, double vz) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.x, pos.y, pos.z) > VIEW_RANGE * VIEW_RANGE) {
                continue;
            }
            player.connection.send(new ClientboundLevelParticlesPacket(
                    options, false, true, pos.x, pos.y, pos.z,
                    (float) vx, (float) vy, (float) vz, 1.0f, 0));
        }
    }

    // ---------------- data plumbing ----------------

    /**
     * Resolves a numeric field: plain number, {@code {"from","to"}} interpolated
     * over the timeline duration, or {@code {"base","param","scale"}} runtime.
     */
    static double num(JsonElement el, int tick, int duration, Map<String, Double> params, double fallback) {
        if (el == null) {
            return fallback;
        }
        if (el.isJsonPrimitive()) {
            return el.getAsDouble();
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("from") && o.has("to")) {
                double t = duration <= 0 ? 1.0 : Math.min(1.0, (double) tick / duration);
                return o.get("from").getAsDouble() + (o.get("to").getAsDouble() - o.get("from").getAsDouble()) * t;
            }
            if (o.has("base")) {
                double value = o.get("base").getAsDouble();
                if (o.has("param")) {
                    double scale = o.has("scale") ? o.get("scale").getAsDouble() : 1.0;
                    value += params.getOrDefault(o.get("param").getAsString(), 0.0) * scale;
                }
                return value;
            }
        }
        return fallback;
    }

    // ---------------- lint support ----------------

    /**
     * Estimated particle cost of one firing of a cue. Beams/count-based shapes
     * cost their count; constellations cost lit stars plus line points.
     */
    public static int cueCost(JsonObject cue) {
        if (!cue.has("shape")) {
            return 0; // sound-only cue
        }
        String shape = cue.get("shape").getAsString();
        int count = cue.has("count") ? Math.max(1, (int) worstCase(cue.get("count"))) : 8;
        if ("constellation".equals(shape)) {
            int lit = cue.has("lit") && cue.get("lit").isJsonPrimitive()
                    ? cue.get("lit").getAsInt() : count;
            // time-interpolated lit counts worst-case: the full ring
            if (cue.has("lit") && cue.get("lit").isJsonObject()) {
                lit = count;
            }
            int linePoints = cue.has("linePoints") ? Math.max(1, cue.get("linePoints").getAsInt()) : 3;
            int segments = Math.min(lit, count);
            return Math.min(lit, count) + segments * linePoints;
        }
        if ("flash".equals(shape)) {
            return 1;
        }
        return count;
    }

    /**
     * Worst-case value of a numeric field for lint: time-interpolated fields
     * use the larger endpoint; runtime parameters are assumed to reach 32
     * (the largest stage/count the rituals bind).
     */
    static double worstCase(JsonElement el) {
        if (el == null) {
            return 0;
        }
        if (el.isJsonPrimitive()) {
            return el.getAsDouble();
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("from") && o.has("to")) {
                return Math.max(o.get("from").getAsDouble(), o.get("to").getAsDouble());
            }
            if (o.has("base")) {
                double scale = o.has("scale") ? o.get("scale").getAsDouble() : 1.0;
                return o.get("base").getAsDouble() + (o.has("param") ? 32.0 * scale : 0);
            }
        }
        return 0;
    }

    /**
     * Validates one timeline definition against the particle budgets and the
     * registries; used both by DataLint on the shipped data and by tests on
     * synthetic over-budget input. Errors are human-readable strings.
     */
    public static List<String> validate(String name, JsonObject def) {
        List<String> errors = new ArrayList<>();
        int duration = def.has("duration") ? def.get("duration").getAsInt() : 20;
        if (duration <= 0) {
            errors.add(name + ": duration must be positive");
        }
        JsonArray cues = def.getAsJsonArray("cues");
        if (cues == null || cues.isEmpty()) {
            errors.add(name + ": no cues");
            return errors;
        }
        Map<Integer, Integer> perTick = new HashMap<>();
        long total = 0;
        for (JsonElement el : cues) {
            JsonObject cue = el.getAsJsonObject();
            int cost = cueCost(cue);
            String particle = cue.has("particle") ? cue.get("particle").getAsString() : null;
            if (cue.has("shape") && particle != null && particle(particle, cue) == null) {
                errors.add(name + ": unknown particle '" + particle + "'");
            }
            for (String extra : List.of("star", "line")) {
                if (cue.has(extra) && simple(cue.get(extra).getAsString()) == null) {
                    errors.add(name + ": unknown " + extra + " particle '" + cue.get(extra).getAsString() + "'");
                }
            }
            if (cue.has("sound")) {
                String soundId = cue.get("sound").getAsString();
                if (BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(soundId)) == null
                        && !com.slimefun.fabric.horizons.SnhSounds.knownSoundIds().contains(soundId)) {
                    errors.add(name + ": unknown sound '" + soundId + "'");
                }
            }
            if (cue.has("colour") && cue.get("colour").isJsonPrimitive() && colour(cue) == 0xFFFFFF
                    && !"white".equalsIgnoreCase(cue.get("colour").getAsString())
                    && !"#ffffff".equalsIgnoreCase(cue.get("colour").getAsString())) {
                errors.add(name + ": colour '" + cue.get("colour").getAsString() + "' does not resolve");
            }
            if (cue.has("colour") && cue.get("colour").isJsonObject()
                    && !cue.getAsJsonObject("colour").has("param")) {
                errors.add(name + ": colour object must be a param reference");
            }
            if (cost == 0) {
                continue;
            }
            int at = cue.has("at") ? cue.get("at").getAsInt() : 0;
            int every = cue.has("every") ? cue.get("every").getAsInt() : 0;
            int until = cue.has("until") ? cue.get("until").getAsInt() : duration;
            if (every <= 0) {
                perTick.merge(at, cost, Integer::sum);
                total += cost;
            } else {
                for (int t = at; t <= Math.min(until, duration); t += every) {
                    perTick.merge(t, cost, Integer::sum);
                    total += cost;
                }
            }
        }
        for (var entry : perTick.entrySet()) {
            if (entry.getValue() > PARTICLES_PER_TICK_BUDGET) {
                errors.add(name + ": tick " + entry.getKey() + " emits " + entry.getValue()
                        + " particles, budget " + PARTICLES_PER_TICK_BUDGET);
            }
        }
        if (duration <= ONESHOT_DURATION_CAP && total > PARTICLES_TOTAL_BUDGET) {
            errors.add(name + ": timeline emits " + total + " particles in total, budget "
                    + PARTICLES_TOTAL_BUDGET);
        }
        return errors;
    }
}
