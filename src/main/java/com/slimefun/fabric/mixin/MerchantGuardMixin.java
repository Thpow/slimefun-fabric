package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slimefun items cannot be placed into a merchant's trade-payment slots
 * (SF4 VillagerTradingListener); SYNTHETIC_EMERALD is the upstream exemption.
 */
@Mixin(MerchantContainer.class)
public abstract class MerchantGuardMixin {

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void slimefun$noSlimefunTradeItems(int slot, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        String id = SlimefunItems.idOf(stack);
        if (id != null && !"SYNTHETIC_EMERALD".equals(id)) {
            cir.setReturnValue(false);
        }
    }
}
