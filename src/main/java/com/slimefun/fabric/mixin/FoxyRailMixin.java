package com.slimefun.fabric.mixin;

import com.slimefun.fabric.FoxyTransport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
abstract class FoxyRailMixin extends MinecartBehavior {
    protected FoxyRailMixin(AbstractMinecart cart) {
        super(cart);
    }

    @Inject(method = "getMaxSpeed", at = @At("RETURN"), cancellable = true)
    private void slimefun$boostRailSpeed(ServerLevel level, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(FoxyTransport.railSpeed(level, minecart, cir.getReturnValue()));
    }
}
