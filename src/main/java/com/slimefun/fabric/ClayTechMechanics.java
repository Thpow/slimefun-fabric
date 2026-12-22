package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.mechanics.MechanicRegistry;

public class ClayTechMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register custom rocket mechanics
        MechanicRegistry.register("claytech_rocket_launch", (block, player) -> {
            // Logic for rocket launch sequence
            return true;
        });
        MechanicRegistry.register("claytech_fuel_refine", (block, player) -> {
            // Logic for fuel refining
            return true;
        });
    }
}