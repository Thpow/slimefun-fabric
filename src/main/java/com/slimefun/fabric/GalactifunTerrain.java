package com.slimefun.fabric;

import java.util.Locale;
import java.util.Random;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

final class GalactifunTerrain {
    enum World implements StringRepresentable {
        EARTH_ORBIT, THE_MOON, MARS, VENUS, IO, EUROPA, ENCELADUS, TITAN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    enum TitanClimate { FOREST, FROZEN_FOREST, WASTELAND, DRY_ICE_FLATS, CARBON_FOREST, FROZEN_CARBON_FOREST }

    private static final BlockState[] ASTEROID = {
            Blocks.STONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState()};
    private static final BlockState[] COMET = {
            Blocks.ICE.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState(), Blocks.BLUE_ICE.defaultBlockState()};

    final long seed;
    private final World world;
    private final Octaves height;
    private final Octaves craters;
    private final Octaves heat;
    private final Octaves humidity;

    GalactifunTerrain(World world, long seed) {
        this.seed = seed;
        this.world = world;
        height = switch (world) {
            case THE_MOON, MARS -> new Octaves(seed, 8, .01, .5, .5);
            case VENUS, IO -> new Octaves(seed, 8, .02, .3, .5);
            case TITAN -> new Octaves(seed, 8, .004, .5, .5);
            default -> null;
        };
        craters = world == World.THE_MOON ? new Octaves(seed, 3, .01, .5, .1) : null;
        heat = world == World.TITAN ? new Octaves(seed, 8, .001, .01, .03) : null;
        humidity = world == World.TITAN ? new Octaves(new Random(seed).nextLong(), 8, .003, .01, .03) : null;
    }

    int surfaceY(int x, int z) {
        return switch (world) {
            case EARTH_ORBIT -> -1;
            case EUROPA, ENCELADUS -> 60;
            case THE_MOON -> (int) Math.floor(50 + 35 * (height.at(x, z) + moonCraterAdjustment(craters.at(x, z))));
            case MARS -> (int) Math.floor(75 + 35 * height.at(x, z));
            case VENUS -> (int) Math.floor(100 + 50 * height.at(x, z));
            case IO -> (int) Math.floor(80 + 45 * height.at(x, z));
            case TITAN -> {
                double noise = height.at(x, z);
                yield (int) (55 + 30 * (noise * noise));
            }
        };
    }

    static double moonCraterAdjustment(double noise) {
        return Math.min(0, .65 + noise);
    }

    TitanClimate titanClimate(int x, int z) {
        return titanClimate(heat.at(x, z), humidity.at(x, z));
    }

    static TitanClimate titanClimate(double heat, double humidity) {
        if (humidity > .2) {
            if (heat > .2) return TitanClimate.FOREST;
            if (heat > 0) return TitanClimate.FROZEN_FOREST;
            return TitanClimate.DRY_ICE_FLATS;
        }
        if (humidity > -.1) return heat > .2 ? TitanClimate.CARBON_FOREST : TitanClimate.FROZEN_CARBON_FOREST;
        return TitanClimate.WASTELAND;
    }

    final class Column {
        final int x;
        final int z;
        final int surface;
        final int top;
        final TitanClimate climate;

        Column(int x, int z) {
            this.x = x;
            this.z = z;
            surface = surfaceY(x, z);
            climate = world == World.TITAN ? titanClimate(x, z) : null;
            boolean carbon = climate == TitanClimate.CARBON_FOREST || climate == TitanClimate.FROZEN_CARBON_FOREST;
            top = carbon && surface >= 57 && roll(x, 0, z, 1) < .1
                    ? surface + (int) (4 * roll(x, 0, z, 2)) : surface;
        }

        BlockState blockAt(int y) {
            if (y < 0 || y > top) return Blocks.AIR.defaultBlockState();
            if (y == 0) return Blocks.BEDROCK.defaultBlockState();
            return switch (world) {
                case EARTH_ORBIT -> Blocks.AIR.defaultBlockState();
                case THE_MOON -> (y > surface - 2 ? Blocks.CONCRETE_POWDER.lightGray()
                        : roll(x, y, z, 0) < .02 ? Blocks.GOLD_ORE : Blocks.ANDESITE).defaultBlockState();
                case MARS -> {
                    if (y > surface - 4) yield Blocks.RED_SAND.defaultBlockState();
                    if (y <= surface - 4 - 16 && Math.abs(height.at(x, y, z)) < .03) {
                        yield Blocks.CAVE_AIR.defaultBlockState();
                    }
                    yield (y <= 15 && roll(x, y, z, 0) < .1 ? Blocks.IRON_ORE : Blocks.TERRACOTTA).defaultBlockState();
                }
                case VENUS -> (y > 75 ? Blocks.BLACKSTONE : y == 9 ? Blocks.DYED_TERRACOTTA.yellow() : Blocks.BASALT)
                        .defaultBlockState();
                case IO -> (y > 75 ? Blocks.BLACKSTONE : Blocks.DYED_TERRACOTTA.yellow()).defaultBlockState();
                case EUROPA, ENCELADUS -> (y <= 30 ? Blocks.PACKED_ICE
                        : world == World.EUROPA ? Blocks.ICE : Blocks.BLUE_ICE).defaultBlockState();
                case TITAN -> titanBlock(y);
            };
        }

        private BlockState titanBlock(int y) {
            if (y < surface) return (roll(x, y, z, 0) < .5 ? Blocks.STONE : Blocks.COAL_ORE).defaultBlockState();
            if (y > surface) return (climate == TitanClimate.FROZEN_CARBON_FOREST && roll(x, y, z, 0) < .5
                    ? Blocks.PACKED_ICE : Blocks.COAL_BLOCK).defaultBlockState();
            if (y < 57) return Blocks.BLUE_ICE.defaultBlockState();
            return (switch (climate) {
                case FOREST -> roll(x, y, z, 0) < .5 ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM;
                case FROZEN_FOREST -> Blocks.WARPED_NYLIUM;
                case WASTELAND -> Blocks.SAND;
                case DRY_ICE_FLATS -> Blocks.PACKED_ICE;
                case CARBON_FOREST, FROZEN_CARBON_FOREST -> Blocks.COAL_BLOCK;
            }).defaultBlockState();
        }
    }

    record OrbitBody(int x, int y, int z, int radius, int type) {}

    static OrbitBody orbitBody(Random random, int chunkX, int chunkZ) {
        if (random.nextInt(10) != 0) return null;
        int x = (chunkX << 4) + 7 + random.nextInt(2);
        int y = 16 + random.nextInt(224);
        int z = (chunkZ << 4) + 7 + random.nextInt(2);
        int type = random.nextInt(3);
        return new OrbitBody(x, y, z, type == 2 ? 0 : 5 + random.nextInt(3), type);
    }

    OrbitBody orbitBody(int chunkX, int chunkZ) {
        return orbitBody(new Random(chunkSeed(seed, chunkX, chunkZ)), chunkX, chunkZ);
    }

    BlockState orbitBlock(OrbitBody body, int x, int y, int z) {
        if (body == null || !inSphere(x - body.x(), y - body.y(), z - body.z(), body.radius())) {
            return Blocks.AIR.defaultBlockState();
        }
        if (body.type() == 2) return Blocks.IRON_BLOCK.defaultBlockState();
        return (body.type() == 0 ? ASTEROID : COMET)[(int) (3 * roll(x, y, z, 0))];
    }

    static boolean inSphere(int dx, int dy, int dz, int radius) {
        int d = dx * dx + dy * dy + dz * dz;
        int r = radius * radius;
        return d < r || (d == r && (dx * dy == 0 && dy * dz == 0 && dz * dx == 0));
    }

    static long chunkSeed(long seed, int chunkX, int chunkZ) {
        return seed ^ chunkX * 341873128712L ^ chunkZ * 132897987541L;
    }

    private double roll(int x, int y, int z, int salt) {
        long v = chunkSeed(seed, x, z) ^ y * 0x9e3779b97f4a7c15L ^ salt * 0xd1b54a32d192ed03L;
        v = (v ^ (v >>> 30)) * 0xbf58476d1ce4e5b9L;
        v = (v ^ (v >>> 27)) * 0x94d049bb133111ebL;
        return ((v ^ (v >>> 31)) >>> 11) * 0x1.0p-53;
    }

    private static final class Octaves {
        private final BukkitSimplex[] noise;
        private final double scale;
        private final double frequency;
        private final double amplitude;

        Octaves(long seed, int count, double scale, double frequency, double amplitude) {
            this.scale = scale;
            this.frequency = frequency;
            this.amplitude = amplitude;
            Random random = new Random(seed);
            noise = new BukkitSimplex[count];
            for (int i = 0; i < count; i++) noise[i] = new BukkitSimplex(random);
        }

        double at(int x, int z) {
            return at(x, z, 0);
        }

        double at(int x, int y, int z) {
            double result = 0, weight = 0, f = 1, a = 1;
            for (BukkitSimplex octave : noise) {
                result += octave.at(x * scale * f, y * scale * f, z * scale * f) * a;
                weight += a;
                f *= frequency;
                a *= amplitude;
            }
            return result / weight;
        }
    }

    /** Bukkit seeds the same simplex gradients with random entries before shuffling. */
    private static final class BukkitSimplex extends SimplexNoise {
        private final double x;
        private final double y;
        private final double z;

        BukkitSimplex(Random random) {
            super(new LegacyRandomSource(0), true);
            x = random.nextDouble() * 256;
            y = random.nextDouble() * 256;
            z = random.nextDouble() * 256;
            for (int i = 0; i < 256; i++) perms[i] = (byte) random.nextInt(256);
            for (int i = 0; i < 256; i++) {
                int j = i + random.nextInt(256 - i);
                byte entry = perms[i];
                perms[i] = perms[j];
                perms[j] = entry;
            }
            random.nextDouble(); // Bukkit's unused fourth-coordinate offset.
        }

        double at(double x, double y, double z) {
            return get(x + this.x, y + this.y, z + this.z);
        }
    }
}
