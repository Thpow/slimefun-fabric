package com.slimefun.fabric.horizons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Slimetech New Horizons item_display multi-part machines ("rigs", art
 * direction 4.2 / J4). A rig is a small set of display entities owned by one
 * slimefun block position, described in {@code slimefun/horizons/rigs.json}.
 * Parts use vanilla item models only, so a client without the resource pack
 * still sees something sensible.
 *
 * <p>Lifecycle: {@link #onPlaced} spawns (hooked from exact placement),
 * {@link #onBroken} removes (hooked before machine state is wiped), the
 * chunk-load sweep reattaches rigs whose entities went missing and discards
 * orphans tagged {@code sf_rig} whose owner block is gone. UUIDs live in the
 * block's machine state under {@code rig} / {@code rig_parts}, same pattern
 * as {@code hologram}. A per-chunk cap of 64 persistent rig entities degrades
 * extra machines to carrier-only.
 *
 * <p>Motion uses client-side interpolation: spinning parts receive one
 * transformation keyframe every few ticks (a step of at most ~120 degrees,
 * since larger quaternion steps are ambiguous) with the interpolation
 * duration matching the step interval — one metadata packet per part per
 * step instead of twenty server steps per second. Controllers run only while
 * a player is within 32 blocks.
 *
 * <p>No entities spawn under {@code slimefun.gametest} unless a test opts in
 * with {@code -Dslimefun.gametest.rigs=true}; the storage record is written
 * either way so tests can assert on it.
 *
 * <p>This class is a main initializer and must be instantiated by the mod
 * integrator. Wiring needed beyond instantiation: {@code Rigs.onPlaced} from
 * {@code SlimefunBlocks.onExactPlacement} and {@code Rigs.onBroken} from the
 * break handler before machine state is cleared.
 */
public final class Rigs implements ModInitializer {

    public static final String KEY = "rig";
    public static final String PARTS_KEY = "rig_parts";
    public static final String TAG = "sf_rig";
    public static final int CHUNK_CAP = 64;
    private static final double CONTROLLER_RANGE = 32.0;

    private static JsonObject data;
    /** sf id -> rig name, built from the rigs.json "items" lists. */
    private static final Map<String, String> ASSIGNMENTS = new HashMap<>();

    /** In-memory keyframe controllers: storage key -> spinning part state. */
    private record SpinPart(UUID uuid, String axis, double degreesPerStep, int interval,
            double baseScale, String scaleFrom, float minScale, float maxScale,
            double ox, double oy, double oz, Quaternionf tilt, double angle) {}
    private record Controller(String dim, BlockPos pos, List<SpinPart> parts, int cooldown) {}
    private static final Map<String, Controller> CONTROLLERS = new HashMap<>();

    /** Chunk-load sweeps are deferred because the load callback fires before
     *  the chunk is queryable through the level; reading even a block in the
     *  same chunk there can reenter the chunk pipeline and deadlock startup. */
    private record PendingSweep(ResourceKey<Level> dimension, int chunkX, int chunkZ, int attempts) {}
    private static final ConcurrentLinkedQueue<PendingSweep> PENDING_SWEEPS = new ConcurrentLinkedQueue<>();

    private static boolean registered;

    /** Idempotent: safe for the integrator and for GameTests wiring themselves. */
    public static void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        indexAssignments();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            drainPendingSweeps(server);
            tickControllers(server);
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> PENDING_SWEEPS.offer(
                new PendingSweep(level.dimension(), chunk.getPos().x(), chunk.getPos().z(), 0)));
        // early-phase break hook: electric/machine AFTER handlers clear machine
        // state in the default phase, so rig cleanup must run before them
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.addPhaseOrdering(
                BREAK_PHASE, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register(
                BREAK_PHASE, (level, player, pos, state, blockEntity) -> {
                    if (level instanceof ServerLevel sl) {
                        onBroken(sl, pos);
                    }
                });
    }

    private static final net.minecraft.resources.Identifier BREAK_PHASE =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("slimefun", "rig_break");

    @Override
    public void onInitialize() {
        registerOnce();
    }

    /** The parsed rigs.json root, loaded lazily. */
    public static synchronized JsonObject data() {
        if (data == null) {
            InputStream stream = Rigs.class.getResourceAsStream("/slimefun/horizons/rigs.json");
            if (stream == null) {
                throw new IllegalStateException("Missing generated data file: horizons/rigs.json");
            }
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                data = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (java.io.IOException e) {
                throw new IllegalStateException("Could not read horizons/rigs.json", e);
            }
        }
        return data;
    }

    private static void indexAssignments() {
        if (!ASSIGNMENTS.isEmpty()) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : data().entrySet()) {
            JsonObject rig = e.getValue().getAsJsonObject();
            if (!rig.has("items")) {
                continue;
            }
            for (JsonElement item : rig.getAsJsonArray("items")) {
                ASSIGNMENTS.put(item.getAsString(), e.getKey());
            }
        }
    }

    /** The rig assigned to a slimefun item id, or null. */
    public static String rigFor(String sfId) {
        indexAssignments();
        return ASSIGNMENTS.get(sfId);
    }

    // ---------------- lifecycle ----------------

    /**
     * Placement hook: records the rig in machine state and spawns the parts.
     * Cheap no-op for items with no rig. Safe under gametest: the record is
     * written but no entities spawn unless the test opted in.
     */
    public static void onPlaced(ServerLevel level, BlockPos pos, String sfId) {
        String rigName = rigFor(sfId);
        if (rigName == null) {
            return;
        }
        registerOnce(); // self-wire on first use; integrator instantiation stays a no-op
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        CompoundTag state = storage.machineState(key);
        state.putString(KEY, rigName);
        storage.touchMachines();
        attach(level, pos, key, rigName);
    }

    /**
     * Swaps a placed block's rig for another one in place — used when a block
     * changes visual state after placement (sanctuary consecration retargets
     * the core to the tier-composite rig). Existing parts are discarded, the
     * new rig is recorded under KEY so reattach, sweep and break cleanup all
     * keep working unchanged.
     */
    public static void retarget(ServerLevel level, BlockPos pos, String rigName) {
        if (data().getAsJsonObject(rigName) == null) {
            return;
        }
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        CompoundTag state = storage.machineState(key);
        discardParts(level, state);
        CONTROLLERS.remove(key);
        state.putString(KEY, rigName);
        state.remove(PARTS_KEY);
        storage.touchMachines();
        attach(level, pos, key, rigName);
    }

    /**
     * Break hook: discards every part entity and clears the rig keys. Must run
     * before machine state is wiped, exactly like {@code Holograms.clear}.
     */
    public static void onBroken(ServerLevel level, BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        CompoundTag state = storage.machineStateOrNull(key);
        if (state == null || !state.contains(KEY)) {
            return;
        }
        discardParts(level, state);
        state.remove(KEY);
        state.remove(PARTS_KEY);
        CONTROLLERS.remove(key);
    }

    /** Discards the entities listed in the state's rig part list. */
    private static void discardParts(ServerLevel level, CompoundTag state) {
        for (String uuid : state.getStringOr(PARTS_KEY, "").split(",")) {
            if (uuid.isEmpty()) {
                continue;
            }
            var entity = level.getEntity(UUID.fromString(uuid));
            if (entity != null) {
                entity.discard();
            }
        }
    }

    /**
     * Spawns the rig's parts for a placed block, unless they already exist,
     * the chunk is at cap, or entities are suppressed under gametest.
     */
    private static void attach(ServerLevel level, BlockPos pos, String key, String rigName) {
        if (Boolean.getBoolean("slimefun.gametest") && !Boolean.getBoolean("slimefun.gametest.rigs")) {
            return;
        }
        JsonObject rig = data().getAsJsonObject(rigName);
        if (rig == null) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineState(key);
        // reattach: any stored uuid that still resolves means the rig is alive
        String existing = state.getStringOr(PARTS_KEY, "");
        if (!existing.isEmpty()) {
            List<String> storedUuids = new ArrayList<>();
            boolean alive = false;
            for (String uuid : existing.split(",")) {
                if (uuid.isEmpty()) {
                    continue;
                }
                storedUuids.add(uuid);
                if (level.getEntity(UUID.fromString(uuid)) != null) {
                    alive = true;
                }
            }
            if (alive) {
                // entities survived (restart, chunk reload): the in-memory
                // keyframe controllers did not, so rebuild them for the
                // surviving parts instead of dropping the rig on the floor
                rebuildController(level, pos, key, rig, storedUuids);
                return;
            }
        }
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        int inChunk = countRigEntities(level, chunkX, chunkZ);
        List<String> uuids = new ArrayList<>();
        List<SpinPart> spins = new ArrayList<>();
        for (JsonElement el : rig.getAsJsonArray("parts")) {
            JsonObject part = el.getAsJsonObject();
            if (inChunk >= CHUNK_CAP) {
                break; // per-chunk cap: degrade to carrier-only
            }
            Display.ItemDisplay display = spawnPart(level, pos, part);
            if (display == null) {
                continue;
            }
            inChunk++;
            uuids.add(display.getUUID().toString());
            SpinPart spin = spinPart(part, display);
            if (spin != null) {
                spins.add(spin);
            }
        }
        state.putString(PARTS_KEY, String.join(",", uuids));
        storage.touchMachines();
        if (!spins.isEmpty()) {
            CONTROLLERS.put(key, new Controller(level.dimension().identifier().toString(),
                    pos.immutable(), spins, 0));
        }
    }

    /**
     * Rebuilds the spin/scale controller for a rig whose entities survived a
     * restart, pairing stored UUIDs with the rig's animated parts in spawn
     * order. Pairing drift from partially spawned rigs is cosmetic only.
     */
    private static void rebuildController(ServerLevel level, BlockPos pos, String key,
            JsonObject rig, List<String> storedUuids) {
        List<SpinPart> spins = new ArrayList<>();
        int index = 0;
        for (JsonElement el : rig.getAsJsonArray("parts")) {
            if (index >= storedUuids.size()) {
                break;
            }
            JsonObject part = el.getAsJsonObject();
            String uuid = storedUuids.get(index++);
            if (!part.has("spin") && !part.has("scaleFrom")) {
                continue;
            }
            var entity = level.getEntity(UUID.fromString(uuid));
            if (!(entity instanceof Display.ItemDisplay display)) {
                continue;
            }
            SpinPart spin = spinPart(part, display);
            if (spin != null) {
                spins.add(spin);
            }
        }
        if (!spins.isEmpty()) {
            CONTROLLERS.put(key, new Controller(level.dimension().identifier().toString(),
                    pos.immutable(), spins, 0));
        }
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay spawnPart(ServerLevel level, BlockPos pos, JsonObject part) {
        String partItem = part.get("item").getAsString();
        ItemStack partStack = null;
        if (partItem.startsWith("slimefun:")) {
            // pack item_model id: a paper holder carries the model reference;
            // without the pack the part renders as a small paper sheet
            partStack = new ItemStack(net.minecraft.world.item.Items.PAPER);
            partStack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,
                    Identifier.parse(partItem));
        } else {
            var itemType = BuiltInRegistries.ITEM.getValue(Identifier.parse(partItem));
            if (itemType != null) {
                partStack = new ItemStack(itemType);
            }
        }
        if (partStack == null) {
            return null;
        }
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level);
        display.getSlot(0).set(partStack);
        double[] offset = offset(part);
        display.snapTo(pos.getX() + 0.5 + offset[0], pos.getY() + offset[1], pos.getZ() + 0.5 + offset[2]);
        display.setNoGravity(true);
        double scale = part.has("scale") ? part.get("scale").getAsDouble() : 1.0;
        display.setTransformation(new Transformation(
                new Vector3f(0, 0, 0), tilt(part), new Vector3f((float) scale, (float) scale, (float) scale),
                new Quaternionf()));
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        if (part.has("brightness")) {
            display.setBrightnessOverride(new net.minecraft.util.Brightness(
                    part.get("brightness").getAsInt(), part.get("brightness").getAsInt()));
        }
        display.setViewRange(0.5f);
        display.addTag(TAG);
        display.addTag(TAG + "_at;" + keyOf(level, pos));
        level.addFreshEntity(display);
        return display;
    }

    private static SpinPart spinPart(JsonObject part, Display.ItemDisplay display) {
        if (!part.has("spin")) {
            if (!part.has("scaleFrom")) {
                return null;
            }
        }
        double scale = part.has("scale") ? part.get("scale").getAsDouble() : 1.0;
        String axis = "y";
        double degreesPerStep = 0;
        int interval = 20;
        if (part.has("spin")) {
            JsonObject spin = part.getAsJsonObject("spin");
            axis = spin.has("axis") ? spin.get("axis").getAsString() : "y";
            double period = spin.get("period").getAsDouble();
            // step of at most ~120 degrees: quaternion interpolation is
            // ambiguous at 180+, so fast spins keyframe more often
            interval = (int) Math.max(1, Math.min(20, Math.floor(Math.abs(period) / 3.0)));
            degreesPerStep = 360.0 * interval / period;
        }
        double[] offset = offset(part);
        return new SpinPart(display.getUUID(), axis, degreesPerStep, interval, scale,
                part.has("scaleFrom") ? part.get("scaleFrom").getAsString() : null,
                part.has("min") ? part.get("min").getAsFloat() : 0.4f,
                part.has("max") ? part.get("max").getAsFloat() : 1.0f,
                offset[0], offset[1], offset[2], tilt(part), 0);
    }

    // ---------------- keyframe controller ----------------

    private static void tickControllers(net.minecraft.server.MinecraftServer server) {
        var it = CONTROLLERS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Controller c = entry.getValue();
            ServerLevel level = levelFor(server, c.dim);
            if (level == null || !level.isLoaded(c.pos)) {
                continue; // chunk unloaded: entities are frozen with it, resume on load
            }
            // controllers run only while a player is nearby
            Vec3 center = Vec3.atCenterOf(c.pos);
            boolean watched = level.players().stream()
                    .anyMatch(p -> p.distanceToSqr(center) < CONTROLLER_RANGE * CONTROLLER_RANGE);
            if (!watched) {
                continue;
            }
            int cooldown = c.cooldown - 1;
            if (cooldown > 0) {
                entry.setValue(new Controller(c.dim, c.pos, c.parts, cooldown));
                continue;
            }
            int nextInterval = 20;
            List<SpinPart> updated = new ArrayList<>();
            boolean anyAlive = false;
            for (SpinPart part : c.parts) {
                var entity = level.getEntity(part.uuid);
                if (!(entity instanceof Display.ItemDisplay display)) {
                    updated.add(part);
                    continue;
                }
                anyAlive = true;
                double angle = part.angle + part.degreesPerStep;
                double scale = part.baseScale;
                if (part.scaleFrom != null) {
                    scale = part.minScale + (part.maxScale - part.minScale)
                            * boundValue(part.scaleFrom, level, c.pos);
                }
                Quaternionf rotation = part.tilt != null ? new Quaternionf(part.tilt) : new Quaternionf();
                rotation.rotateAxis((float) Math.toRadians(angle), axisVector(part.axis));
                display.setTransformationInterpolationDelay(0);
                display.setTransformationInterpolationDuration(part.interval);
                display.setTransformation(new Transformation(
                        new Vector3f(0, 0, 0), rotation,
                        new Vector3f((float) scale, (float) scale, (float) scale), new Quaternionf()));
                nextInterval = Math.min(nextInterval, part.interval);
                updated.add(new SpinPart(part.uuid, part.axis, part.degreesPerStep, part.interval,
                        part.baseScale, part.scaleFrom, part.minScale, part.maxScale,
                        part.ox, part.oy, part.oz, part.tilt, angle % 360.0));
            }
            if (!anyAlive && !c.parts.isEmpty()) {
                it.remove();
                continue;
            }
            entry.setValue(new Controller(c.dim, c.pos, updated, nextInterval));
        }
    }

    /** Binds a rig variable: energyFraction reads the machine's stored charge. */
    private static double boundValue(String variable, ServerLevel level, BlockPos pos) {
        if (!"energyFraction".equals(variable)) {
            return 0;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        long charge = storage.charge(key);
        String sfId = SlimefunBlocks.idAt(level, pos);
        long capacity = 0;
        if (sfId != null) {
            var machine = Electric.machine(sfId);
            if (machine != null) {
                capacity = machine.capacity();
            } else {
                var generator = Electric.generator(sfId);
                if (generator != null) {
                    capacity = generator.capacity();
                }
            }
        }
        if (capacity <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(1.0, (double) charge / capacity));
    }

    // ---------------- chunk sweep ----------------

    /** Drain deferred sweeps after the chunk is visible through the level. */
    private static void drainPendingSweeps(MinecraftServer server) {
        int budget = 8;
        while (budget-- > 0) {
            PendingSweep pending = PENDING_SWEEPS.poll();
            if (pending == null) {
                return;
            }
            ServerLevel level = server.getLevel(pending.dimension());
            if (level == null) {
                continue;
            }
            var chunk = level.getChunkSource().getChunkNow(pending.chunkX(), pending.chunkZ());
            if (chunk == null) {
                if (pending.attempts() < 20) {
                    PENDING_SWEEPS.offer(new PendingSweep(pending.dimension(), pending.chunkX(),
                            pending.chunkZ(), pending.attempts() + 1));
                }
                continue;
            }
            sweepChunk(level, chunk);
        }
    }

    /**
     * Chunk-load sweep: discard orphan rig entities whose owner block is gone,
     * and reattach rigs whose entities did not survive an unload cycle.
     */
    private static void sweepChunk(ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        indexAssignments();
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        // orphan sweep: entities tagged sf_rig whose owner position no longer holds a rigged block
        var aabb = new net.minecraft.world.phys.AABB(
                chunkX * 16, level.getMinY(), chunkZ * 16,
                chunkX * 16 + 16, level.getMaxY(), chunkZ * 16 + 16);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        for (Display.ItemDisplay display : level.getEntitiesOfClass(Display.ItemDisplay.class, aabb)) {
            String ownerKey = null;
            for (String tag : display.entityTags()) {
                if (tag.startsWith(TAG + "_at;")) {
                    ownerKey = tag.substring((TAG + "_at;").length());
                    break;
                }
            }
            if (ownerKey == null) {
                continue;
            }
            BlockPos owner = parseKey(level, ownerKey);
            String sfId = owner != null ? SlimefunBlocks.idAt(level, owner) : null;
            CompoundTag state = owner != null ? storage.machineStateOrNull(key(level, owner)) : null;
            // a retargeted rig (consecrated sanctuary) is legitimate even when
            // the core item carries no placement-time rig of its own
            boolean hasRecordedRig = state != null && state.contains(KEY);
            boolean orphan;
            if (owner == null) {
                orphan = true;
            } else if (sfId == null) {
                // non-sf core (multiblock dressing): legitimate only while the
                // core block the rig declares is still standing — an exploded
                // or piston-moved dispenser must not keep its accents
                orphan = !hasRecordedRig || !coreBlockMatches(level, owner, state);
            } else {
                orphan = rigFor(sfId) == null && !hasRecordedRig;
            }
            if (orphan) {
                display.discard();
                continue;
            }
            if (state == null || !state.getStringOr(PARTS_KEY, "").contains(display.getUUID().toString())) {
                display.discard();
            }
        }
        // reattach sweep: rigged blocks in this chunk whose entities are missing
        for (var entry : storage.blockMap().entrySet()) {
            String[] parts = entry.getKey().split(";");
            if (parts.length != 4 || !parts[0].equals(level.dimension().identifier().toString())) {
                continue;
            }
            int x = Integer.parseInt(parts[1]);
            int z = Integer.parseInt(parts[3]);
            if ((x >> 4) != chunkX || (z >> 4) != chunkZ) {
                continue;
            }
            BlockPos pos = new BlockPos(x, Integer.parseInt(parts[2]), z);
            String key = key(level, pos);
            String rigName = rigFor(entry.getValue());
            // read-only first: creating state for every decorative block in a
            // loading chunk would bloat the machine save with empty entries
            CompoundTag state = storage.machineStateOrNull(key);
            // migration: sanctuaries consecrated before the halo pass, and
            // retargeted cores generally, are driven by the recorded state —
            // the tier composite is derived, never stored, so upgrades apply
            // it without spending another seal
            if (state != null && state.getBooleanOr("consecrated", false)) {
                int tier = state.getIntOr("tier", 0);
                String composite = "sanctuary_t" + tier;
                if (tier >= 1 && data().getAsJsonObject(composite) != null
                        && !composite.equals(state.getStringOr(KEY, ""))) {
                    discardParts(level, state);
                    state.putString(KEY, composite);
                    state.remove(PARTS_KEY);
                    storage.touchMachines();
                }
            }
            String recorded = state != null ? state.getStringOr(KEY, "") : "";
            if (rigName == null && recorded.isEmpty()) {
                continue;
            }
            if (state == null) {
                // automated placement records the block without state; the
                // sweep is the path that attaches its rig on first chunk load
                state = storage.machineState(key);
            }
            if (recorded.isEmpty()) {
                state.putString(KEY, rigName);
                storage.touchMachines();
                recorded = rigName;
            }
            // a retargeted rig (sanctuary consecration) is the one to rebuild —
            // the item's placement-time rig would resurrect the wrong parts
            attach(level, pos, key, recorded);
        }
        // multiblock cores are vanilla blocks: they never enter the block map,
        // so their rigs reattach from the machine-state index instead. A core
        // whose block no longer matches the rig's declared coreBlock was broken
        // without a break event (explosion, piston) — retire the rig record.
        for (String mkey : storage.machineStateKeys()) {
            String[] mparts = mkey.split(";");
            if (mparts.length != 4 || !mparts[0].equals(level.dimension().identifier().toString())) {
                continue;
            }
            int mx;
            int mz;
            try {
                mx = Integer.parseInt(mparts[1]);
                mz = Integer.parseInt(mparts[3]);
            } catch (NumberFormatException e) {
                continue;
            }
            if ((mx >> 4) != chunkX || (mz >> 4) != chunkZ || storage.blockMap().containsKey(mkey)) {
                continue;
            }
            CompoundTag mstate = storage.machineStateOrNull(mkey);
            if (mstate == null) {
                continue;
            }
            String mrecorded = mstate.getStringOr(KEY, "");
            if (mrecorded.isEmpty()) {
                continue;
            }
            BlockPos mpos = new BlockPos(mx, Integer.parseInt(mparts[2]), mz);
            if (!coreBlockMatches(level, mpos, mstate)) {
                discardParts(level, mstate);
                mstate.remove(KEY);
                mstate.remove(PARTS_KEY);
                CONTROLLERS.remove(mkey);
                storage.touchMachines();
                continue;
            }
            attach(level, mpos, mkey, mrecorded);
        }
    }

    /**
     * Rigs attached to non-sf cores declare the vanilla block they dress
     * ({@code coreBlock}); the accent is legitimate only while that block
     * stands. Rigs without the declaration answer true — sf-block cores are
     * governed by the block map instead.
     */
    private static boolean coreBlockMatches(ServerLevel level, BlockPos pos, CompoundTag state) {
        String rigName = state.getStringOr(KEY, "");
        JsonObject rig = rigName.isEmpty() ? null : data().getAsJsonObject(rigName);
        if (rig == null || !rig.has("coreBlock")) {
            return true;
        }
        var block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(rig.get("coreBlock").getAsString()));
        // unknown ids resolve to the registry's air default: accepting it
        // would match the hole left by a destroyed core, so air never matches
        if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) {
            return false;
        }
        return level.getBlockState(pos).is(block);
    }

    private static int countRigEntities(ServerLevel level, int chunkX, int chunkZ) {
        var aabb = new net.minecraft.world.phys.AABB(
                chunkX * 16, level.getMinY(), chunkZ * 16,
                chunkX * 16 + 16, level.getMaxY(), chunkZ * 16 + 16);
        int count = 0;
        for (Display.ItemDisplay display : level.getEntitiesOfClass(Display.ItemDisplay.class, aabb)) {
            if (display.entityTags().contains(TAG)) {
                count++;
            }
        }
        return count;
    }

    // ---------------- helpers ----------------

    private static double[] offset(JsonObject part) {
        double[] out = {0, 1.0, 0};
        if (part.has("offset")) {
            var arr = part.getAsJsonArray("offset");
            for (int i = 0; i < 3 && i < arr.size(); i++) {
                out[i] = arr.get(i).getAsDouble();
            }
        }
        return out;
    }

    private static Quaternionf tilt(JsonObject part) {
        Quaternionf q = new Quaternionf();
        if (part.has("tilt")) {
            var arr = part.getAsJsonArray("tilt");
            if (arr.size() >= 3) {
                q.rotateXYZ((float) Math.toRadians(arr.get(0).getAsDouble()),
                        (float) Math.toRadians(arr.get(1).getAsDouble()),
                        (float) Math.toRadians(arr.get(2).getAsDouble()));
            }
        }
        return q;
    }

    private static Vector3f axisVector(String axis) {
        return switch (axis) {
            case "x" -> new Vector3f(1, 0, 0);
            case "z" -> new Vector3f(0, 0, 1);
            default -> new Vector3f(0, 1, 0);
        };
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier().toString() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static String keyOf(ServerLevel level, BlockPos pos) {
        return key(level, pos);
    }

    private static BlockPos parseKey(ServerLevel level, String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ServerLevel levelFor(net.minecraft.server.MinecraftServer server, String dim) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }
}
