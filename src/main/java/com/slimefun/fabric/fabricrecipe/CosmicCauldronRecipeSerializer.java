package com.slimefun.fabric.fabricrecipe;

import com.slimepowered.slimefun4.api.recipes.MachineRecipe;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.registries.*;

public class CosmicCauldronRecipeSerializer extends FabricMachineRecipeSerializer {
    @Override
    public MachineRecipe read(RecipeType type, FriendlyByteBuf buf) {
        MachineRecipe base = super.read(type, buf);
        // Additional cosmic cauldron-specific reading if needed
        return base;
    }

    @Override
    public void write(FriendlyByteBuf buf, MachineRecipe recipe) {
        super.write(buf, recipe);
    }
}