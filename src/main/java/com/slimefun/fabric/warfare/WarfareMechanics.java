package com.slimefun.fabric.warfare;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.mechanics.Mechanics;
import net.fabricmc.api.ModInitializer;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public class WarfareMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        Machines.registerMultiblock("MISSILE_LAUNCHER", (player, blockPos) -> {
            ItemStack held = player.getMainHandItem();
            if (SlimefunItems.idOf(held).equals("WARFARE_MISSILE")) {
                launchMissile(player.serverLevel(), blockPos.above());
                held.shrink(1);
                return true;
            }
            return false;
        });
    }

    private void launchMissile(ServerLevel level, BlockPos pos) {
        LargeFireball fireball = new LargeFireball(level, pos.getX(), pos.getY(), pos.getZ(), 0, 1, 0, 1);
        fireball.explosionPower = 3;
        level.addFreshEntity(fireball);
    }
}