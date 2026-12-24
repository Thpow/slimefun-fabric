package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractMinecart.class)
public abstract class ClayTechMinecartSpeedMixin {
    @Inject(method = "getMaxSpeed", at = @At("RETURN"), cancellable = true)
    private void slimefun$claytechRailSpeed(ServerLevel level, CallbackInfoReturnable<Double> cir) {
        var cart = (AbstractMinecart) (Object) this;
        var pos = cart.getCurrentBlockPosOrRailBelow();
        if (level.getBlockState(pos).is(Blocks.POWERED_RAIL)
                && "CT_CLAY_HIGHSPEED_RAILWAY".equals(SlimefunBlocks.idAt(level, pos))) {
            cir.setReturnValue(0.4 * 3);
        }
    }
}
