package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

public class ClayTechRocketManager implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register rocket launch logic
    }

    public static void launchRocket(ServerLevel level, BlockPos pos) {
        // Implementation of rocket launch sequence
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }
}