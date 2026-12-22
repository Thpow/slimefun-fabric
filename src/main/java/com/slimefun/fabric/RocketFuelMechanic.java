package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.mechanics.Mechanics;

public class RocketFuelMechanic implements ModInitializer {
    @Override
    public void onInitialize() {
        Mechanics.register("rocket_fuel", (item, context) -> {
            // Logic for rocket fuel consumption
            return true;
        });
    }
}