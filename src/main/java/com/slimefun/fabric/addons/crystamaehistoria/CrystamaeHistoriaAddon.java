package com.slimefun.fabric.addons.crystamaehistoria;

import com.slimefun.fabric.SlimefunAddon;
import net.fabricmc.api.ModInitializer;

public class CrystamaeHistoriaAddon implements SlimefunAddon, ModInitializer {
    @Override
    public void onInitialize() {
        // Registration is handled by SlimefunData loading JSON files
        // This addon is manually invoked from SlimefunMod.onInitialize
    }

    @Override
    public String getAddonId() {
        return "crystamaehistoria";
    }

    @Override
    public String getAddonName() {
        return "Crystamae Historia";
    }
}