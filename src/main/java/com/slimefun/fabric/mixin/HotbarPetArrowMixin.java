package com.slimefun.fabric.mixin;

import com.slimefun.fabric.HotbarPetMechanics;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Upstream HotbarPets ProjectileListener: the Shulker Pet arrow vanishes on impact. */
@Mixin(AbstractArrow.class)
public abstract class HotbarPetArrowMixin {

    @Inject(method = "onHitBlock", at = @At("RETURN"))
    private void slimefun$removeAfterBlock(BlockHitResult hit, CallbackInfo ci) {
        slimefun$removePetArrow();
    }

    @Inject(method = "onHitEntity", at = @At("RETURN"))
    private void slimefun$removeAfterEntity(EntityHitResult hit, CallbackInfo ci) {
        slimefun$removePetArrow();
    }

    private void slimefun$removePetArrow() {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (arrow.entityTags().contains(HotbarPetMechanics.PROJECTILE_TAG)) {
            arrow.discard();
        }
    }
}
