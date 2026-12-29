package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Upstream Slimefun4 machine tickers are chunk-bound: a machine in an unloaded
 * chunk does not tick. Machine-position tick loops must skip positions failing
 * this gate — posKey format "dim;x;y;z".
 */
public final class ChunkGate {

    private ChunkGate() { }

    /** {@link #packedPos} result for malformed keys. */
    public static final long INVALID_POS = Long.MIN_VALUE;

    /** Parses "dim;x;y;z" into a packed {@link BlockPos} long. indexOf-based
     *  parsing — no String[] and no substring for the dim — because tick loops
     *  call this per tracked key per slimefun tick. Extra trailing segments are
     *  ignored exactly like the former split("-", unlimited) readers did. */
    public static long packedPos(String posKey) {
        int s0 = posKey.indexOf(';');
        int s1 = s0 < 0 ? -1 : posKey.indexOf(';', s0 + 1);
        int s2 = s1 < 0 ? -1 : posKey.indexOf(';', s1 + 1);
        if (s0 < 0 || s1 < 0 || s2 < 0) {
            return INVALID_POS;
        }
        int s3 = posKey.indexOf(';', s2 + 1);
        try {
            return BlockPos.asLong(
                    Integer.parseInt(posKey.substring(s0 + 1, s1)),
                    Integer.parseInt(posKey.substring(s1 + 1, s2)),
                    Integer.parseInt(s3 < 0 ? posKey.substring(s2 + 1)
                            : posKey.substring(s2 + 1, s3)));
        } catch (NumberFormatException e) {
            return INVALID_POS;
        }
    }

    /** True when posKey has exactly four "dim;x;y;z" segments (the strict shape
     *  the former split-based readers required when they checked length == 4). */
    public static boolean hasExactShape(String posKey) {
        int s0 = posKey.indexOf(';');
        int s1 = s0 < 0 ? -1 : posKey.indexOf(';', s0 + 1);
        int s2 = s1 < 0 ? -1 : posKey.indexOf(';', s1 + 1);
        return s0 >= 0 && s2 >= 0 && posKey.indexOf(';', s2 + 1) < 0;
    }

    /** Dimension segment of a pos key (the whole key when no ';' is present). */
    public static String dimensionOf(String posKey) {
        int sep = posKey.indexOf(';');
        return sep < 0 ? posKey : posKey.substring(0, sep);
    }

    // Per-server-tick memo for levelFor: dim strings repeat heavily inside a
    // single tick pass and the hit path is a prefix check, so no substring or
    // Identifier is allocated. The memo is keyed by server + tick count so a
    // stale level can never survive a tick boundary.
    private static MinecraftServer memoServer;
    private static long memoTick = -1;
    private static String memoDim;
    private static ServerLevel memoLevel;

    /** Resolves the level a pos key lives in; {@link Identifier#parse}
     *  exceptions propagate to the caller, same as the inlined lookups did. */
    public static ServerLevel levelFor(MinecraftServer server, String posKey) {
        if (server != memoServer || server.getTickCount() != memoTick) {
            memoServer = server;
            memoTick = server.getTickCount();
            memoDim = null;
            memoLevel = null;
        }
        if (memoDim != null && posKey.startsWith(memoDim + ";")) {
            return memoLevel;
        }
        String dim = dimensionOf(posKey);
        ServerLevel level = server.getLevel(ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                Identifier.parse(dim)));
        memoDim = dim;
        memoLevel = level;
        return level;
    }

    public static boolean isLoaded(MinecraftServer server, String posKey) {
        long packed = packedPos(posKey);
        if (packed == INVALID_POS) {
            return false;
        }
        for (ServerLevel level : server.getAllLevels()) {
            // prefix compare avoids extracting the dim segment for every level
            if (posKey.startsWith(level.dimension().identifier().toString() + ";")) {
                return level.isLoaded(BlockPos.of(packed));
            }
        }
        return false;
    }
}
