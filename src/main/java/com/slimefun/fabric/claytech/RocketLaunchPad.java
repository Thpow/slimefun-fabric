package com.slimefun.fabric.claytech;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.Mechanics;

public class RocketLaunchPad implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register rocket launch pad logic
        Mechanics.register("rocket_launch_pad", (block, player, item) -> {
            // Logic for launching rocket
            return true;
        });
    }
}