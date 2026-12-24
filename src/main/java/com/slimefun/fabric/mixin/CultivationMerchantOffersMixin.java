package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.slimefun.fabric.CultivationTrades;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractVillager.class)
public abstract class CultivationMerchantOffersMixin {
    @Unique
    private boolean slimefun$gettingOffers;

    @WrapMethod(method = "getOffers")
    private MerchantOffers slimefun$appendCultivationOffers(Operation<MerchantOffers> original) {
        if (slimefun$gettingOffers) {
            return original.call();
        }
        slimefun$gettingOffers = true;
        try {
            MerchantOffers offers = original.call();
            CultivationTrades.appendOffers((AbstractVillager) (Object) this, offers);
            return offers;
        } finally {
            slimefun$gettingOffers = false;
        }
    }
}
