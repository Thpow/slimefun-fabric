package com.slimefun.fabric;

import java.util.Random;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Galactifun planetary world refinements. The dimensions themselves use the
 * integrator's patched-overworld noise; this class reproduces the upstream
 * material passes and {@code BlockPopulator} mechanics after vanilla chunk
 * generation. All writes are constrained to the generating chunk because the
 * Fabric chunk event is not a Bukkit {@code LimitedRegion} and must never load
 * neighbouring chunks.
 */
public final class GalactifunWorld {
    private static final Block[] ASTEROID = {Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE};
    private static final Block[] COMET = {Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE};

    /** Upstream cryovolcano.gs: DEFAULT,6,2,6 followed by x/y/z semicolon entries. */
    private static final String CRYOVOLCANO =
            "DEFAULT,6,2,6;;;;ICE;;;;;;;;;;;;;;;;;;;;ICE;BLUE_ICE;BLUE_ICE;;BLUE_ICE;;;;;;;;;;;;;;;;"
                    + "BLUE_ICE;ICE;BLUE_ICE;BLUE_ICE;ICE;;;;ICE;ICE;BLUE_ICE;;;;;;ICE;;;;ICE;ICE;BLUE_ICE;"
                    + "BLUE_ICE;BLUE_ICE;BLUE_ICE;BLUE_ICE;;BLUE_ICE;BLUE_ICE;BLUE_ICE;BLUE_ICE;BLUE_ICE;;;;"
                    + "ICE;WATER;BLUE_ICE;;;;ICE;ICE;BLUE_ICE;BLUE_ICE;ICE;;;;BLUE_ICE;ICE;ICE;;;;;;ICE;;;;;;"
                    + "BLUE_ICE;BLUE_ICE;BLUE_ICE;;;;;;ICE;;;;;;;;;;;;;ICE;;;BLUE_ICE;;;;;;;;;;;;;;;";

    private record PendingRelic(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
            BlockPos pos, Block block, String id, boolean writtenDuringGeneration) {}
    private record PendingFungus(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
            BlockPos pos, boolean warped, long randomSeed) {}
    private record PendingFluid(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
            BlockPos pos) {}
    // CHUNK_GENERATE runs on a worldgen worker thread, so deferred work must use a
    // thread-safe queue rather than ArrayList or direct SlimefunStorage mutation.
    private static final java.util.Queue<PendingRelic> PENDING_RELICS = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static final java.util.Queue<PendingFungus> PENDING_FUNGUS = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static final java.util.Queue<PendingFluid> PENDING_FLUIDS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    private GalactifunWorld() {}

    /** Integrator hook: chunk refinement plus alien-world block-mapping player breaks. */
    public static void register() {
        ServerChunkEvents.CHUNK_GENERATE.register(GalactifunWorld::populate);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                .register(GalactifunWorld::tickPendingRelics);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
                    || SlimefunBlocks.idAt(level, pos) != null) {
                return true;
            }
            String mapped = mappedDropId(level, state);
            if (mapped == null || SlimefunItems.disabledFor(serverLevel.getServer(), mapped)) {
                return true;
            }
            // Upstream WorldManager#onBreak: `!removePlacedBlock(b)` — player-placed
            // blocks drop their normal vanilla loot instead of the mapped slimefun item.
            if (TinkerPlacedBlocks.isPlaced(level, pos)) {
                TinkerPlacedBlocks.unmark(level, pos);
                return true;
            }
            breakMappedBlock(serverPlayer, serverLevel, pos, state, blockEntity, mapped);
            return false;
        });
    }

    private static void populate(ServerLevel level, LevelChunk chunk) {
        var dim = level.dimension().identifier();
        if (!dim.getNamespace().equals("slimefun") || GalactifunSpace.planetById(dim.getPath()) == null) {
            return;
        }
        String planet = dim.getPath();
        var pos = chunk.getPos();
        Random rng = chunkRandom(level, pos.x(), pos.z(), 0);
        long seed = level.getSeed();

        if (planet.equals("earth_orbit")) {
            // EarthOrbit#generateChunk is a no-op and its replacement generator has no bedrock pass.
            clearToVoid(level, chunk);
            earthOrbit(chunk, chunkRandom(level, pos.x(), pos.z(), 1));
            return;
        }

        switch (planet) {
            case "the_moon" -> refineSimpleWorld(level, chunk, seed, 2, Blocks.END_STONE, Blocks.CONCRETE_POWDER.lightGray(), 1);
            case "mars" -> refineSimpleWorld(level, chunk, seed, 4, Blocks.RED_SANDSTONE, Blocks.RED_SAND, 2);
            case "venus" -> refineSimpleWorld(level, chunk, seed, 0, Blocks.DYED_TERRACOTTA.black(), null, 3);
            case "io" -> refineSimpleWorld(level, chunk, seed, 0, Blocks.NETHERRACK, null, 4);
            case "titan" -> refineTitan(level, chunk, seed);
            case "europa" -> flattenIceWorld(level, chunk, Blocks.ICE);
            case "enceladus" -> flattenIceWorld(level, chunk, Blocks.BLUE_ICE);
            default -> { }
        }

        switch (planet) {
            case "mars" -> mars(chunk, rng);
            case "venus" -> {
                volcano(level, chunk, 117);
                lake(level, chunk, 75, Blocks.LAVA);
            }
            case "io" -> {
                volcano(level, chunk, 115);
                lake(level, chunk, 75, Blocks.LAVA);
            }
            case "titan" -> {
                titanTrees(level, chunk, chunkRandom(level, pos.x(), pos.z(), 2), seed);
                laseriteOre(chunk, chunkRandom(level, pos.x(), pos.z(), 3));
                lake(level, chunk, 58, Blocks.WATER);
            }
            case "enceladus" -> cryovolcanoOrWaterPocket(chunk, chunkRandom(level, pos.x(), pos.z(), 4));
            default -> { }
        }

        // AlienWorld#getDefaultPopulators adds this after planet-specific populators.
        // EarthOrbit replaces the whole generator upstream, so it is intentionally excluded above.
        if (rng.nextDouble() * 100 < 0.5) {
            boolean east = rng.nextBoolean();
            int x = pos.getMinBlockX() + rng.nextInt(16);
            int z = pos.getMinBlockZ() + rng.nextInt(16);
            int y = highestSolidY(level, chunk, x & 15, z & 15) + 1;
            if (y > level.getMinY() && y <= level.getMaxY()) {
                satellite(level, chunk, new BlockPos(x, y, z), east, rng.nextBoolean(), rng.nextBoolean());
            }
        }
    }

    private static Random chunkRandom(ServerLevel level, int chunkX, int chunkZ, long salt) {
        return new Random(level.getSeed() ^ chunkX * 341873128712L ^ chunkZ * 132897987541L ^ salt);
    }

    // ---------- upstream surface material passes ----------

    /**
     * Shared SimpleAlienWorld material pass. {@code kind}: 1 moon, 2 mars,
     * 3 venus, 4 io. The patched overworld heightmap supplies the shape; the
     * material probabilities and layer bounds are upstream-verbatim.
     */
    private static void refineSimpleWorld(ServerLevel level, LevelChunk chunk, long seed, int topDepth,
            Block base, Block top, int kind) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                refineSimpleColumn(level, chunk, x, z, seed, topDepth, base, top, kind);
            }
        }
    }

    static void refineSimpleColumn(ServerLevel level, LevelChunk chunk, int x, int z, long seed,
            int topDepth, Block base, Block top, int kind) {
        preparePlanetColumn(level, chunk, x, z);
        int surface = highestSolidY(level, chunk, x, z);
        int interiorEnd = surface - topDepth;
        int wx = chunk.getPos().getMinBlockX() + x;
        int wz = chunk.getPos().getMinBlockZ() + z;
        for (int y = Math.max(1, surface - topDepth + 1); y <= surface; y++) {
            if (top != null) set(chunk, wx, y, wz, top);
        }
        for (int y = 1; y <= interiorEnd; y++) {
            BlockPos pos = new BlockPos(wx, y, wz);
            if (!chunk.getBlockState(pos).is(base)) continue;
            double unit = unitHash(seed, wx, y, wz, kind * 913L);
            Block replacement = switch (kind) {
                case 1 -> unit < 0.02 ? Blocks.GOLD_ORE : Blocks.ANDESITE;
                case 2 -> unit <= 0.1 && y <= 15 ? Blocks.IRON_ORE : Blocks.TERRACOTTA;
                case 3 -> venusMaterial(y);
                case 4 -> y > 75 ? Blocks.BLACKSTONE : Blocks.DYED_TERRACOTTA.yellow();
                default -> base;
            };
            set(chunk, wx, y, wz, replacement);
        }
    }

    private static Block venusMaterial(int y) {
        if (y > 75) return Blocks.BLACKSTONE;
        if (y == 9) return Blocks.DYED_TERRACOTTA.yellow();
        return Blocks.BASALT;
    }

    /** Titan's stone/coal interior, noise-selected surface, and carbon spikes. */
    private static void refineTitan(ServerLevel level, LevelChunk chunk, long seed) {
        SimplexNoise heat = new SimplexNoise(RandomSource.create(seed));
        SimplexNoise humidity = new SimplexNoise(RandomSource.create(new Random(seed).nextLong()));
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                preparePlanetColumn(level, chunk, x, z);
                int surface = highestSolidY(level, chunk, x, z);
                int wx = chunk.getPos().getMinBlockX() + x;
                int wz = chunk.getPos().getMinBlockZ() + z;
                for (int y = 1; y < surface; y++) {
                    BlockPos pos = new BlockPos(wx, y, wz);
                    if (chunk.getBlockState(pos).is(Blocks.SANDSTONE)) {
                        set(chunk, wx, y, wz, unitHash(seed, wx, y, wz, 977) < 0.5 ? Blocks.STONE : Blocks.COAL_ORE);
                    }
                }
                TitanBiome biome = titanBiome(heat, humidity, wx, wz);
                Block material = surface < 57 ? Blocks.BLUE_ICE : switch (biome) {
                    case FOREST -> unitHash(seed, wx, surface, wz, 978) < 0.5 ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM;
                    case FROZEN_FOREST -> Blocks.WARPED_NYLIUM;
                    case WASTELAND -> Blocks.SAND;
                    case DRY_ICE_FLATS -> Blocks.PACKED_ICE;
                    case CARBON_FOREST, FROZEN_CARBON_FOREST -> Blocks.COAL_BLOCK;
                };
                set(chunk, wx, surface, wz, material);

                if (surface > 56 && unitHash(seed, wx, surface, wz, 979) < 0.1) {
                    int extra = (int) (unitHash(seed, wx, surface, wz, 980) * 4);
                    for (int y = surface + extra; y > surface; y--) {
                        if (biome == TitanBiome.CARBON_FOREST) {
                            set(chunk, wx, y, wz, Blocks.COAL_BLOCK);
                        } else if (biome == TitanBiome.FROZEN_CARBON_FOREST) {
                            set(chunk, wx, y, wz, unitHash(seed, wx, y, wz, 981) < 0.5
                                    ? Blocks.PACKED_ICE : Blocks.COAL_BLOCK);
                        }
                    }
                }
            }
        }
    }

    /** FlatWorld layers: bedrock at y=0, packed ice through y=30, then the upper ice through y=60. */
    private static void flattenIceWorld(ServerLevel level, LevelChunk chunk, Block upperLayer) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) flattenIceColumn(level, chunk, x0 + x, z0 + z, upperLayer);
        }
    }

    static void flattenIceColumn(ServerLevel level, LevelChunk chunk, int wx, int wz, Block upperLayer) {
        int highest = highestSolidY(level, chunk, wx & 15, wz & 15);
        for (int y = highest; y > 60; y--) set(chunk, wx, y, wz, Blocks.AIR);
        clearBelowZero(level, chunk, wx, wz);
        set(chunk, wx, 0, wz, Blocks.BEDROCK);
        for (int y = 1; y <= 30; y++) set(chunk, wx, y, wz, Blocks.PACKED_ICE);
        for (int y = 31; y <= 60; y++) set(chunk, wx, y, wz, upperLayer);
    }

    /** All non-orbit upstream worlds have one solid bedrock layer at y=0 and no terrain below it. */
    private static void preparePlanetColumn(ServerLevel level, LevelChunk chunk, int x, int z) {
        int wx = chunk.getPos().getMinBlockX() + x;
        int wz = chunk.getPos().getMinBlockZ() + z;
        clearBelowZero(level, chunk, wx, wz);
        set(chunk, wx, 0, wz, Blocks.BEDROCK);
    }

    private static void clearBelowZero(ServerLevel level, LevelChunk chunk, int wx, int wz) {
        for (int y = -1; y >= level.getMinY(); y--) {
            if (!chunk.getBlockState(new BlockPos(wx, y, wz)).isAir()) set(chunk, wx, y, wz, Blocks.AIR);
        }
    }

    private static void clearToVoid(ServerLevel level, LevelChunk chunk) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int highest = highestSolidY(level, chunk, x, z);
                for (int y = highest; y >= level.getMinY(); y--) {
                    if (!chunk.getBlockState(new BlockPos(x0 + x, y, z0 + z)).isAir()) {
                        set(chunk, x0 + x, y, z0 + z, Blocks.AIR);
                    }
                }
            }
        }
    }

    // ---------- upstream populators ----------

    /** Mars#getPopulators: 1% exposed ancient debris and 50% packed-ice squares. */
    static void mars(LevelChunk chunk, Random rng) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        if (rng.nextInt(100) < 1) {
            int x = x0 + rng.nextInt(16), z = z0 + rng.nextInt(16);
            for (int y = 0; y <= chunk.getMaxY(); y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (chunk.getBlockState(p).isAir()) {
                    set(chunk, x, y, z, Blocks.ANCIENT_DEBRIS);
                    break;
                }
            }
        }
        if (rng.nextDouble() < 0.5) {
            int x = rng.nextInt(16), z = rng.nextInt(16), y = 1 + rng.nextInt(30), r = 1 + rng.nextInt(4);
            for (int i = Math.max(0, x - r); i <= Math.min(15, x + r); i++) {
                for (int j = Math.max(0, z - r); j <= Math.min(15, z + r); j++) {
                    set(chunk, x0 + i, y, z0 + j, Blocks.PACKED_ICE);
                }
            }
        }
    }

    /** VolcanoPopulator: first air column at/above minY gets lava, with seven magma blocks underneath. */
    static void volcano(ServerLevel level, LevelChunk chunk, int minY) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        int bestX = x0, bestY = 0, bestZ = z0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < level.getMaxY(); y++) {
                    int realX = x0 + x;
                    int realZ = z0 + z;
                    if (chunk.getBlockState(new BlockPos(realX, y, realZ)).isAir()) {
                        if (y > bestY && y >= minY) {
                            bestX = realX;
                            bestY = y;
                            bestZ = realZ;
                        }
                        break;
                    }
                }
            }
        }
        if (bestY >= minY) {
            BlockPos vent = new BlockPos(bestX, bestY, bestZ);
            placeVolcanoVent(chunk, vent);
            // upstream VolcanoPopulator#scheduleFluidUpdate; the level is unsafe during generation
            PENDING_FLUIDS.add(new PendingFluid(level.dimension(), vent.immutable()));
        }
    }

    static void placeVolcanoVent(LevelChunk chunk, BlockPos vent) {
        set(chunk, vent.getX(), vent.getY(), vent.getZ(), Blocks.LAVA);
        for (int y = 7; y > 0; y--) set(chunk, vent.getX(), vent.getY() - y, vent.getZ(), Blocks.MAGMA_BLOCK);
    }

    /** LakePopulator: every air block below maxY becomes the liquid. */
    static void lake(ServerLevel level, LevelChunk chunk, int maxY, Block liquid) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) lakeColumn(level, chunk, x0 + x, z0 + z, maxY, liquid);
        }
    }

    static void lakeColumn(ServerLevel level, LevelChunk chunk, int wx, int wz, int maxY, Block liquid) {
        for (int y = 0; y < maxY; y++) {
            BlockPos pos = new BlockPos(wx, y, wz);
            if (chunk.getBlockState(pos).isAir()) set(chunk, wx, y, wz, liquid);
        }
    }

    /** Titan ore populator: one 50% attempt, y 1..39, vein length 2..6, redstone ore as laserite's vanilla base. */
    static void laseriteOre(LevelChunk chunk, Random rng) {
        oreVein(chunk, rng, 1, 50, 1, 40, 2, 6, Blocks.REDSTONE_ORE, Blocks.STONE, Blocks.COAL_ORE);
    }

    static void oreVein(LevelChunk chunk, Random rng, int attempts, int chance, int minY, int maxY,
            int minSize, int maxSize, Block ore, Block... replaceable) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < attempts; i++) {
            if (rng.nextInt(100) >= chance) continue;
            int x = rng.nextInt(16);
            int y = rng.nextInt(maxY - minY) + minY;
            int z = rng.nextInt(16);
            int length = 0;
            while (length < maxSize && isReplaceable(chunk.getBlockState(new BlockPos(x0 + x, y, z0 + z)), replaceable)) {
                set(chunk, x0 + x, y, z0 + z, ore);
                if (length < minSize || rng.nextInt(100) < 50) {
                    switch (rng.nextInt(6)) {
                        case 0 -> x = Math.min(x + 1, 15);
                        case 1 -> y = Math.min(y + 1, maxY);
                        case 2 -> z = Math.min(z + 1, 15);
                        case 3 -> x = Math.max(x - 1, 0);
                        case 4 -> y = Math.max(y - 1, minY);
                        case 5 -> z = Math.max(z - 1, 0);
                        default -> { }
                    }
                    length++;
                }
            }
        }
    }

    private static boolean isReplaceable(BlockState state, Block... replaceable) {
        for (Block block : replaceable) if (state.is(block)) return true;
        return false;
    }

    /** Titan forest populator. Positions are inset because Fabric has no safe LimitedRegion spillover. */
    private static void titanTrees(ServerLevel level, LevelChunk chunk, Random rng, long seed) {
        SimplexNoise heat = new SimplexNoise(RandomSource.create(seed));
        SimplexNoise humidity = new SimplexNoise(RandomSource.create(new Random(seed).nextLong()));
        int amount = rng.nextInt(2) + 1;
        for (int i = 0; i < amount; i++) {
            int x = 4 + rng.nextInt(8);
            int z = 4 + rng.nextInt(8);
            int wx = chunk.getPos().getMinBlockX() + x;
            int wz = chunk.getPos().getMinBlockZ() + z;
            if (titanBiome(heat, humidity, wx, wz) != TitanBiome.FOREST) continue;
            int surface = highestSolidY(level, chunk, x, z);
            BlockState ground = chunk.getBlockState(new BlockPos(wx, surface, wz));
            boolean warped = ground.is(Blocks.WARPED_NYLIUM);
            if (!warped && !ground.is(Blocks.CRIMSON_NYLIUM)) continue;
            queueFungus(level, new BlockPos(wx, surface + 1, wz), warped, rng);
        }

        // Upstream's frozen-forest populator tests the block at y=1 rather than the surface. That makes
        // it effectively unreachable in normal Titan terrain; the check is retained for source parity.
        if (rng.nextDouble() < 0.25) {
            int x = 4 + rng.nextInt(8);
            int z = 4 + rng.nextInt(8);
            int wx = chunk.getPos().getMinBlockX() + x;
            int wz = chunk.getPos().getMinBlockZ() + z;
            if (titanBiome(heat, humidity, wx, wz) == TitanBiome.FROZEN_FOREST
                    && chunk.getBlockState(new BlockPos(wx, 1, wz)).is(Blocks.WARPED_NYLIUM)) {
                int surface = highestSolidY(level, chunk, x, z);
                queueFungus(level, new BlockPos(wx, surface + 1, wz), true, rng);
            }
        }
    }

    private static void queueFungus(ServerLevel level, BlockPos pos, boolean warped, Random rng) {
        PENDING_FUNGUS.add(new PendingFungus(level.dimension(), pos.immutable(), warped, rng.nextLong()));
    }

    static void growFungus(ServerLevel level, BlockPos pos, boolean warped, Random rng) {
        placeFungus(level, pos, warped, rng.nextLong());
    }

    private static void placeFungus(ServerLevel level, BlockPos pos, boolean warped, long randomSeed) {
        var key = warped ? TreeFeatures.WARPED_FUNGUS : TreeFeatures.CRIMSON_FUNGUS;
        level.registryAccess().lookupOrThrow(Registries.FEATURE).get(key).ifPresent(feature ->
                feature.value().place(level, level.getChunkSource().getGenerator(),
                        RandomSource.create(randomSeed), pos));
    }

    /** EarthOrbit populator: 10% chunks, one asteroid/comet sphere or a single iron block. */
    static void earthOrbit(LevelChunk chunk, Random rng) {
        if (rng.nextInt(10) != 0) return;
        int x = rng.nextInt(2) + 7;
        int y = rng.nextInt(224) + 16;
        int z = rng.nextInt(2) + 7;
        BlockPos center = new BlockPos(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
        switch (rng.nextInt(3)) {
            case 0 -> sphere(chunk, center, 5, 2, rng, ASTEROID);
            case 1 -> sphere(chunk, center, 5, 2, rng, COMET);
            case 2 -> set(chunk, center.getX(), center.getY(), center.getZ(), Blocks.IRON_BLOCK);
            default -> { }
        }
    }

    /** Radius shape matches Sphere: strict interior radius plus the six outer axis blocks. */
    static void sphere(LevelChunk chunk, BlockPos center, int minRadius, int deviation, Random rng, Block... materials) {
        int radius = minRadius + rng.nextInt(deviation + 1);
        int radiusSquared = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int distance = dx * dx + dy * dy + dz * dz;
                    boolean outerAxis = distance == radiusSquared
                            && ((dx == 0 && dy == 0) || (dx == 0 && dz == 0) || (dy == 0 && dz == 0));
                    if (distance < radiusSquared || outerAxis) {
                        setIfInChunk(chunk, center.getX() + dx, center.getY() + dy, center.getZ() + dz,
                                materials[rng.nextInt(materials.length)]);
                    }
                }
            }
        }
    }

    /**
     * Enceladus' upstream-written cryovolcano populator. It is commented out in the
     * current upstream class; this port enables it deliberately so the sole Galactifun
     * structure format content is represented.
     */
    static void cryovolcanoOrWaterPocket(LevelChunk chunk, Random rng) {
        if (rng.nextDouble() >= 0.03) return;
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        if (rng.nextDouble() < 0.75) {
            pasteCryovolcano(chunk, new BlockPos(x0 + 4, 61, z0 + 4));
        } else {
            sphere(chunk, new BlockPos(x0 + 8, rng.nextInt(40) + 5, z0 + 8), 3, 3, rng, Blocks.WATER);
        }
    }

    /** Pastes cryovolcano.gs in its DEFAULT rotation. Only ICE/BLUE_ICE/WATER occur in the upstream file. */
    static void pasteCryovolcano(LevelChunk chunk, BlockPos origin) {
        String[] entries = CRYOVOLCANO.split(";", -1);
        int index = 1;
        for (int z = 0; z <= 6; z++) {
            for (int y = 0; y <= 2; y++) {
                for (int x = 0; x <= 6; x++) {
                    if (index >= entries.length) return;
                    String entry = entries[index++];
                    Block block = switch (entry) {
                        case "ICE" -> Blocks.ICE;
                        case "BLUE_ICE" -> Blocks.BLUE_ICE;
                        case "WATER" -> Blocks.WATER;
                        default -> Blocks.AIR;
                    };
                    if (!block.defaultBlockState().isAir()) {
                        setIfInChunk(chunk, origin.getX() + x, origin.getY() + y, origin.getZ() + z, block);
                    }
                }
            }
        }
    }

    /** FallenSatellitePopulator, including the upstream independent second-wing mutation quirk. */
    static void satellite(ServerLevel level, LevelChunk chunk, BlockPos center, boolean east,
            boolean firstWing, boolean secondWing) {
        relic(level, chunk, center, Blocks.CHISELED_QUARTZ_BLOCK, "GF_FALLEN_SATELLITE_RELIC");
        BlockPos positive = east ? center.east() : center.south();
        BlockPos negative = east ? center.west() : center.north();
        if (firstWing) relic(level, chunk, positive, Blocks.DAYLIGHT_DETECTOR, "GF_BROKEN_SOLAR_PANEL_RELIC");
        if (secondWing) {
            relic(level, chunk, firstWing ? negative : positive,
                    Blocks.DAYLIGHT_DETECTOR, "GF_BROKEN_SOLAR_PANEL_RELIC");
        }
    }

    private static void relic(ServerLevel level, LevelChunk chunk, BlockPos p, Block block, String id) {
        // Positions inside the chunk being generated are written directly. Border-crossing
        // pieces cannot be written through the level here: reading or writing a neighbour
        // position during generation can deadlock while that neighbour is itself generating.
        // SlimefunStorage is likewise server-thread-only, so identity registration (and the
        // border spillover write) is always queued for the next server tick.
        boolean written = chunk.getPos().pack() == net.minecraft.world.level.ChunkPos.pack(p);
        if (written) {
            chunk.setBlockState(p, block.defaultBlockState(), 0);
        }
        PENDING_RELICS.add(new PendingRelic(level.dimension(), p.immutable(), block, id, written));
    }

    /** Flush deferred relic placements and fungus features. Also called directly by GameTests. */
    public static void tickPendingRelics(net.minecraft.server.MinecraftServer server) {
        int relics = PENDING_RELICS.size();
        for (int i = 0; i < relics; i++) {
            PendingRelic r = PENDING_RELICS.poll();
            if (r == null) break;
            ServerLevel level = server.getLevel(r.dim());
            if (level == null) continue;
            if (!level.isLoaded(r.pos())) {
                PENDING_RELICS.add(r);
                continue;
            }
            if (SlimefunItems.disabledFor(server, r.id())) {
                // The item-enabled check is server-thread-only, so it is applied here rather
                // than during worldgen; remove the just-written vanilla base in that case.
                if (r.writtenDuringGeneration() && level.getBlockState(r.pos()).is(r.block())) {
                    level.setBlockAndUpdate(r.pos(), Blocks.AIR.defaultBlockState());
                }
                continue;
            }
            // upstream region.setType overwrites unconditionally
            level.setBlockAndUpdate(r.pos(), r.block().defaultBlockState());
            SlimefunStorage.get(server).putBlock(r.dim().identifier().toString(),
                    r.pos().getX(), r.pos().getY(), r.pos().getZ(), r.id());
        }

        int fluids = PENDING_FLUIDS.size();
        for (int i = 0; i < fluids; i++) {
            PendingFluid fluid = PENDING_FLUIDS.poll();
            if (fluid == null) break;
            ServerLevel level = server.getLevel(fluid.dim());
            if (level == null) continue;
            if (!level.isLoaded(fluid.pos())) {
                PENDING_FLUIDS.add(fluid);
                continue;
            }
            if (level.getBlockState(fluid.pos()).is(Blocks.LAVA)) {
                level.scheduleTick(fluid.pos(), net.minecraft.world.level.material.Fluids.LAVA, 1);
            }
        }

        int fungi = PENDING_FUNGUS.size();
        for (int i = 0; i < fungi; i++) {
            PendingFungus fungus = PENDING_FUNGUS.poll();
            if (fungus == null) break;
            ServerLevel level = server.getLevel(fungus.dim());
            if (level == null) continue;
            if (!level.isLoaded(fungus.pos())) {
                PENDING_FUNGUS.add(fungus);
                continue;
            }
            placeFungus(level, fungus.pos(), fungus.warped(), fungus.randomSeed());
        }
    }

    // ---------- upstream block mappings ----------

    /** AlienWorld#getMappedItem, keyed by the logical planet id so it can be tested without datapack dimensions. */
    static String mappedDropId(String planet, BlockState state) {
        return switch (planet) {
            case "the_moon" -> {
                if (state.is(Blocks.GOLD_ORE)) yield "GF_MOON_CHEESE";
                if (state.is(Blocks.CONCRETE_POWDER.lightGray())) yield "GF_MOON_DUST";
                if (state.is(Blocks.ANDESITE)) yield "GF_MOON_ROCK";
                yield null;
            }
            case "mars" -> {
                if (state.is(Blocks.RED_SAND)) yield "GF_MARS_DUST";
                if (state.is(Blocks.TERRACOTTA)) yield "GF_MARS_ROCK";
                if (state.is(Blocks.ANCIENT_DEBRIS)) yield "GF_FALLEN_METEOR";
                if (state.is(Blocks.PACKED_ICE)) yield "GF_DRY_ICE";
                yield null;
            }
            case "titan" -> {
                if (state.is(Blocks.PACKED_ICE)) yield "GF_DRY_ICE";
                if (state.is(Blocks.BLUE_ICE)) yield "GF_METHANE_ICE";
                if (state.is(Blocks.REDSTONE_ORE)) yield "GF_LASERITE_ORE";
                yield null;
            }
            case "venus" -> {
                if (state.is(Blocks.DYED_TERRACOTTA.yellow())) yield "GF_SULFUR_BLOCK";
                if (state.is(Blocks.MAGMA_BLOCK)) yield "GF_VENTSTONE";
                yield null;
            }
            case "io" -> state.is(Blocks.DYED_TERRACOTTA.yellow()) ? "GF_SULFUR_BLOCK" : null;
            default -> null;
        };
    }

    /** Public hook for the integrator's shared drop/explosion pipelines. */
    public static String mappedDropId(Level level, BlockState state) {
        var dim = level.dimension().identifier();
        if (!dim.getNamespace().equals("slimefun")) return null;
        return mappedDropId(dim.getPath(), state);
    }

    /**
     * Player-break half of upstream WorldManager#onBreak. It reproduces vanilla
     * destruction, tool wear, mining stats and exhaustion, but replaces the drop.
     * Explosion and explosive-tool replacement need the same {@link #mappedDropId(Level, BlockState)}
     * hook in the integrator-owned shared drop pipeline.
     */
    static void breakMappedBlock(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state,
            BlockEntity blockEntity, String mapped) {
        Block block = state.getBlock();
        BlockState destroying = block.playerWillDestroy(level, pos, state, player);
        boolean removed = level.removeBlock(pos, false);
        if (removed) {
            block.destroy(level, pos, destroying);
            Block.popResource(level, pos, SlimefunItems.stack(mapped));
        }
        if (!player.preventsBlockDrops()) {
            player.getMainHandItem().mineBlock(level, destroying, pos, player);
            if (removed) {
                player.awardStat(Stats.BLOCK_MINED.get(block));
                player.causeFoodExhaustion(0.005F);
            }
        }
    }

    // ---------- noise, coordinates, and small utilities ----------

    enum TitanBiome {
        FOREST, FROZEN_FOREST, WASTELAND, DRY_ICE_FLATS, CARBON_FOREST, FROZEN_CARBON_FOREST
    }

    private static TitanBiome titanBiome(SimplexNoise heatNoise, SimplexNoise humidityNoise, int x, int z) {
        double heat = octaveNoise(heatNoise, x, z, 0.001, 0.01, 0.03, 8);
        double humidity = octaveNoise(humidityNoise, x, z, 0.003, 0.01, 0.03, 8);
        return titanBiome(heat, humidity);
    }

    /** Exact TitanBiomeProvider threshold table. */
    static TitanBiome titanBiome(double heat, double humidity) {
        if (humidity > 0.2) {
            if (heat > 0.2) return TitanBiome.FOREST;
            return heat > 0 ? TitanBiome.FROZEN_FOREST : TitanBiome.DRY_ICE_FLATS;
        }
        if (humidity > -0.1) return heat > 0.2 ? TitanBiome.CARBON_FOREST : TitanBiome.FROZEN_CARBON_FOREST;
        return TitanBiome.WASTELAND;
    }

    /** Bukkit SimplexOctaveGenerator's normalized octave summation. */
    private static double octaveNoise(SimplexNoise noise, int x, int z, double scale,
            double frequency, double amplitude, int octaves) {
        double result = 0;
        double max = 0;
        double freq = 1;
        double amp = 1;
        for (int i = 0; i < octaves; i++) {
            result += noise.get(x * scale * freq, z * scale * freq) * amp;
            max += amp;
            freq *= frequency;
            amp *= amplitude;
        }
        return result / max;
    }

    private static int highestSolidY(ServerLevel level, LevelChunk chunk, int x, int z) {
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        while (y > level.getMinY() && chunk.getBlockState(new BlockPos(x0 + x, y, z0 + z)).isAir()) y--;
        // The heightmap is only a hint: post-generation writes (and unprimed heightmaps in
        // test or plugin-like environments) can leave it stale-low, so climb back out of
        // any contiguous solid column the descent may have started inside.
        while (y < level.getMaxY() && !chunk.getBlockState(new BlockPos(x0 + x, y + 1, z0 + z)).isAir()) y++;
        return y;
    }

    private static void set(LevelChunk chunk, int x, int y, int z, Block block) {
        // flag 0: no neighbour updates or lighting recalculation - this runs inside
        // chunk generation where propagating updates can touch half-loaded neighbours.
        chunk.setBlockState(new BlockPos(x, y, z), block.defaultBlockState(), 0);
    }

    private static void setIfInChunk(LevelChunk chunk, int x, int y, int z, Block block) {
        if (chunk.getPos().pack() == net.minecraft.world.level.ChunkPos.pack(new BlockPos(x, y, z))) {
            set(chunk, x, y, z, block);
        }
    }

    /** Deterministic uncorrelated per-block random in [0,1), replacing Bukkit's sequential chunk Random. */
    private static double unitHash(long seed, int x, int y, int z, long salt) {
        long h = seed ^ salt;
        h ^= x * 0x9E3779B97F4A7C15L;
        h ^= y * 0xC2B2AE3D27D4EB4FL;
        h ^= z * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return (h >>> 40) / (double) (1L << 24);
    }
}
