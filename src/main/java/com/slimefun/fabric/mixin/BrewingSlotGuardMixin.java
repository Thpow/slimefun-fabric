package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slimefun items cannot be placed in brewing stand slots through the GUI. */
@Mixin(targets = {
        "net.minecraft.world.inventory.BrewingStandMenu$IngredientsSlot",
        "net.minecraft.world.inventory.BrewingStandMenu$FuelSlot",
        "net.minecraft.world.inventory.BrewingStandMenu$PotionSlot"})
public abstract class BrewingSlotGuardMixin {

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void slimefun$noSlimefunSlots(ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (VanillaCraftingGuard.blockedInStation(stack)) {
            cir.setReturnValue(false);
        }
    }
}
