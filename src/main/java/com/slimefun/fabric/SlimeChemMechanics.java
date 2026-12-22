package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.Machines;

public class SlimeChemMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        // Register Chemical Reactor as a multiblock machine
        Machines.registerMultiblock("CHEMICAL_REACTOR", new int[]{3, 3, 3});
    }
}