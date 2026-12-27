package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneGuardMixin {

    @Shadow
    private Container repairSlots;

    @Shadow
    private Container resultSlots;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void slimefun$guardInputs(CallbackInfo ci) {
        if (VanillaCraftingGuard.blockedInGrindstone(
                repairSlots.getItem(GrindstoneMenu.INPUT_SLOT),
                repairSlots.getItem(GrindstoneMenu.ADDITIONAL_SLOT))) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
