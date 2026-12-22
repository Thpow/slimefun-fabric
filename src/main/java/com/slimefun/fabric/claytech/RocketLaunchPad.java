package com.slimefun.fabric.claytech;

import com.slimefun.fabric.SlimefunAddon;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class RocketLaunchPad implements SlimefunAddon {
    @Override
    public void onInitialize() {
        // Logic for rocket launch pad multiblock detection
    }

    public static boolean isValidStructure(Level level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.OBSIDIAN);
    }
}