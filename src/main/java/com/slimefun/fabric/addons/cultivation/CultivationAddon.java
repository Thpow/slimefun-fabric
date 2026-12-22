package com.slimefun.fabric.addons.cultivation;

import com.slimefun.fabric.SlimefunAddon;
import net.fabricmc.api.ModInitializer;

public class CultivationAddon implements ModInitializer, SlimefunAddon {
    @Override
    public void onInitialize() {
        // Cultivation mechanics are data-driven via cultivation.json
        // Kitchen multiblock and prep stations are defined in machines.json and recipes
    }

    @Override
    public String getAddonId() {
        return "cultivation";
    }
}
===END FILE===

Let me check the upstream repository to understand what's missing in the cultivation kitchen processing chain.
