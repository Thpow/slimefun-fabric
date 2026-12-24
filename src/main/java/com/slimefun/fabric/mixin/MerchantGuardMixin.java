package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationTrades;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slimefun items cannot be placed into a merchant's trade-payment slots
 * (SF4 VillagerTradingListener); SYNTHETIC_EMERALD is the upstream exemption.
 */
@Mixin(MerchantContainer.class)
public abstract class MerchantGuardMixin {

    @Shadow @Final private Merchant merchant;

    @Inject(method = "getItem", at = @At("RETURN"), cancellable = true)
    private void slimefun$hideBannedCultivationResult(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot == 2 && merchant.getTradingPlayer() instanceof ServerPlayer player
                && CultivationTrades.isDisabledResult(player.level().getServer(), cir.getReturnValue())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void slimefun$noSlimefunTradeItems(int slot, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        String id = SlimefunItems.idOf(stack);
        if (id != null && !"SYNTHETIC_EMERALD".equals(id)) {
            cir.setReturnValue(false);
        }
    }
}
