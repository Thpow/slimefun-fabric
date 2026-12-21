package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slimefun items cannot be placed in brewing stands (hoppers included). */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandGuardMixin {

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void slimefun$noSlimefunIngredients(int slot, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (VanillaCraftingGuard.blockedInStation(stack)) {
            cir.setReturnValue(false);
        }
    }
}
