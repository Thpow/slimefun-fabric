package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import java.util.List;

public class WarfareMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register tick handler for turrets
        SlimefunBlocks.registerTickable("SENTRY_TURRET", (level, pos, state) -> {
            if (level.getGameTime() % 20 != 0) return;
            
            if (level.getBlockEntity(pos) instanceof DispenserBlockEntity dispenser) {
                for (int i = 0; i < dispenser.getContainerSize(); i++) {
                    ItemStack stack = dispenser.getItem(i);
                    if (stack.is(SlimefunItems.idOf("TURRET_AMMO"))) {
                        List<Monster> targets = level.getEntitiesOfClass(Monster.class, 
                            new net.minecraft.world.phys.AABB(pos).inflate(15));
                        
                        if (!targets.isEmpty()) {
                            LivingEntity target = targets.get(0);
                            fireArrow(level, pos, target);
                            stack.shrink(1);
                            break;
                        }
                    }
                }
            }
        });
    }

    private void fireArrow(ServerLevel level, BlockPos pos, LivingEntity target) {
        Arrow arrow = new Arrow(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
        arrow.shoot(target.getX() - pos.getX(), target.getY() - pos.getY(), target.getZ() - pos.getZ(), 1.5F, 0.0F);
        level.addFreshEntity(arrow);
    }
}