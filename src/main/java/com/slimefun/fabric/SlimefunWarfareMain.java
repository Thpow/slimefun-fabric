package com.slimefun.fabric;

import slimefun4.api.SlimefunAddon;

public class SlimefunWarfareMain implements SlimefunAddon {
    @Override
    public void onInitialize() {
        Items.register();
        Recipes.register();
        Machines.register();
    }
}