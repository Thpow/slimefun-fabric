package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationFood.DancingAllay;
import net.minecraft.world.entity.animal.allay.Allay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Allay.class)
public abstract class CultivationAllayDanceMixin implements DancingAllay {
    @Unique
    private boolean slimefun$forceDancing;

    @Override
    public void slimefun$startDancing() {
        slimefun$forceDancing = true;
        ((Allay) (Object) this).setDancing(true);
    }

    @Inject(method = "shouldStopDancing", at = @At("HEAD"), cancellable = true)
    private void slimefun$keepDancing(CallbackInfoReturnable<Boolean> cir) {
        if (slimefun$forceDancing) {
            cir.setReturnValue(false);
        }
    }
}
