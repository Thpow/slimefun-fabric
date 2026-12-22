package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.api.SlimefunAddon;

public class RocketLauncher implements ModInitializer, SlimefunAddon {
    @Override
    public void onInitialize() {
        // Register rocket launch logic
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