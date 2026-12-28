package com.slimefun.fabric.electric;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

enum SupremeGeneration {
    MOB, FIRE, WIND, WATER, SKY, DARK, EVERY;

    private static final Map<String, SupremeGeneration> KINDS = Map.of(
            "supreme_mob", MOB, "supreme_fire", FIRE, "supreme_wind", WIND,
            "supreme_water", WATER, "supreme_sky", SKY, "supreme_dark", DARK,
            "supreme_every", EVERY);
    private static final int VALID_GENERATOR_DELAY = 600;
    private static final Map<String, Integer> ACTIVE_CHECKS = new HashMap<>();

    static SupremeGeneration forKind(String kind) {
        return KINDS.get(kind);
    }

    static void clear() {
        ACTIVE_CHECKS.clear();
    }

    long output(ServerLevel level, BlockPos pos, String id, Electric.GenCfg cfg) {
        if (this == MOB) {
            return hasAnimal(level, pos, cfg.mobRange()) ? cfg.production() : 0;
        }
        if (this == EVERY) {
            return cfg.production();
        }
        // Upstream EnergyGenerator keeps the successful result on the registered item instance.
        int remaining = ACTIVE_CHECKS.getOrDefault(id, 0);
        if (remaining > 0) {
            ACTIVE_CHECKS.put(id, remaining - 1);
            return cfg.production();
        }
        if (!matches(level, pos)) {
            ACTIVE_CHECKS.remove(id);
            return 0;
        }
        ACTIVE_CHECKS.put(id, VALID_GENERATOR_DELAY);
        return cfg.production();
    }

    private boolean matches(ServerLevel level, BlockPos pos) {
        boolean overworld = level.dimension().equals(Level.OVERWORLD);
        boolean nether = level.dimension().equals(Level.NETHER);
        return switch (this) {
            case FIRE -> {
                BlockState below = level.getBlockState(pos.below());
                yield below.is(Blocks.FIRE) || below.is(Blocks.SOUL_FIRE) || below.is(Blocks.LAVA)
                        || below.is(Blocks.CAMPFIRE) || below.is(Blocks.SOUL_CAMPFIRE);
            }
            case WATER -> {
                BlockState below = level.getBlockState(pos.below());
                yield below.is(Blocks.WATER) || below.is(Blocks.WATER_CAULDRON);
            }
            case WIND -> (overworld || nether)
                    && (level.getBlockState(pos.east()).is(Blocks.AIR)
                        || level.getBlockState(pos.west()).is(Blocks.AIR)
                        || level.getBlockState(pos.north()).is(Blocks.AIR)
                        || level.getBlockState(pos.south()).is(Blocks.AIR));
            case SKY -> overworld && level.getBrightness(LightLayer.SKY, pos.above()) == 15;
            case DARK -> nether || level.dimension().equals(Level.END)
                    || (overworld && level.getBrightness(LightLayer.SKY, pos.above()) != 15);
            case MOB, EVERY -> throw new IllegalStateException();
        };
    }

    private static boolean hasAnimal(ServerLevel level, BlockPos pos, int range) {
        if (range <= 0) {
            return false;
        }
        Vec3 origin = Vec3.atLowerCornerOf(pos);
        AABB search = new AABB(origin, origin).inflate(range);
        double rangeSquared = (double) range * range;
        return !level.getEntitiesOfClass(Animal.class, search, animal ->
                (animal instanceof Cow || animal instanceof MushroomCow || animal instanceof Sheep || animal instanceof Pig)
                        && animal.isAlive() && animal.distanceToSqr(origin) <= rangeSquared).isEmpty();
    }
}
