package com.slimefun.fabric.claytech;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.mechanics.Mechanics;

public class RocketLaunchController implements ModInitializer {
    @Override
    public void onInitialize() {
        Mechanics.register("rocket_launch", (block, player, item) -> {
            // Logic for rocket launch parity
            return true;
        });
    }
}