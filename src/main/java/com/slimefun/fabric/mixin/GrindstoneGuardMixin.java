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

/** Grindstones produce no result from slimefun items. */
@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneGuardMixin {

    @Shadow
    private Container repairSlots;

    @Shadow
    private Container resultSlots;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void slimefun$blockSlimefunInputs(CallbackInfo ci) {
        if (VanillaCraftingGuard.anyBlocked(repairSlots)) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
