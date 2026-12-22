package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import com.slimefun.fabric.api.SlimefunAddon;

public class RocketLaunchpad implements SlimefunAddon {
    @Override
    public void onInitialize() {
        // Register multiblock logic for the launchpad
        // Logic: Check for 3x3 base of iron blocks, center obsidian
    }

    public static boolean isLaunchpadValid(Level level, BlockPos pos) {
        // Implementation of multiblock validation logic
        return level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.OBSIDIAN);
    }
}