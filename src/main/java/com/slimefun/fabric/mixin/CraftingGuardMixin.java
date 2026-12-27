package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla crafting (table, player grid, crafter block, recipe book) ignores
 * inputs containing slimefun items that are not workbench-usable.
 */
@Mixin(RecipeManager.class)
public abstract class CraftingGuardMixin {

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;"
            + "Lnet/minecraft/world/item/crafting/RecipeInput;"
            + "Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void slimefun$noSlimefunCrafts(
            RecipeType<T> type, I input, Level level,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        if (slimefun$blocked(input)) {
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;"
            + "Lnet/minecraft/world/item/crafting/RecipeInput;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void slimefun$noCachedSlimefunCrafts(
            RecipeType<T> type, I input, Level level, RecipeHolder<T> cached,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        if (slimefun$blocked(input)) {
            cir.setReturnValue(Optional.empty());
        }
    }

    private static boolean slimefun$blocked(RecipeInput input) {
        if (input instanceof SmithingRecipeInput smithing) {
            return VanillaCraftingGuard.blockedInSmithing(smithing.template(), smithing.addition());
        }
        if (input instanceof CraftingInput ci) {
            for (ItemStack stack : ci.items()) {
                if (VanillaCraftingGuard.blockedInCrafting(stack)) {
                    return true;
                }
            }
        } else {
            for (int i = 0; i < input.size(); i++) {
                if (VanillaCraftingGuard.blockedInStation(input.getItem(i))) {
                    return true;
                }
            }
        }
        return false;
    }
}
