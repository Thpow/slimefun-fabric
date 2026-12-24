package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Upstream SacrificialAltarListener drops and soul-fire death particles. */
public final class FoxyAltar implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyAltar::onDeath);
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)
                || findAltar(entity.blockPosition(), level) == null || entity instanceof ArmorStand) return;
        ItemStack drop = ItemStack.EMPTY;
        var type = entity.getType();
        if (type == EntityTypes.RABBIT) drop = SlimefunItems.stack("CURSED_RABBIT_PAW");
        else if (entity instanceof Player) drop = SlimefunItems.stack("HUMAN_SKULL");
        else if (type == EntityTypes.WITHER_SKELETON && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("UNHOLY_WITHER_SKELETON_BONE");
        else if (entity instanceof Fox fox && fox.getVariant() == Fox.Variant.SNOW
                && level.getRandom().nextFloat() < .75f) drop = SlimefunItems.stack("POLAR_FOX_HIDE");
        else if (type == EntityTypes.MAGMA_CUBE && level.getRandom().nextFloat() < .5f)
            drop = SlimefunItems.stack("MAGMA_ESSENCE");
        else if (type == EntityTypes.PARROT && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("PARROT_FEATHER");
        else if (type == EntityTypes.TROPICAL_FISH && level.getRandom().nextFloat() < .75f)
            drop = SlimefunItems.stack("TROPICAL_FISH_SCALE");
        if (!drop.isEmpty()) {
            if (type != EntityTypes.RABBIT && !(entity instanceof Player)
                    && level.getRandom().nextFloat() < (type == EntityTypes.MAGMA_CUBE ? .25f : .33f)) drop.setCount(2);
            net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), drop);
        }
        if (level.getRandom().nextFloat() < .33f) {
            ItemStack blood = SlimefunItems.stack("BLOOD");
            if (!blood.isEmpty()) {
                if (level.getRandom().nextFloat() < .25f) blood.setCount(2);
                net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), blood);
            }
        }
        particles(level, entity.position());
    }

    static void particles(ServerLevel level, Vec3 pos) {
        var random = level.getRandom();
        for (int i = 0; i < 16; i++) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x + random.nextDouble() * 2 - 1,
                    pos.y + 1.2 + random.nextDouble() * .8, pos.z + random.nextDouble() * 2 - 1,
                    1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.SOUL, pos.x, pos.y, pos.z, 40, 0, 0, 0, 0);
    }

    public static BlockPos findAltar(BlockPos pos, Level level) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            BlockPos p = pos.offset(x, y, z);
            if (level.getBlockState(p).is(Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)
                    && "SACRIFICIAL_ALTAR_BLACKSTONE_PRESSURE_PLATE".equals(SlimefunBlocks.idAt(level, p))) return p;
        }
        return null;
    }
}
