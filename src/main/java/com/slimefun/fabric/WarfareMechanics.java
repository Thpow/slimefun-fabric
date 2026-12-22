package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.mechanics.Mechanics;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class WarfareMechanics {
    public static void init() {
        Machines.register("WARFARE_MUNITIONS_FACTORY", (helper, pos, player) -> {
            // Munitions Factory logic: standard multiblock interaction
            return true;
        });

        Mechanics.registerUse("WARFARE_GRENADE", (stack, player) -> {
            Level level = player.level();
            if (!level.isClientSide) {
                GrenadeEntity grenade = new GrenadeEntity(level, player);
                grenade.setItem(stack);
                grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
                level.addFreshEntity(grenade);
                stack.shrink(1);
            }
            return true;
        });
    }

    public static class GrenadeEntity extends ThrowableItemProjectile {
        public GrenadeEntity(Level level, Player player) {
            super(EntityType.SNOWBALL, player, level);
        }

        @Override
        protected void onHit(net.minecraft.world.phys.HitResult result) {
            super.onHit(result);
            if (!level().isClientSide) {
                level().explode(this, getX(), getY(), getZ(), 3.0F, Level.ExplosionInteraction.TNT);
                discard();
            }
        }

        @Override
        protected net.minecraft.world.item.Item getDefaultItem() {
            return net.minecraft.world.item.Items.IRON_INGOT;
        }
    }
}