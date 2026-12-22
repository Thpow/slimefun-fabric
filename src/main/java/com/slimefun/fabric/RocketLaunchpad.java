package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class RocketLaunchpad {
    public static boolean isValidStructure(Level level, BlockPos pos) {
        // Simple 3x3 check for launchpad base
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                if (!level.getBlockState(pos.offset(x, 0, z)).is(Blocks.IRON_BLOCK)) {
                    return false;
                }
            }
        }
        return true;
    }
}