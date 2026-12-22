package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.mechanics.Mechanics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import java.util.List;

public class SlimefunWarfareMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        Mechanics.register("turret", (block, stack, level, pos) -> {
            if (level.getGameTime() % 40 == 0) {
                double range = 15.0;
                List<Entity> targets = level.getEntitiesOfClass(LivingEntity.class, 
                    new net.minecraft.world.phys.AABB(pos).inflate(range));
                for (Entity target : targets) {
                    if (target instanceof LivingEntity living && target != null) {
                        living.hurt(level.damageSources().generic(), 2.0f);
                        break;
                    }
                }
            }
        });
    }
}