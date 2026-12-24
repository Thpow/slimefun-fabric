package com.slimefun.fabric;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;

final class GalactifunChunkGenerator extends ChunkGenerator {
    static final MapCodec<GalactifunChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            StringRepresentable.fromEnum(GalactifunTerrain.World::values).fieldOf("world").forGetter(g -> g.world),
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(GalactifunChunkGenerator::getBiomeSource)
    ).apply(instance, GalactifunChunkGenerator::new));

    private final GalactifunTerrain.World world;
    private volatile GalactifunTerrain terrain;

    GalactifunChunkGenerator(GalactifunTerrain.World world, BiomeSource biomeSource) {
        super(biomeSource);
        this.world = world;
    }

    static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath("slimefun", "galactifun"), CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, Identifier.fromNamespaceAndPath("slimefun", "titan_climate"), TitanBiomeSource.CODEC);
    }

    @Override
    protected MapCodec<GalactifunChunkGenerator> codec() {
        return CODEC;
    }

    GalactifunTerrain terrain(long seed) {
        GalactifunTerrain current = terrain;
        if (current == null || current.seed != seed) {
            current = new GalactifunTerrain(world, seed);
            terrain = current;
        }
        return current;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        if (biomeSource instanceof TitanBiomeSource titan) titan.terrain = terrain(seed);
        return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
            StructureManager structures, BiomeManager biomes, WorldGenRegion region, Set<Holder<Biome>> possibleBiomes) {
        GalactifunTerrain terrain = terrain(random.seed());
        var chunkPos = chunk.getPos();
        var orbit = world == GalactifunTerrain.World.EARTH_ORBIT ? terrain.orbitBody(chunkPos.x(), chunkPos.z()) : null;
        if (world != GalactifunTerrain.World.EARTH_ORBIT || orbit != null) {
            var pos = new BlockPos.MutableBlockPos();
            for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
                for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                    var column = terrain.new Column(x, z);
                    int bottom = orbit == null ? 0 : orbit.y() - orbit.radius();
                    int top = orbit == null ? column.top : orbit.y() + orbit.radius();
                    for (int y = Math.max(chunk.getMinY(), bottom); y <= Math.min(chunk.getMaxY(), top); y++) {
                        BlockState block = orbit == null ? column.blockAt(y) : terrain.orbitBlock(orbit, x, y, z);
                        if (block != net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()) {
                            chunk.setBlockState(pos.set(x, y, z), block, 0);
                        }
                    }
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor bounds, RandomState random) {
        NoiseColumn column = getBaseColumn(x, z, bounds, random);
        for (int y = bounds.getMaxY(); y >= bounds.getMinY(); y--) {
            if (type.isOpaque().test(column.getBlock(y))) return y + 1;
        }
        return bounds.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor bounds, RandomState random) {
        GalactifunTerrain terrain = terrain(random.seed());
        var column = terrain.new Column(x, z);
        var orbit = world == GalactifunTerrain.World.EARTH_ORBIT ? terrain.orbitBody(x >> 4, z >> 4) : null;
        BlockState[] blocks = new BlockState[bounds.getHeight()];
        for (int i = 0; i < blocks.length; i++) {
            int y = bounds.getMinY() + i;
            blocks[i] = orbit == null ? column.blockAt(y) : terrain.orbitBlock(orbit, x, y, z);
        }
        return new NoiseColumn(bounds.getMinY(), blocks);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {}

    @Override
    public int getGenDepth() {
        return 256;
    }

    @Override
    public int getSeaLevel() {
        return switch (world) {
            case IO, VENUS -> 75;
            case TITAN -> 58;
            default -> 0;
        };
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos, SamplerContext context) {}

    private static final class TitanBiomeSource extends BiomeSource {
        static final MapCodec<TitanBiomeSource> CODEC = Biome.CODEC.listOf(6, 6).fieldOf("biomes")
                .xmap(TitanBiomeSource::new, source -> source.biomes);

        private final List<Holder<Biome>> biomes;
        private volatile GalactifunTerrain terrain;

        TitanBiomeSource(List<Holder<Biome>> biomes) {
            this.biomes = List.copyOf(biomes);
        }

        @Override
        protected MapCodec<TitanBiomeSource> codec() {
            return CODEC;
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return biomes.stream();
        }

        @Override
        public BiomeResolver createResolver(Climate.Sampler sampler) {
            GalactifunTerrain current = terrain;
            return (x, y, z) -> biomes.get(current.titanClimate(QuartPos.toBlock(x), QuartPos.toBlock(z)).ordinal());
        }
    }
}
