package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.items.SlimefunItems;

public class SlimeChem implements ModInitializer {
    @Override
    public void onInitialize() {
        // Registering SlimeChem specific machine logic if required by the engine
        // Currently utilizing generic ELECTRIC_MACHINE type via slimechem.json
    }
}