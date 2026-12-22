package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class RocketFuelRefiner implements ModInitializer {
    @Override
    public void onInitialize() {
        // Logic for Rocket Fuel Refiner: Converts Coal/Oil to Rocket Fuel
        // Registered via Mechanics engine in claytech.json
    }

    public static boolean isFuel(ItemStack stack) {
        return stack.is(Items.COAL) || stack.is(Items.CHARCOAL);
    }
}