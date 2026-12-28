package com.slimefun.fabric.horizons;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * SNH audio identity router: every non-trivial playSound in the horizons
 * layers goes through a cue key in {@code slimefun/horizons/sounds.json}
 * instead of a hard-coded vanilla event. Cue categories decide what plays:
 *
 * <ul>
 * <li>{@code critical} — gameplay feedback (a craft confirmation the player
 *     acts on). Always the vanilla fallback event: server-side we cannot
 *     know whether the client carries the pack, so critical cues never
 *     depend on it.</li>
 * <li>{@code ambience}/{@code flourish} — the art-directed layer. Played as
 *     an unregistered direct-holder sound event in the slimefun namespace;
 *     pack clients resolve it through the pack's sounds.json into the
 *     layered vanilla-file mix, pack-less clients hear nothing, which is
 *     acceptable for flavor.</li>
 * </ul>
 *
 * <p>Budget: at most {@code chunkBudget} cue emissions per chunk per 20-tick
 * window (data), so machine-dense chunks cannot stack dozens of run loops.
 * The budget applies to ambience/flourish cues only — critical cues are
 * already rate-limited by the interactions that cause them.
 */
public final class SnhSounds {

    private static JsonObject data;
    private static final Map<String, SoundEvent> EVENT_CACHE = new HashMap<>();
    /** dim;chunkX;chunkZ -> (windowStartTick << 16) | count, packed in longs. */
    private static final Map<String, long[]> CHUNK_WINDOWS = new HashMap<>();

    private SnhSounds() {
    }

    /** The parsed sounds.json root, loaded lazily. */
    public static synchronized JsonObject data() {
        if (data == null) {
            InputStream stream = SnhSounds.class.getResourceAsStream("/slimefun/horizons/sounds.json");
            if (stream == null) {
                throw new IllegalStateException("Missing generated data file: horizons/sounds.json");
            }
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                data = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (java.io.IOException e) {
                throw new IllegalStateException("Could not read horizons/sounds.json", e);
            }
        }
        return data;
    }

    /** The cue definition for a key, or null. Test hook + DataLint access. */
    public static JsonObject cue(String key) {
        JsonObject cues = data().getAsJsonObject("cues");
        return cues != null && cues.has(key) ? cues.getAsJsonObject(key) : null;
    }

    /**
     * Resolves a sound id to a playable event. Vanilla ids resolve through
     * the registry; slimefun-namespace ids become unregistered
     * variable-range events — the clientbound sound packet encodes them
     * inline, so no registry slot (and no init-time registration) is needed.
     */
    public static SoundEvent eventFor(String soundId) {
        return EVENT_CACHE.computeIfAbsent(soundId, id -> {
            if (id.startsWith("minecraft:")) {
                SoundEvent registered = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(id));
                if (registered != null) {
                    return registered;
                }
            }
            return SoundEvent.createVariableRangeEvent(Identifier.parse(id));
        });
    }

    /**
     * Plays a cue at a position. Returns true when a sound was emitted —
     * false for unknown cues and for ambience suppressed by the chunk budget,
     * so tests can assert the real emission path.
     */
    public static boolean play(ServerLevel level, BlockPos pos, String cueKey) {
        JsonObject cue = cue(cueKey);
        if (cue == null) {
            return false;
        }
        String category = cue.has("category") ? cue.get("category").getAsString() : "flourish";
        boolean critical = "critical".equals(category);
        if (!critical && !budgetAllows(level, pos)) {
            return false;
        }
        String soundId = critical && cue.has("fallback")
                ? cue.get("fallback").getAsString()
                : cue.get("sound").getAsString();
        float volume = cue.has("volume") ? cue.get("volume").getAsFloat() : 1.0f;
        float pitch = cue.has("pitch") ? cue.get("pitch").getAsFloat() : 1.0f;
        emitCue(level, pos, soundId, cue, volume, pitch);
        return true;
    }

    /** Pitched variant for cues whose pitch is keyed to game state (still bells). */
    public static boolean play(ServerLevel level, BlockPos pos, String cueKey, float pitchScale) {
        JsonObject cue = cue(cueKey);
        if (cue == null) {
            return false;
        }
        String category = cue.has("category") ? cue.get("category").getAsString() : "flourish";
        boolean critical = "critical".equals(category);
        if (!critical && !budgetAllows(level, pos)) {
            return false;
        }
        String soundId = critical && cue.has("fallback")
                ? cue.get("fallback").getAsString()
                : cue.get("sound").getAsString();
        float volume = cue.has("volume") ? cue.get("volume").getAsFloat() : 1.0f;
        float pitch = (cue.has("pitch") ? cue.get("pitch").getAsFloat() : 1.0f) * pitchScale;
        emitCue(level, pos, soundId, cue, volume, pitch);
        return true;
    }

    /** Emits the cue's sound. A vanilla sound event is a single random pick
     *  from its sounds array, so a multi-layer composition can never play
     *  simultaneously through one event — layered cues declare their layer
     *  count in the data and fire one event per layer, each resolving to the
     *  pack's single-layer sub-key `<sound>.<n>`. Single-layer cues fire the
     *  base key as-is. */
    private static void emitCue(ServerLevel level, BlockPos pos, String soundId,
                                JsonObject cue, float volume, float pitch) {
        int layers = cue.has("layers") ? cue.get("layers").getAsInt() : 1;
        playLayered(level, pos, soundId, layers, volume, pitch);
    }

    /** Layer count declared for the cue whose sound id matches, or 1 — lets
     *  FxTimeline expand direct slimefun: sound references the same way. */
    public static int layersFor(String soundId) {
        for (var e : data().getAsJsonObject("cues").entrySet()) {
            var cue = e.getValue().getAsJsonObject();
            if (cue.get("sound").getAsString().equals(soundId)) {
                return cue.has("layers") ? cue.get("layers").getAsInt() : 1;
            }
        }
        return 1;
    }

    /** Plays a sound id, expanding layered slimefun: compositions into one
     *  simultaneous event per layer (`<sound>.<n>` sub-keys in the pack). */
    public static void playLayered(ServerLevel level, BlockPos pos, String soundId,
                                   int layers, float volume, float pitch) {
        if (layers <= 1 || !soundId.startsWith("slimefun:")) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    Holder.direct(eventFor(soundId)), SoundSource.BLOCKS, volume, pitch);
            return;
        }
        for (int layer = 1; layer <= layers; layer++) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    Holder.direct(eventFor(soundId + "." + layer)), SoundSource.BLOCKS, volume, pitch);
        }
    }

    /** Consumes one emission slot of the chunk budget — public so FxTimeline
     *  sound cues on custom keys stay inside the same per-chunk budget. */
    public static boolean budgetAllows(ServerLevel level, BlockPos pos) {
        int budget = data().has("chunkBudget") ? data().get("chunkBudget").getAsInt() : 12;
        String key = level.dimension().identifier() + ";" + (pos.getX() >> 4) + ";" + (pos.getZ() >> 4);
        int tick = level.getServer().getTickCount();
        boolean known = CHUNK_WINDOWS.containsKey(key);
        long[] window = CHUNK_WINDOWS.computeIfAbsent(key, k -> new long[2]);
        if (!known) {
            // first emission from this chunk: drop entries for chunks whose
            // window has expired so long-running servers do not accumulate
            // counters for every chunk that ever emitted audio
            int currentWindow = tick / 20;
            CHUNK_WINDOWS.entrySet().removeIf(e -> e.getValue()[0] != currentWindow
                    && !e.getKey().equals(key));
        }
        if (window[0] != tick / 20) {
            window[0] = tick / 20;
            window[1] = 0;
        }
        if (window[1] >= budget) {
            return false;
        }
        window[1]++;
        return true;
    }

    /** Custom slimefun: sound ids declared by the cue data — the sound-event
     *  validation in FxTimeline accepts these even though they never enter
     *  the vanilla registry. */
    public static java.util.Set<String> knownSoundIds() {
        var ids = new java.util.HashSet<String>();
        for (var e : data().getAsJsonObject("cues").entrySet()) {
            ids.add(e.getValue().getAsJsonObject().get("sound").getAsString());
        }
        return ids;
    }

    /** Test hook: emissions counted for the chunk in the current window. */
    public static int chunkEmissions(ServerLevel level, BlockPos pos) {
        String key = level.dimension().identifier() + ";" + (pos.getX() >> 4) + ";" + (pos.getZ() >> 4);
        long[] window = CHUNK_WINDOWS.get(key);
        int tick = level.getServer().getTickCount();
        return window != null && window[0] == tick / 20 ? (int) window[1] : 0;
    }
}
