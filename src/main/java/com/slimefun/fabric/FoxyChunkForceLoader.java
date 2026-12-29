package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Applies upstream chunk force-loading to tracked placed Chunk Loaders. */
public final class FoxyChunkForceLoader implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) reconcile(server);
        });
    }

    static void onLoaderBroken(ServerLevel level, BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if (!hasLoaderInChunk(level, pos, storage)) {
            level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
        }
    }

    /** Called once after initialization and periodically so late block tracking is covered. */
    public static void reconcile(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        if (storage == null || !Addons.isEnabled("foxymachines")) return;
        for (String key : storage.keysWithId(FoxyChunk.CHUNK_LOADER_ID)) {
            String[] p = key.split(";");
            if (p.length < 4) continue;
            for (ServerLevel level : server.getAllLevels()) {
                if (!level.dimension().identifier().toString().equals(p[0])) continue;
                try {
                    int x = Integer.parseInt(p[1]);
                    int y = Integer.parseInt(p[2]);
                    int z = Integer.parseInt(p[3]);
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.isLoaded(pos) && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.BEACON)) {
                        FoxyChunk.onPlaced(level, pos);
                    }
                } catch (NumberFormatException ignored) { }
                break;
            }
        }
    }

    private static boolean hasLoaderInChunk(ServerLevel level, BlockPos pos, SlimefunStorage storage) {
        String dim = level.dimension().identifier().toString();
        for (String key : storage.keysWithId(FoxyChunk.CHUNK_LOADER_ID)) {
            String[] p = key.split(";");
            if (p.length != 4 || !dim.equals(p[0])) continue;
            try {
                int x = Integer.parseInt(p[1]);
                int z = Integer.parseInt(p[3]);
                if ((x >> 4) == (pos.getX() >> 4) && (z >> 4) == (pos.getZ() >> 4)
                        && (x != pos.getX() || z != pos.getZ() || Integer.parseInt(p[2]) != pos.getY())) return true;
            } catch (NumberFormatException ignored) { }
        }
        return false;
    }
}
