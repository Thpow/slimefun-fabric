package com.slimefun.fabric.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Upstream GeneralEntityEventListener#onChangeTarget: a piglin tagged by the
 * gold/sing-gold links trait never targets the player who calmed it.
 */
@Mixin(net.minecraft.world.entity.Mob.class)
public abstract class TinkerHappyPiglinMixin {

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void slimefun$happyPiglinNoTarget(LivingEntity target, CallbackInfo ci) {
        if ((Object) this instanceof Piglin piglin && target != null) {
            String tag = "slimefun_happy_piglin_" + target.getUUID();
            if (piglin.entityTags().contains(tag)) {
                ci.cancel();
            }
        }
    }
}
