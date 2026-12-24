package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SupremeGearAbilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class FallFlyingMixin {
    @Inject(method = "setSharedFlag", at = @At("HEAD"))
    private void slimefun$onGlideStopped(int flag, boolean enabled, CallbackInfo ci) {
        if (flag == 7 && !enabled && (Object) this instanceof ServerPlayer player && player.isFallFlying()) {
            SupremeGearAbilities.onGlideStopped(player);
        }
    }
}
