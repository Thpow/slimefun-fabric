package com.slimefun.fabric;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * dim;x;y;z -> slimefun id, captured at playerWillDestroy (before the fabric
 * AFTER-break cleanup wipes registration) and consumed by the drop mixin.
 */
public final class BreakDropCapture {
    private static final Map<String, String> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, CompoundTag> STATES = new ConcurrentHashMap<>();

    private BreakDropCapture() {}

    public static void capture(Level level, BlockPos pos, String id) {
        // entries are consumed by the drop mixin on the same break; creative
        // breaks and aborted breaks never consume — bound the map so those
        // stale crumbs cannot accumulate.
        if (PENDING.size() > 512) {
            PENDING.clear();
        }
        PENDING.put(key(level, pos), id);
    }

    /** Returns the captured id (consuming it) or null. */
    public static String consume(Level level, BlockPos pos) {
        return PENDING.remove(key(level, pos));
    }

    /** Snapshot the block's machine state at capture time (storage contents must
     *  survive onto the dropped item; the AFTER-break handler clears state before
     *  vanilla drops run). */
    public static void captureState(Level level, BlockPos pos, CompoundTag state) {
        if (STATES.size() > 512) {
            STATES.clear();
        }
        STATES.put(key(level, pos), state.copy());
    }

    public static CompoundTag consumeState(Level level, BlockPos pos) {
        return STATES.remove(key(level, pos));
    }

    private static String key(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
