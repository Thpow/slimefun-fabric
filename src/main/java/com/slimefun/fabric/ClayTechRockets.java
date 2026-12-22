package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.Machines;

public class ClayTechRockets implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register Launch Pad controller logic
        Machines.register("LAUNCH_PAD_CONTROLLER", (block, player) -> {
            // Logic for rocket launch sequence
            return true;
        });
    }
}