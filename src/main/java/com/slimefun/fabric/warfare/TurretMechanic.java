package com.slimefun.fabric.warfare;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.mechanics.Mechanic;
import com.slimefun.fabric.storage.SlimefunStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class TurretMechanic implements Mechanic {
    @Override
    public void tick(ServerLevel level, BlockPos pos) {
        if (level.getGameTime() % 20 != 0) return;

        ItemStack turret = SlimefunStorage.getMachineState(level, pos);
        if (turret == null || !turret.is(SlimefunItems.TURRET_BASIC)) return;

        AABB range = new AABB(pos).inflate(15);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, range, e -> e.isAlive() && !e.isSpectator());

        for (LivingEntity target : targets) {
            if (target.getType().getCategory().isFriendly()) continue;

            Arrow arrow = new Arrow(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
            arrow.shoot(target.getX() - pos.getX(), target.getY() - pos.getY(), target.getZ() - pos.getZ(), 1.5F, 0.0F);
            arrow.setBaseDamage(4.0);
            level.addFreshEntity(arrow);
            break;
        }
    }
}