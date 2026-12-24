package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/**
 * FoxyMachines Chunk Loader: force-loads the chunk when placed, tracks per-player
 * count, and un-force-loads / clears block info on break.
 */
public final class FoxyChunk implements ModInitializer {

    static final String CHUNK_LOADER_ID = "CHUNK_LOADER";

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                level instanceof ServerLevel && Addons.isEnabled("foxymachines")
                        && !player.isSpectator() && !player.isShiftKeyDown()
                        && CHUNK_LOADER_ID.equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))
                        ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
                return;
            }
            String sfId = SlimefunBlocks.idAt(serverLevel, pos);
            if (CHUNK_LOADER_ID.equals(sfId)) {
                FoxyChunkForceLoader.onLoaderBroken(serverLevel, pos);
                serverLevel.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
            }
        });
    }

    public static boolean canPlace(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (SlimefunItems.disabledFor(level.getServer(), CHUNK_LOADER_ID)
                || !Researches.isUnlocked(player, CHUNK_LOADER_ID)) return false;
        if (level.getChunkSource().getForceLoadedChunks().contains(ChunkPos.pack(pos))) {
            player.sendSystemMessage(Component.literal("This chunk is already loaded!"));
            return false;
        }
        var storage = SlimefunStorage.get(level.getServer());
        String owner = player.getUUID().toString();
        long count = storage.keysWithId(CHUNK_LOADER_ID).stream()
                .map(key -> key.split(";"))
                .filter(p -> owner.equals(storage.blockOwner(p[0], Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]), Integer.parseInt(p[3]))))
                .count() + 1;
        if (count > 8 && !player.createCommandSourceStack().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            player.sendSystemMessage(Component.literal("Maximum amount of chunk loaders already placed: 8"));
            return false;
        }
        int complexity = com.slimefun.fabric.gps.Gps.complexity(storage, player.getUUID());
        long required = 7500 * count;
        if (complexity < required) {
            player.sendSystemMessage(Component.literal("You have " + complexity + "/" + required
                    + " GPS Network Complexity required to place another Chunk Loader."));
            return false;
        }
        return true;
    }

    public static void onPlaced(ServerLevel level, BlockPos pos) {
        level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
    }
}
