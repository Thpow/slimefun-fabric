package com.slimefun.fabric.alchimiavitae;

import com.slimefun.fabric.SlimefunAddon;
import com.slimefun.fabric.crafting.Machines;
import net.fabricmc.api.ModInitializer;

public class EssenceExtractor implements ModInitializer {
    @Override
    public void onInitialize() {
        Machines.register("ESSENCE_EXTRACTOR", (player, block, item) -> {
            // Logic for essence extraction
            return true;
        });
    }
}