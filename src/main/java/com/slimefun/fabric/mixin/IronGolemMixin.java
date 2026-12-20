package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slimefun iron-ingot items cannot heal iron golems (SF4 IronGolemListener). */
@Mixin(IronGolem.class)
public abstract class IronGolemMixin {

    @Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
    private void slimefun$noSlimefunIronHeal(Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (SlimefunItems.idOf(player.getItemInHand(hand)) != null) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
