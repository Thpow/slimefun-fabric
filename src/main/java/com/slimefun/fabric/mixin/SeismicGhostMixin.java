package com.slimefun.fabric.mixin;

import com.slimefun.fabric.FoxyGhostBlocks;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Seismic-axe ghost blocks never land: once the falling block reaches the
 * ground it is removed instead of becoming a placed block (SF4
 * SeismicAxeListener cancels EntityChangeBlockEvent for "seismic_axe" entities).
 */
@Mixin(FallingBlockEntity.class)
public abstract class SeismicGhostMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void slimefun$discardSeismicGhost(CallbackInfo ci) {
        FallingBlockEntity self = (FallingBlockEntity) (Object) this;
        if (!self.level().isClientSide() && FoxyGhostBlocks.isGhost(self)) {
            self.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
            return;
        }
        if (self.entityTags().contains("slimefun:seismic")
                && (self.onGround() || self.tickCount > 60)) {
            self.discard();
        }
    }
}
