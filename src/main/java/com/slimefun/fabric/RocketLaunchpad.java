package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.Machines;

public class RocketLaunchPad implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register the machine logic for the Rocket Launch Pad
        Machines.register("ROCKET_LAUNCH_PAD", (block, player) -> {
            // Logic for rocket launch pad interaction
            return true;
        });
    }
}