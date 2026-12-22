package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.mechanics.Mechanics;

public class AlchimiaVitaePlants implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register plant mechanics for AlchimiaVitae
        Mechanics.registerPlant("ESSENCE_SEED_LIFE", "ESSENCE_LIFE");
        Mechanics.registerPlant("ESSENCE_SEED_DEATH", "ESSENCE_DEATH");
    }
}