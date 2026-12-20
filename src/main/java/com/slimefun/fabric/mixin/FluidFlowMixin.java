package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fluids cannot flow into a slimefun block's position (SF4
 * BlockPhysicsListener cancels liquid flow into slimefun-tracked blocks such
 * as machine heads).
 */
@Mixin(FlowingFluid.class)
public abstract class FluidFlowMixin {

    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void slimefun$blockFluid(LevelAccessor level, BlockPos pos, BlockState state,
            Direction direction, FluidState fluidState, CallbackInfo ci) {
        if (level instanceof Level l && SlimefunBlocks.idAt(l, pos) != null) {
            ci.cancel();
        }
    }
}
