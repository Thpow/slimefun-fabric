package com.slimefun.fabric.mixin;

import com.slimefun.fabric.item.Tools;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies ExplosiveBow / IcyBow effects when a tagged arrow hits an entity. */
@Mixin(AbstractArrow.class)
public abstract class SlimefunArrowMixin {

    @Inject(method = "onHitEntity", at = @At("TAIL"))
    private void slimefun$onArrowHit(EntityHitResult result, CallbackInfo ci) {
        Tools.onArrowHit((AbstractArrow) (Object) this, result.getEntity());
    }
}
