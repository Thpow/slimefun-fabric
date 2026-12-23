package com.slimefun.fabric;

import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * LuckyBlocks' chunk-population surface spawns. Upstream rolls the configured
 * chance once per newly populated chunk, picks a random column, and replaces
 * the non-solid surface position when it sits on solid ground. The upstream
 * default configuration is fixed here: chance 2%, with the nether and end
 * blacklisted.
 */
public final class LuckyBlocksMechanics implements ModInitializer {

    private static final String LUCKY_BLOCK = "LUCKY_BLOCK";
    private static final int CHANCE_PERCENT = 2;

    @Override
    public void onInitialize() {
        ServerChunkEvents.CHUNK_GENERATE.register(LuckyBlocksMechanics::onChunkGenerate);
    }

    private static void onChunkGenerate(ServerLevel level, LevelChunk chunk) {
        if (level.dimension().equals(Level.NETHER) || level.dimension().equals(Level.END)) {
            return;
        }
        if (ThreadLocalRandom.current().nextInt(100) < CHANCE_PERCENT) {
            spawnInRandomColumn(level, chunk);
        }
    }

    static void spawnInRandomColumn(ServerLevel level, LevelChunk chunk) {
        var random = ThreadLocalRandom.current();
        int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
        int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        spawnIfSuitable(level, new BlockPos(x, y, z));
    }

    static boolean spawnIfSuitable(ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).isSolid() || !level.getBlockState(pos.below()).isSolid()) {
            return false;
        }
        spawnLuckyBlock(level, pos);
        return true;
    }

    private static void spawnLuckyBlock(ServerLevel level, BlockPos pos) {
        // The upstream skull rotation is one of the eight cardinal/intercardinal
        // directions; ROTATION_16 uses even values for those directions.
        int rotation = ThreadLocalRandom.current().nextInt(8) * 2;
        var state = Blocks.PLAYER_HEAD.defaultBlockState()
                .setValue(BlockStateProperties.ROTATION_16, rotation);
        level.setBlock(pos, state, 3);
        if (level.getBlockEntity(pos) instanceof SkullBlockEntity skull) {
            skull.applyComponentsFromItemStack(SlimefunItems.stack(LUCKY_BLOCK));
            skull.setChanged();
        }
        String dim = level.dimension().identifier().toString();
        SlimefunStorage.get(level.getServer()).putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), LUCKY_BLOCK);
    }
}
