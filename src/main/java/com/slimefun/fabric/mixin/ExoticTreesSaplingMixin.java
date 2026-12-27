package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationTrees;
import com.slimefun.fabric.ExoticGardenPlants;
import com.slimefun.fabric.ExoticTrees;
import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Routes tracked saplings to Slimefun growth instead of vanilla trees. */
@Mixin(SaplingBlock.class)
public abstract class ExoticTreesSaplingMixin {

    @Inject(method = "advanceTree", at = @At("HEAD"), cancellable = true)
    private void slimefun$growExoticTree(ServerLevel level, BlockPos pos,
            BlockState state, RandomSource random, CallbackInfo ci) {
        if (ExoticTrees.growTracked(level, pos, state, random)
                || CultivationTrees.growTracked(level, pos, state, random)) {
            ci.cancel();
            return;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id != null) {
            if (state.getValue(SaplingBlock.STAGE) == 0
                    && (ExoticTrees.isTreeSapling(id) || CultivationTrees.isTreeSapling(id))) {
                return;
            }
            ExoticGardenPlants.mature(level, pos, id);
            ci.cancel();
        }
    }
}
