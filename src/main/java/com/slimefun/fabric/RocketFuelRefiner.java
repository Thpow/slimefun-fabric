package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class RocketFuelRefiner implements ModInitializer {
    @Override
    public void onInitialize() {
        // Registering the fuel refining recipe
        SlimefunRecipes.register("ROCKET_FUEL_REFINER", 
            new ItemStack(Items.BLAZE_POWDER, 1), 
            new ItemStack(Items.LAVA_BUCKET, 1));
    }
}