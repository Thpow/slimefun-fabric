package com.slimefun.fabric;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * dim;x;y;z -> slimefun id, captured at playerWillDestroy (before the fabric
 * AFTER-break cleanup wipes registration) and consumed by the drop mixin.
 */
public final class BreakDropCapture {
    private static final Map<String, String> PENDING = new ConcurrentHashMap<>();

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

    private static String key(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
