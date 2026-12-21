package com.slimefun.fabric;

import java.util.Random;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** AlienWorld populators. Work only in the generating chunk, never load neighbours. */
public final class GalactifunWorld {
    private GalactifunWorld() {}

    public static void register() {
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            var dim = level.dimension().identifier();
            if (!dim.getNamespace().equals("slimefun") || GalactifunSpace.planetById(dim.getPath()) == null
                    || dim.getPath().equals("earth") || SlimefunItems.disabledFor(level.getServer(), "GF_FALLEN_SATELLITE_RELIC")) return;
            var pos = chunk.getPos();
            Random rng = new Random(level.getSeed() ^ pos.getMinBlockX() * 341873128712L
                    ^ pos.getMinBlockZ() * 132897987541L ^ dim.hashCode());
            if (dim.getPath().equals("mars")) mars(chunk, rng);
            if (rng.nextDouble() < 0.005) {
                boolean east = rng.nextBoolean();
                int x = pos.getMinBlockX() + rng.nextInt(16);
                int z = pos.getMinBlockZ() + rng.nextInt(16);
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1;
                if (y > level.getMinY() && y <= level.getMaxY()) {
                    satellite(level, chunk, new BlockPos(x, y, z), east, rng.nextBoolean(), rng.nextBoolean());
                }
            }
        });
    }

    // Mars#getPopulators: first air from y=0, then a horizontal packed ice square.
    static void mars(LevelChunk chunk, Random rng) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        if (rng.nextInt(100) == 0) {
            int x = x0 + rng.nextInt(16), z = z0 + rng.nextInt(16);
            for (int y = 0; y <= chunk.getMaxY(); y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (chunk.getBlockState(p).isAir()) {
                    chunk.setBlockState(p, Blocks.ANCIENT_DEBRIS.defaultBlockState());
                    break;
                }
            }
        }
        if (rng.nextDouble() >= 0.5) return;
        int x = rng.nextInt(16), z = rng.nextInt(16), y = 1 + rng.nextInt(30), r = 1 + rng.nextInt(4);
        for (int i = Math.max(0, x - r); i <= Math.min(15, x + r); i++) {
            for (int j = Math.max(0, z - r); j <= Math.min(15, z + r); j++) {
                chunk.setBlockState(new BlockPos(x0 + i, y, z0 + j), Blocks.PACKED_ICE.defaultBlockState());
            }
        }
    }

    static void satellite(ServerLevel level, LevelChunk chunk, BlockPos center, boolean east, boolean first, boolean second) {
        relic(level, chunk, center, Blocks.CHISELED_QUARTZ_BLOCK, "GF_FALLEN_SATELLITE_RELIC");
        BlockPos wing = east ? center.east() : center.south();
        if (first || second) relic(level, chunk, wing, Blocks.DAYLIGHT_DETECTOR, "GF_BROKEN_SOLAR_PANEL_RELIC");
        if (first && second) relic(level, chunk, east ? center.west() : center.north(),
                Blocks.DAYLIGHT_DETECTOR, "GF_BROKEN_SOLAR_PANEL_RELIC");
    }

    private static void relic(ServerLevel level, LevelChunk chunk, BlockPos p, Block block, String id) {
        // structure pieces can extend past the generating chunk's borders; place
        // through the level so neighbouring chunks are written correctly (the
        // previous chunk-containment check silently dropped border-crossing parts)
        if (!level.getBlockState(p).isAir()) {
            return;
        }
        level.setBlockAndUpdate(p, block.defaultBlockState());
        SlimefunStorage.get(level.getServer()).putBlock(level.dimension().identifier().toString(), p.getX(), p.getY(), p.getZ(), id);
    }
}
