package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.SlimefunRecipes;

public class RocketFuelRefiner implements ModInitializer {
    @Override
    public void onInitialize() {
        // Registering the custom recipe type for the Rocket Fuel Refiner
        SlimefunRecipes.registerType("ROCKET_FUEL_REFINING", "Rocket Fuel Refining");
    }
}