package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class RocketLaunchPad {
    public static boolean isValidStructure(Level level, BlockPos pos) {
        // Simple multiblock validation: 3x3 base of iron blocks with obsidian in center
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos checkPos = pos.offset(x, 0, z);
                if (x == 0 && z == 0) {
                    if (!level.getBlockState(checkPos).is(Blocks.OBSIDIAN)) return false;
                } else {
                    if (!level.getBlockState(checkPos).is(Blocks.IRON_BLOCK)) return false;
                }
            }
        }
        return true;
    }
}