package com.slimefun.fabric.fabricrecipe;

import com.slimepowered.slimefun4.api.recipes.MachineRecipe;
import com.slimepowered.slimefun4.fabric.fabricrecipe.serializers.FabricMachineRecipeSerializer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.registries.*;

public class DivineAltarRecipeSerializer extends FabricMachineRecipeSerializer {
    @Override
    public MachineRecipe read(RecipeType type, FriendlyByteBuf buf) {
        MachineRecipe base = super.read(type, buf);
        // Additional divine altar-specific reading if needed
        return base;
    }

    @Override
    public void write(FriendlyByteBuf buf, MachineRecipe recipe) {
        super.write(buf, recipe);
    }
}