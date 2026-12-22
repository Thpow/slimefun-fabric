package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public class ClayTechRockets implements ModInitializer {

    @Override
    public void onInitialize() {
        // Register rocket mechanics
        Mechanics.registerInteractAction("LAUNCH_ROCKET", (player, level, pos, stack) -> {
            launchRocket(player, level, pos);
            return true;
        });
    }

    private void launchRocket(Player player, Level level, BlockPos pos) {
        // Upstream behavior: Launch the player upwards if they are standing on the launcher
        if (player.blockPosition().closerThan(pos, 2.0)) {
            player.setDeltaMovement(new Vec3(0, 2.0, 0));
            player.hurtMarked = true;
        }
    }
}