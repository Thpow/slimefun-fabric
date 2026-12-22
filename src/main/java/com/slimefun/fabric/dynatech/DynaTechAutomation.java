package com.slimefun.fabric.dynatech;

import com.slimefun.fabric.SlimefunAddon;
import com.slimefun.fabric.Mechanics;
import net.fabricmc.api.ModInitializer;

public class DynaTechAutomation implements ModInitializer, SlimefunAddon {
    @Override
    public void onInitialize() {
        // Register Auto-Crafter and Item Filter logic
        Mechanics.register("auto_crafter", (block, player, stack) -> {
            // Logic for Auto-Crafter interaction
            return true;
        });
        Mechanics.register("item_filter", (block, player, stack) -> {
            // Logic for Item Filter interaction
            return true;
        });
    }

    @Override
    public String getAddonName() {
        return "DynaTech";
    }
}