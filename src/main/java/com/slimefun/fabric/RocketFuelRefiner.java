package com.slimefun.fabric;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.slimefun.fabric.api.SlimefunAddon;

public class RocketFuelRefiner implements SlimefunAddon {
    @Override
    public void onInitialize() {
        // Logic for refining fuel
    }

    public static ItemStack refine(ItemStack input) {
        if (input.is(Items.COAL)) {
            return new ItemStack(Items.BLAZE_POWDER, 1);
        }
        return ItemStack.EMPTY;
    }
}