package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.crafting.Machines;

public class RocketFuelRefiner implements ModInitializer, SlimefunAddon {
    @Override
    public void onInitialize() {
        // Registering the Rocket Fuel Refiner machine logic
        // This machine processes raw clay into rocket fuel
        Machines.registerMachine("ROCKET_FUEL_REFINER", (block, player) -> {
            // Logic for fuel refinement
            return true;
        });
    }

    @Override
    public String getAuthor() {
        return "ClayTechTeam";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }
}