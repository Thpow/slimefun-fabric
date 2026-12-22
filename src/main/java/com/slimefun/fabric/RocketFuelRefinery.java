package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.Machines;

public class RocketFuelRefinery implements ModInitializer {
    @Override
    public void onInitialize() {
        Machines.registerMachine("rocket_fuel_refinery", (block, player) -> {
            // Logic for processing fuel
            return true;
        });
    }
}