package com.slimefun.fabric;

import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Applies upstream chunk force-loading to tracked placed Chunk Loaders. */
public final class FoxyChunkForceLoader implements ModInitializer {
    private static final String ID = "CHUNK_LOADER";

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) reconcile(server);
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel && ID.equals(SlimefunBlocks.idAt(level, pos))) {
                // The AFTER callback may run after SlimefunBlocks clears its entry.
                return true;
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)) return;
            SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
            if (storage != null && storage.blockId(serverLevel.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ())
                    .equals(ID)) {
                storage.removeBlock(serverLevel.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
            }
            if (!hasLoaderInChunk(serverLevel, pos, storage.blockMap()))
                serverLevel.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
        });
    }

    /** Called once after initialization and periodically so late block tracking is covered. */
    public static void reconcile(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
            if (storage == null) return;
            for (Map.Entry<String, String> entry : storage.blockMap().entrySet()) {
            if (!ID.equals(entry.getValue())) continue;
            String[] p = entry.getKey().split(";");
            if (p.length < 4) continue;
            for (ServerLevel level : server.getAllLevels()) {
                if (!level.dimension().identifier().toString().equals(p[0])) continue;
                try {
                    int x = Integer.parseInt(p[1]);
                    int z = Integer.parseInt(p[3]);
                    if (x >= 0 && z >= 0 && x < Integer.MAX_VALUE / 16 && z < Integer.MAX_VALUE / 16) {
                        level.setChunkForced(x >> 4, z >> 4, true);
                    }
                } catch (NumberFormatException ignored) { }
                break;
            }
        }
    }

    private static boolean hasLoaderInChunk(ServerLevel level, BlockPos pos, Map<String, String> blocks) {
        String dim = level.dimension().identifier().toString();
        for (Map.Entry<String, String> e : blocks.entrySet()) {
            if (!ID.equals(e.getValue())) continue;
            String[] p = e.getKey().split(";");
            if (p.length != 4 || !dim.equals(p[0])) continue;
            try {
                if ((Integer.parseInt(p[1]) >> 4) == (pos.getX() >> 4)
                        && (Integer.parseInt(p[3]) >> 4) == (pos.getZ() >> 4)) return true;
            } catch (NumberFormatException ignored) { }
        }
        return false;
    }
}
