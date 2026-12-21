package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cartography tables produce no result from slimefun items. */
@Mixin(CartographyTableMenu.class)
public abstract class CartographyGuardMixin {

    @Shadow
    public Container container;

    @Shadow
    private ResultContainer resultContainer;

    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void slimefun$blockSlimefunInputs(ItemStack map, ItemStack item, ItemStack result,
            CallbackInfo ci) {
        if (VanillaCraftingGuard.anyBlocked(container)) {
            resultContainer.setItem(0, ItemStack.EMPTY);
            ci.cancel();
        }
    }
}
