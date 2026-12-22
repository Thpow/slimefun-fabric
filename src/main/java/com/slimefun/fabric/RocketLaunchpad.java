package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class RocketLaunchPad implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register rocket launch logic
    }

    public static void launch(Level level, BlockPos pos) {
        if (level.getBlockState(pos.above()).is(Blocks.IRON_BLOCK)) {
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
            // Logic for rocket entity spawning
        }
    }
}