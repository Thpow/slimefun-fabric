package com.slimefun.fabric;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Upstream BlockUtils state map: tracks player-placed blocks so breaking
 *  them does not fire Tinker's block-break traits or grant experience. */
public final class TinkerPlacedBlocks {

    private static final Set<String> PLACED = new HashSet<>();

    private TinkerPlacedBlocks() {}

    public static boolean isPlaced(Level level, BlockPos pos) {
        return PLACED.contains(key(level, pos));
    }

    public static void unmark(Level level, BlockPos pos) {
        PLACED.remove(key(level, pos));
    }

    public static void mark(Level level, BlockPos pos) {
        PLACED.add(key(level, pos));
    }

    private static String key(Level level, BlockPos pos) {
        return level.dimension().identifier() + ":" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }
}
