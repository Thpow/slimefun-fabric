package com.slimefun.fabric.mixin;

import com.slimefun.fabric.ExoticTrees;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces only final tree generation for tracked ExoticGarden saplings. */
@Mixin(SaplingBlock.class)
public abstract class ExoticTreesSaplingMixin {

    @Inject(method = "advanceTree", at = @At("HEAD"), cancellable = true)
    private void slimefun$growExoticTree(ServerLevel level, BlockPos pos,
            BlockState state, RandomSource random, CallbackInfo ci) {
        if (ExoticTrees.growTracked(level, pos, state, random)
                || com.slimefun.fabric.CultivationTrees.growTracked(level, pos, state, random)) {
            ci.cancel();
        }
    }
}
