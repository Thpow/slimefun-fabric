package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * The sutra shelf's visible ledger projection (design section 8, the deferred
 * slot-state projection). The shelf's {@code sutras} machine-state list is the
 * authoritative record; this class projects it into the world as small book
 * item displays laid over the shelf's front-face slots — one book per ledger
 * entry, newest first, capped at the chiseled bookshelf's six slots. Each book
 * is the real {@code STILL_SUTRA_<rank>} item stack, so pack clients see the
 * sutra models and vanilla clients see ordinary books.
 *
 * <p>Lifecycle mirrors {@code Rigs}: display UUIDs live in the shelf's machine
 * state under {@code ledger_parts}, entities are tagged {@code sf_ledger} plus
 * {@code sf_ledger_at;<key>}, a break hook discards them before machine state
 * is wiped, and a chunk-load sweep reattaches projections whose entities went
 * missing while discarding orphans whose shelf is gone. The projection never
 * writes to world blocks or items — it is derived state only.
 *
 * <p>Unlike the always-on fixture rigs the projection is event-driven — it
 * spawns only when a sutra is recorded or a ledgered shelf loads — so it is
 * not suppressed under {@code slimefun.gametest}. Self-wires on first use,
 * same pattern as {@code Rigs.registerOnce}.
 */
public final class StillLedger {

    public static final String PARTS_KEY = "ledger_parts";
    public static final String TAG = "sf_ledger";
    /** A chiseled bookshelf holds six books; the projection honors that. */
    public static final int SLOT_CAP = 6;

    private StillLedger() {}

    private static boolean registered;

    /** Chunk-load sweeps are deferred because the load callback fires before
     *  the chunk is queryable through the level; reading the shelf block there
     *  can reenter the chunk pipeline and deadlock startup. */
    private record PendingSweep(String dimension, net.minecraft.world.level.chunk.ChunkAccess chunk) {}
    private static final ConcurrentLinkedDeque<PendingSweep> PENDING_SWEEPS = new ConcurrentLinkedDeque<>();

    /** Idempotent: safe for the integrator and for GameTests wiring themselves. */
    public static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillLedger::drainPendingSweeps);
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            PendingSweep pending = new PendingSweep(level.dimension().identifier().toString(), chunk);
            // Chunks known to contain a shelf jump the long startup backlog;
            // orphan-only chunks still drain eventually behind them.
            if (containsLedgerShelf(level, chunk)) {
                PENDING_SWEEPS.offerFirst(pending);
            } else {
                PENDING_SWEEPS.offer(pending);
            }
        });
        // early-phase break hook: the default-phase machine-state wipe in
        // SlimefunBlocks would orphan the projection otherwise
        PlayerBlockBreakEvents.AFTER.addPhaseOrdering(
                BREAK_PHASE, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        PlayerBlockBreakEvents.AFTER.register(BREAK_PHASE, (level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel sl) {
                onBroken(sl, pos);
            }
        });
    }

    private static final Identifier BREAK_PHASE =
            Identifier.fromNamespaceAndPath("slimefun", "ledger_break");

    /**
     * Re-derives the projection from the shelf's machine state: updates items
     * in place when the living displays already match the ledger, otherwise
     * rebuilds them. Idempotent — calling it repeatedly with unchanged state
     * neither respawns nor duplicates entities.
     */
    public static void refresh(ServerLevel level, BlockPos shelf) {
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, shelf);
        CompoundTag state = storage.machineStateOrNull(key);
        if (state == null) {
            return;
        }
        List<Entry> entries = entries(state);
        List<Display.ItemDisplay> alive = aliveParts(level, state);
        if (entries.isEmpty()) {
            for (Display.ItemDisplay display : alive) {
                display.discard();
            }
            if (state.contains(PARTS_KEY)) {
                state.remove(PARTS_KEY);
                storage.touchMachines();
            }
            return;
        }
        if (alive.size() == entries.size()) {
            // refresh in place: the rank behind each slot can only change when
            // the entry set does, but re-setting the stack is cheap insurance
            // against display-state drift across reloads
            for (int i = 0; i < entries.size(); i++) {
                alive.get(i).getSlot(0).set(book(entries.get(i).rank()));
            }
            return;
        }
        for (Display.ItemDisplay display : alive) {
            display.discard();
        }
        Direction facing = facing(level, shelf);
        List<String> uuids = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Display.ItemDisplay display = spawnBook(level, shelf, facing, i, entries.get(i).rank(), key);
            if (display != null) {
                uuids.add(display.getUUID().toString());
            }
        }
        state.putString(PARTS_KEY, String.join(",", uuids));
        storage.touchMachines();
    }

    /**
     * Break hook: discards every projection entity and clears the ledger part
     * key. Must run before machine state is wiped, exactly like
     * {@code Rigs.onBroken}. The {@code sutras} record itself is machine state
     * and dies with the shelf — the ledger is the shelf's memory, not a
     * player-owned archive.
     */
    public static void onBroken(ServerLevel level, BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineStateOrNull(key(level, pos));
        if (state == null || !state.contains(PARTS_KEY)) {
            return;
        }
        for (Display.ItemDisplay display : aliveParts(level, state)) {
            display.discard();
        }
        state.remove(PARTS_KEY);
    }

    /** One ledger entry: the rank its sutra records. */
    private record Entry(int rank) {}

    /** Newest entries first, capped at the shelf's six slots. */
    private static List<Entry> entries(CompoundTag state) {
        var sutras = state.getListOrEmpty("sutras");
        List<Entry> all = new ArrayList<>();
        for (Tag t : sutras) {
            t.asCompound().ifPresent(tag -> {
                int rank = tag.getIntOr("rank", 0);
                if (SlimefunItems.get("STILL_SUTRA_" + rank) != null) {
                    all.add(new Entry(rank));
                }
            });
        }
        List<Entry> out = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0 && out.size() < SLOT_CAP; i--) {
            out.add(all.get(i));
        }
        return out;
    }

    private static List<Display.ItemDisplay> aliveParts(ServerLevel level, CompoundTag state) {
        List<Display.ItemDisplay> out = new ArrayList<>();
        for (String uuid : partUuids(state)) {
            try {
                if (level.getEntity(UUID.fromString(uuid)) instanceof Display.ItemDisplay display) {
                    out.add(display);
                }
            } catch (IllegalArgumentException ignored) {
                // corrupt ledger state loses only the projection; the shelf data is authoritative
            }
        }
        return out;
    }

    private static List<String> partUuids(CompoundTag state) {
        List<String> out = new ArrayList<>();
        for (String uuid : state.getStringOr(PARTS_KEY, "").split(",")) {
            if (!uuid.isEmpty()) {
                out.add(uuid);
            }
        }
        return out;
    }

    private static ItemStack book(int rank) {
        return SlimefunItems.stack("STILL_SUTRA_" + rank, 1);
    }

    /** The shelf front's outward horizontal direction, south when unreadable. */
    private static Direction facing(ServerLevel level, BlockPos shelf) {
        var blockState = level.getBlockState(shelf);
        if (blockState.hasProperty(HorizontalDirectionalBlock.FACING)) {
            Direction facing = blockState.getValue(HorizontalDirectionalBlock.FACING);
            if (facing.getAxis().isHorizontal()) {
                return facing;
            }
        }
        return Direction.SOUTH;
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay spawnBook(ServerLevel level, BlockPos shelf, Direction facing,
            int slot, int rank, String key) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
                        Identifier.withDefaultNamespace("item_display"));
        if (type == null) {
            return null;
        }
        Display.ItemDisplay display = new Display.ItemDisplay(type, level);
        display.getSlot(0).set(book(rank));
        // the chiseled bookshelf slot grid: three columns over two rows,
        // floating a hair off the front face so the books read as shelved
        int column = slot % 3;
        int row = slot / 3;
        double side = (column - 1) * 0.27;
        double lift = row == 0 ? 0.18 : -0.22;
        Direction right = facing.getClockWise();
        double x = shelf.getX() + 0.5 + facing.getStepX() * 0.53 + right.getStepX() * side;
        double z = shelf.getZ() + 0.5 + facing.getStepZ() * 0.53 + right.getStepZ() * side;
        display.snapTo(x, shelf.getY() + 0.5 + lift, z);
        display.setYRot(facing.toYRot());
        display.setNoGravity(true);
        float scale = 0.22f;
        display.setTransformation(new com.mojang.math.Transformation(
                new org.joml.Vector3f(0, 0, 0), new org.joml.Quaternionf(),
                new org.joml.Vector3f(scale, scale, scale), new org.joml.Quaternionf()));
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        display.setViewRange(0.5f);
        display.addTag(TAG);
        display.addTag(TAG + "_at;" + key);
        level.addFreshEntity(display);
        return display;
    }

    // ---------------- chunk sweep ----------------


    /** True when tracked shelf state places a sutra shelf inside this chunk.
     *  This reads only machine-state keys, never world or chunk blocks, so it
     *  is safe inside the chunk-load callback. */
    private static boolean containsLedgerShelf(ServerLevel level,
            net.minecraft.world.level.chunk.ChunkAccess chunk) {
        String dim = level.dimension().identifier().toString();
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        for (String shelfKey : storage.keysWithId("STILL_SUTRA_SHELF")) {
            String[] parts = shelfKey.split(";");
            if (parts.length != 4 || !parts[0].equals(dim)) {
                continue;
            }
            try {
                if ((Integer.parseInt(parts[1]) >> 4) == chunkX
                        && (Integer.parseInt(parts[3]) >> 4) == chunkZ) {
                    return true;
                }
            } catch (NumberFormatException ignored) {
                // malformed machine keys are DataLint/data problems, not sweep blockers
            }
        }
        return false;
    }

    /** Drain deferred sweeps after their chunks are visible through the level. */
    private static void drainPendingSweeps(MinecraftServer server) {
        int budget = 8;
        while (budget-- > 0) {
            PendingSweep pending = PENDING_SWEEPS.poll();
            if (pending == null) {
                return;
            }
            ServerLevel level = null;
            for (ServerLevel candidate : server.getAllLevels()) {
                if (candidate.dimension().identifier().toString().equals(pending.dimension())) {
                    level = candidate;
                    break;
                }
            }
            if (level == null) {
                continue;
            }
            sweepChunk(level, pending.chunk());
        }
    }

    /**
     * Deferred chunk sweep: discard orphan ledger entities whose shelf is gone
     * or whose uuid is no longer recorded, and refresh shelves in the chunk
     * whose projection did not survive an unload cycle.
     */
    private static void sweepChunk(ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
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
            BlockPos owner = parseKey(ownerKey);
            boolean orphan = owner == null
                    || !"STILL_SUTRA_SHELF".equals(SlimefunBlocks.idAt(level, owner));
            if (!orphan) {
                CompoundTag state = storage.machineStateOrNull(ownerKey);
                orphan = state == null
                        || !partUuids(state).contains(display.getUUID().toString());
            }
            if (orphan) {
                display.discard();
            }
        }
        for (String shelfKey : storage.keysWithId("STILL_SUTRA_SHELF")) {
            String[] parts = shelfKey.split(";");
            if (parts.length != 4 || !parts[0].equals(level.dimension().identifier().toString())) {
                continue;
            }
            int x;
            int z;
            try {
                x = Integer.parseInt(parts[1]);
                z = Integer.parseInt(parts[3]);
            } catch (NumberFormatException e) {
                continue;
            }
            if ((x >> 4) != chunkX || (z >> 4) != chunkZ) {
                continue;
            }
            CompoundTag state = storage.machineStateOrNull(shelfKey);
            if (state == null || state.getListOrEmpty("sutras").isEmpty()) {
                continue;
            }
            refresh(level, new BlockPos(x, Integer.parseInt(parts[2]), z));
        }
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier().toString() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static BlockPos parseKey(String key) {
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
}
