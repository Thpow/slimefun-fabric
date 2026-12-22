package com.slimefun.fabric.blockentity;

import com.slimepowered.slimefun4.api.blockentity.SlimefunBlockEntity;
import com.slimepowered.slimefun4.api.registries.SlimefunBlocks;
import com.slimepowered.slimefun4.blockentity.SlimefunTileEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.*;

import java.util.HashMap;
import java.util.Map;

public class CosmicCauldronBlockEntity extends SlimefunTileEntity {
    private final Map<Integer, ItemStack> inputSlots = new HashMap<>();
    private final Map<Integer, ItemStack> outputSlots = new HashMap<>();
    private int brewTime = 0;

    public CosmicCauldronBlockEntity(BlockEntityType<?> type, net.minecraft.world.level.Level level, net.minecraft.util.BlockPos pos, BlockState state) {
        super(type, level, pos, state);
    }

    public static void register() {
        BlockEntityType<CosmicCauldronBlockEntity> type = ModBlocks.COSMIC_CAULDRON.asBlockEntityType();
        SlimefunBlocks.registerBlockEntity(type);
    }

    @Override
    public void onUpdate() {
        if (brewTime > 0) {
            brewTime--;
            if (brewTime == 0) {
                brewRecipe();
            }
        }
    }

    private void brewRecipe() {
        // Find matching recipe
        for (var recipe : Slimefun.getRecipeManager().getRecipes("cosmic_cauldron")) {
            if (matchesRecipe(recipe)) {
                // Consume inputs
                for (int i = 0; i < 3; i++) {
                    inputSlots.remove(i);
                }
                // Produce output
                outputSlots.put(0, recipe.getOutput().copy());
                brewTime = 0;
                return;
            }
        }
    }

    private boolean matchesRecipe(com.slimepowered.slimefun4.api.recipes.MachineRecipe recipe) {
        // Check if inputs match
        ItemStack[] inputs = new ItemStack[3];
        for (int i = 0; i < 3; i++) {
            inputs[i] = inputSlots.getOrDefault(i, ItemStack.EMPTY);
        }
        return recipe.getInput(0).isEqual(inputs[0]) &&
               recipe.getInput(1).isEqual(inputs[1]) &&
               recipe.getInput(2).isEqual(inputs[2]);
    }
}