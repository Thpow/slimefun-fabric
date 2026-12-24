package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Upstream Slimefun4 machine tickers are chunk-bound: a machine in an unloaded
 * chunk does not tick. Machine-position tick loops must skip positions failing
 * this gate — posKey format "dim;x;y;z".
 */
public final class ChunkGate {

    private ChunkGate() { }

    public static boolean isLoaded(MinecraftServer server, String posKey) {
        try {
            int sep = posKey.indexOf(';');
            String dim = posKey.substring(0, sep);
            String[] p = posKey.substring(sep + 1).split(";");
            BlockPos pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            for (ServerLevel level : server.getAllLevels()) {
                if (level.dimension().identifier().toString().equals(dim)) {
                    return level.isLoaded(pos);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }
}
