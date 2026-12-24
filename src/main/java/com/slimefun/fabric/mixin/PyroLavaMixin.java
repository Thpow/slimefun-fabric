package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Warfare;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lava combustion of dropped Pyro Powder. */
@Mixin(Entity.class)
public abstract class PyroLavaMixin {

    @Inject(method = "lavaIgnite", at = @At("HEAD"))
    private void slimefun$pyroCombust(CallbackInfo ci) {
        Warfare.onCombustByBlock((Entity) (Object) this);
    }
}
