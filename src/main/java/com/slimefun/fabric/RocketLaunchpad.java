package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public class RocketLaunchPad implements ModInitializer {
    @Override
    public void onInitialize() {
        // Registering the rocket launch mechanic logic
        // Wiring: Requires registration in Mechanics.java as a custom handler
    }

    public static void launch(Level level, BlockPos pos) {
        if (level.getBlockState(pos.above()).is(Blocks.AIR)) {
            // Logic for rocket launch sequence
            level.setBlock(pos.above(), Blocks.FIRE.defaultBlockState(), 3);
        }
    }
}