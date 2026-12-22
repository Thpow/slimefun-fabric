package com.slimefun.fabric.claytech;

import com.slimefun.fabric.api.SlimefunAddon;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public class RocketLauncher implements SlimefunAddon {
    @Override
    public void onEnable() {
        // Logic for rocket launching mechanics
    }

    public static void launchRocket(ServerLevel level, BlockPos pos) {
        // Logic to trigger rocket launch animation and entity spawn
        if (level.getBlockState(pos).is(Blocks.IRON_BLOCK)) {
            level.destroyBlock(pos, false);
        }
    }
}