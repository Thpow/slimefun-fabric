package com.slimefun.fabric.mixin;

import com.slimefun.fabric.ExoticTrees;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs ExoticGarden fruit/sapling decay handling before vanilla leaf decay. */
@Mixin(LeavesBlock.class)
public abstract class ExoticTreesLeavesMixin {

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void slimefun$exoticLeafDecay(BlockState state, ServerLevel level,
            BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (ExoticTrees.handleLeafDecay(level, pos, state)) {
            ci.cancel();
        }
    }
}
