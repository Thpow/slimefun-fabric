package com.slimefun.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** AlienWorld populators. Work only in the generating chunk, never load neighbours. */
public final class GalactifunWorld {
    private GalactifunWorld() {}

    public static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
                GalactifunWorld::tickPendingRelics);
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            var dim = level.dimension().identifier();
            if (!hasSatellitePopulator(dim)) return;
            var pos = chunk.getPos();
            Random rng = new Random(level.getSeed() ^ pos.getMinBlockX() * 341873128712L
                    ^ pos.getMinBlockZ() * 132897987541L ^ dim.hashCode());
            if (dim.getPath().equals("mars")) mars(chunk, rng);
            if (!SlimefunItems.disabledFor(level.getServer(), "GF_FALLEN_SATELLITE_RELIC") && satelliteRoll(rng)) {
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

    static boolean hasSatellitePopulator(net.minecraft.resources.Identifier dim) {
        return dim.getNamespace().equals("slimefun") && GalactifunSpace.planetById(dim.getPath()) != null
                && !dim.getPath().equals("earth") && !dim.getPath().equals("earth_orbit");
    }

    static boolean satelliteRoll(Random rng) {
        return rng.nextDouble() < .005;
    }

    static void enceladus(int chunkX, int chunkZ, Random rng, BiConsumer<BlockPos, BlockState> place) {
        if (rng.nextDouble() >= .03) return;
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        if (rng.nextDouble() < .75) {
            pasteCryovolcano(new BlockPos(x0 + 4, 61, z0 + 4), place);
        } else {
            int y = 5 + rng.nextInt(40), radius = 3 + rng.nextInt(4);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (y + dy > 0 && GalactifunTerrain.inSphere(dx, dy, dz, radius)) {
                            place.accept(new BlockPos(x0 + 8 + dx, y + dy, z0 + 8 + dz), Blocks.WATER.defaultBlockState());
                        }
                    }
                }
            }
        }
    }

    static void pasteCryovolcano(BlockPos origin, BiConsumer<BlockPos, BlockState> place) {
        for (int i = 0; i < Cryovolcano.BLOCKS.size(); i++) {
            Block block = Cryovolcano.BLOCKS.get(i);
            if (block != Blocks.AIR) place.accept(origin.offset(i % 7, i / 7 % 3, i / 21), block.defaultBlockState());
        }
    }

    private static final class Cryovolcano {
        private static final List<Block> BLOCKS = load();

        private static List<Block> load() {
            try (var stream = GalactifunWorld.class.getResourceAsStream("/slimefun/cryovolcano.gs")) {
                if (stream == null) throw new IllegalStateException("Missing cryovolcano.gs");
                String[] cells = new String(stream.readAllBytes(), StandardCharsets.UTF_8).strip().split(";", -1);
                if (cells.length != 148 || !cells[0].equals("DEFAULT,6,2,6")) {
                    throw new IllegalStateException("Invalid cryovolcano dimensions");
                }
                List<Block> blocks = new ArrayList<>(147);
                for (int i = 1; i < cells.length; i++) {
                    blocks.add(switch (cells[i]) {
                        case "" -> Blocks.AIR;
                        case "ICE" -> Blocks.ICE;
                        case "BLUE_ICE" -> Blocks.BLUE_ICE;
                        case "WATER" -> Blocks.WATER;
                        default -> throw new IllegalStateException("Invalid cryovolcano block: " + cells[i]);
                    });
                }
                return List.copyOf(blocks);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read cryovolcano.gs", e);
            }
        }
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

    private record PendingRelic(String dim, BlockPos pos, Block block, String id) {}
    private static final java.util.List<PendingRelic> PENDING_RELICS = new java.util.ArrayList<>();

    private static void relic(ServerLevel level, LevelChunk chunk, BlockPos p, Block block, String id) {
        // structure pieces can extend past the generating chunk's borders.
        // Reading/writing neighbour positions through the level during chunk
        // generation deadlocks the main thread (watchdog kill), so in-chunk
        // pieces write directly into the generating chunk and border-crossing
        // pieces are deferred to the next server tick, when chunk loads are safe.
        if (chunk.getPos().x() == p.getX() >> 4 && chunk.getPos().z() == p.getZ() >> 4) {
            if (chunk.getBlockState(p).isAir()) {
                chunk.setBlockState(p, block.defaultBlockState(), 0);
                SlimefunStorage.get(level.getServer()).putBlock(level.dimension().identifier().toString(), p.getX(), p.getY(), p.getZ(), id);
            }
        } else {
            PENDING_RELICS.add(new PendingRelic(level.dimension().identifier().toString(), p.immutable(), block, id));
        }
    }

    /** Processes relic pieces that fell outside their generating chunk. Called
     *  from the server tick hook so chunk access never happens mid-generation. */
    public static void tickPendingRelics(net.minecraft.server.MinecraftServer server) {
        if (PENDING_RELICS.isEmpty()) {
            return;
        }
        for (PendingRelic pending : new java.util.ArrayList<>(PENDING_RELICS)) {
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(pending.dim())));
            if (level == null) {
                PENDING_RELICS.remove(pending);
                continue;
            }
            if (level.isLoaded(pending.pos())) {
                if (level.getBlockState(pending.pos()).isAir()) {
                    level.setBlockAndUpdate(pending.pos(), pending.block().defaultBlockState());
                    SlimefunStorage.get(server).putBlock(pending.dim(), pending.pos().getX(),
                            pending.pos().getY(), pending.pos().getZ(), pending.id());
                }
                PENDING_RELICS.remove(pending);
            }
        }
    }
}
