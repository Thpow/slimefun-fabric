package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.api.SlimefunAddon;

public class ClayTechRockets implements ModInitializer, SlimefunAddon {
    @Override
    public void onInitialize() {
        // Register rocket mechanics
        Mechanics.register("claytech_rocket_launchpad", (block, player, stack) -> {
            // Logic for launching rocket
            return true;
        });
        Mechanics.register("claytech_fuel_refiner", (block, player, stack) -> {
            // Logic for refining fuel
            return true;
        });
    }

    @Override
    public String getAddonName() {
        return "ClayTech-Rockets";
    }
}