package com.slimefun.fabric.addons;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

final class ClayTechChunkGenerator extends ChunkGenerator {
    private static final MapCodec<ClayTechChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.validate(value -> switch (value) {
                case "claytech_moon", "claytech_mars" -> com.mojang.serialization.DataResult.success(value);
                default -> com.mojang.serialization.DataResult.error(() -> "Unknown ClayTech terrain: " + value);
            }).fieldOf("world").forGetter(generator -> generator.world),
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ClayTechChunkGenerator::getBiomeSource)
    ).apply(instance, ClayTechChunkGenerator::new));

    private final String world;
    private final boolean moon;
    private volatile Terrain terrain;

    private record Terrain(long seed, SimplexNoise noise) {}

    private record Column(boolean moon, int cap, Block subsoil) {
        int top() {
            return moon ? cap : Math.max(cap, cap < 57 ? 57 : 60);
        }

        BlockState blockAt(int y) {
            if (y < 0 || y > top()) return Blocks.AIR.defaultBlockState();
            if (y == 0) return Blocks.BEDROCK.defaultBlockState();
            if (moon) return (y == cap ? Blocks.END_STONE : Blocks.STONE).defaultBlockState();
            if (y > cap && cap < 57) return Blocks.LAVA.defaultBlockState();
            if (y >= cap) return Blocks.RED_SANDSTONE.defaultBlockState();
            return (y == cap - 1 ? subsoil : Blocks.STONE).defaultBlockState();
        }
    }

    private ClayTechChunkGenerator(String world, BiomeSource biomeSource) {
        super(biomeSource);
        this.world = world;
        this.moon = world.equals("claytech_moon");
    }

    static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath("slimefun", "claytech"), CODEC);
    }

    @Override
    protected MapCodec<ClayTechChunkGenerator> codec() {
        return CODEC;
    }

    private Terrain terrain(long seed) {
        Terrain current = terrain;
        if (current == null || current.seed() != seed) {
            current = new Terrain(seed, new SimplexNoise(RandomSource.create(seed)));
            terrain = current;
        }
        return current;
    }

    private Column column(Terrain terrain, int x, int z) {
        double scale = moon ? 0.0025 : 0.00125;
        double noise = terrain.noise().get(x * scale, z * scale);
        if (moon) return new Column(true, (int) (90 + noise * noise * 40), Blocks.STONE);
        double choice = (Mth.getSeed(x, 0, z) ^ terrain.seed()) % 10;
        choice = Math.abs(choice);
        Block subsoil = choice >= 4 ? Blocks.GRAVEL : choice == 3 ? Blocks.RED_SAND : Blocks.RED_SANDSTONE;
        return new Column(false, Math.max(2, (int) (52 + noise * 40)), subsoil);
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
            StructureManager structures, BiomeManager biomes, WorldGenRegion region, Set<Holder<Biome>> possibleBiomes) {
        Terrain current = terrain(random.seed());
        var chunkPos = chunk.getPos();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
            for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                Column column = column(current, x, z);
                for (int y = Math.max(0, chunk.getMinY()); y <= Math.min(column.top(), chunk.getMaxY()); y++) {
                    chunk.setBlockState(pos.set(x, y, z), column.blockAt(y), 0);
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor bounds, RandomState random) {
        Column column = column(terrain(random.seed()), x, z);
        for (int y = Math.min(column.top(), bounds.getMaxY()); y >= Math.max(0, bounds.getMinY()); y--) {
            if (type.isOpaque().test(column.blockAt(y))) return y + 1;
        }
        return bounds.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor bounds, RandomState random) {
        Column column = column(terrain(random.seed()), x, z);
        BlockState[] blocks = new BlockState[bounds.getHeight()];
        for (int i = 0; i < blocks.length; i++) {
            blocks[i] = column.blockAt(bounds.getMinY() + i);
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
        return moon ? 0 : 57;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos, SamplerContext context) {}
}
