package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * FoxyMachines Sacrificial Altar ritual: entity deaths near a sacrificial
 * altar (polished blackstone pressure plate with soul torch / altar structure)
 * drop themed addon items (Cursed Rabbit Paw, Human Skull, Unholy Wither
 * Skeleton Bone, Polar Fox Hide, Magma Essence, Parrot Feather, Tropical Fish
 * Scale, Blood) with soul particles.
 */
public final class FoxyAltar implements ModInitializer {

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyAltar::onDeath);
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos altarPos = findAltar(entity.blockPosition(), level);
        if (altarPos == null) {
            return;
        }

        ItemStack drop = ItemStack.EMPTY;
        EntityType<?> type = entity.getType();
        if (type == EntityTypes.RABBIT) {
            drop = SlimefunItems.stack("CURSED_RABBIT_PAW");
        } else if (entity instanceof Player) {
            drop = SlimefunItems.stack("HUMAN_SKULL");
        } else if (type == EntityTypes.WITHER_SKELETON && level.getRandom().nextFloat() < 0.75f) {
            drop = SlimefunItems.stack("UNHOLY_WITHER_SKELETON_BONE");
        } else if (type == EntityTypes.FOX && level.getRandom().nextFloat() < 0.75f) {
            drop = SlimefunItems.stack("POLAR_FOX_HIDE");
        } else if (type == EntityTypes.MAGMA_CUBE && level.getRandom().nextFloat() < 0.5f) {
            drop = SlimefunItems.stack("MAGMA_ESSENCE");
        } else if (type == EntityTypes.PARROT && level.getRandom().nextFloat() < 0.75f) {
            drop = SlimefunItems.stack("PARROT_FEATHER");
        }

        if (!drop.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), drop);
        }
        if (level.getRandom().nextFloat() < 0.33f) {
            ItemStack blood = SlimefunItems.stack("BLOOD");
            if (!blood.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), blood);
            }
        }
        level.sendParticles(
                net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                entity.getX(), entity.getY() + 0.5, entity.getZ(),
                16, 0.5, 0.5, 0.5, 0.02);
    }

    public static BlockPos findAltar(BlockPos pos, Level level) {
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    BlockPos p = pos.offset(x, y, z);
                    if (level.getBlockState(p).is(Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)) {
                        String id = SlimefunBlocks.idAt(level, p);
                        if ("SACRIFICIAL_ALTAR_BLACKSTONE_PRESSURE_PLATE".equals(id)) {
                            return p;
                        }
                    }
                }
            }
        }
        return null;
    }
}
