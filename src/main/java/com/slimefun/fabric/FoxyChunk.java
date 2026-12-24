package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.level.ServerLevel;

/**
 * FoxyMachines Chunk Loader: force-loads the chunk when placed, tracks per-player
 * count, and un-force-loads / clears block info on break.
 */
public final class FoxyChunk implements ModInitializer {

    private static final String CHUNK_LOADER_ID = "CHUNK_LOADER";

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
                return;
            }
            String sfId = SlimefunBlocks.idAt(serverLevel, pos);
            if (CHUNK_LOADER_ID.equals(sfId)) {
                serverLevel.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
                SlimefunStorage.get(serverLevel.getServer()).removeBlock(
                        serverLevel.dimension().identifier().toString(),
                        pos.getX(), pos.getY(), pos.getZ());
            }
        });
    }
}
