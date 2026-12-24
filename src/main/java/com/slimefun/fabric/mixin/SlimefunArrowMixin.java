package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.slimefun.fabric.item.Tools;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies ExplosiveBow / IcyBow effects when a tagged arrow hits an entity. */
@Mixin(AbstractArrow.class)
public abstract class SlimefunArrowMixin {

    @WrapOperation(method = "onHitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean slimefun$captureBlock(Entity target, DamageSource source, float damage,
            Operation<Boolean> original, @Share("blocked") LocalBooleanRef blocked) {
        boolean blocking = target instanceof Player player && player.isBlocking();
        boolean hurt = original.call(target, source, damage);
        blocked.set(blocking && !hurt);
        return hurt;
    }

    @Inject(method = "onHitEntity", at = @At("TAIL"))
    private void slimefun$onArrowHit(EntityHitResult result, CallbackInfo ci,
            @Share("blocked") LocalBooleanRef blocked) {
        Tools.onArrowHit((AbstractArrow) (Object) this, result.getEntity(), blocked.get());
    }
}
