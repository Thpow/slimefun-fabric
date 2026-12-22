package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class RocketMechanic {
    public static boolean launchRocket(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.IRON_BLOCK)) {
            level.destroyBlock(pos, false);
            return true;
        }
        return false;
    }
}