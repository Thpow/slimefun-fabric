package com.slimefun.fabric.claytech;

import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.Mechanic;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public class RocketLaunchpad implements SlimefunAddon, Mechanic {
    @Override
    public void onEnable() {
        // Register mechanic logic
    }

    public static void launch(Level level, BlockPos pos) {
        // Logic for launching rocket
    }
}