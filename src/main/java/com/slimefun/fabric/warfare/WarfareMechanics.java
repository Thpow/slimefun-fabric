package com.slimefun.fabric.warfare;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.mechanics.Mechanics;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;

public class WarfareMechanics implements SlimefunAddon {

    @Override
    public void onInitialize() {
        Mechanics.register("warfare_turret", (block, player) -> {
            Level level = block.getLevel();
            BlockPos pos = block.getPos();
            level.getEntitiesOfClass(Monster.class, new net.minecraft.world.phys.AABB(pos).inflate(10.0)).stream().findFirst().ifPresent(target -> {
                level.explode(null, target.getX(), target.getY(), target.getZ(), 2.0f, Level.ExplosionInteraction.TNT);
            });
        });

        Mechanics.register("warfare_tank", (block, player) -> {
            // Tank movement logic: simple forward thrust
            player.push(player.getLookAngle().x * 0.5, 0.1, player.getLookAngle().z * 0.5);
        });
    }
}