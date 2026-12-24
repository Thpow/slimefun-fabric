package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.CultivationTrades;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slimefun items cannot be used as a merchant's trade payment
 * (SF4 VillagerTradingListener); SYNTHETIC_EMERALD is the upstream exemption.
 */
@Mixin(MerchantContainer.class)
public abstract class MerchantGuardMixin {

    @Shadow @Final private Merchant merchant;

    @Inject(method = "getItem", at = @At("RETURN"), cancellable = true)
    private void slimefun$hideBannedCultivationResult(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot == 2 && slimefun$isBannedResult(cir.getReturnValue())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "getActiveOffer", at = @At("RETURN"), cancellable = true)
    private void slimefun$blockBannedCultivationTrade(CallbackInfoReturnable<MerchantOffer> cir) {
        MerchantOffer offer = cir.getReturnValue();
        if (offer != null && slimefun$isBannedResult(offer.getResult())) {
            cir.setReturnValue(null);
        }
    }

    @Unique
    private boolean slimefun$isBannedResult(ItemStack result) {
        return merchant.getTradingPlayer() instanceof ServerPlayer player
                && CultivationTrades.isDisabledResult(player.level().getServer(), result);
    }

    @WrapOperation(method = "updateSellItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/trading/MerchantOffers;getRecipeFor(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/trading/MerchantOffer;"))
    private MerchantOffer slimefun$noSlimefunTradeItems(MerchantOffers offers, ItemStack first, ItemStack second,
            int selection, Operation<MerchantOffer> original) {
        return slimefun$disallowedPayment(first) || slimefun$disallowedPayment(second)
                ? null : original.call(offers, first, second, selection);
    }

    @Unique
    private static boolean slimefun$disallowedPayment(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && !"SYNTHETIC_EMERALD".equals(id);
    }
}
