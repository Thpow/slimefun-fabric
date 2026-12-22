package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.Machines;

public class RocketFuelRefiner implements ModInitializer {
    @Override
    public void onInitialize() {
        // Logic for Rocket Fuel Refiner behavior
        // Wiring: Registering machine interaction handler
        Machines.registerMachine("ROCKET_FUEL_REFINER", (block, player) -> {
            // Implementation of fuel refinement logic
        });
    }
}