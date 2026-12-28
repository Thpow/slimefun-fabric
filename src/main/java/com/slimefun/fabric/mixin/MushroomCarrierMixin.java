package com.slimefun.fabric.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Protects slimefun mushroom multipart carrier states from vanilla's face
 * recomputation: HugeMushroomBlock.updateShape permanently rewrites the face
 * toward any adjacent same-type mushroom block to false, which would corrupt
 * adjacent carrier blocks (casing walls). Vanilla states keep vanilla
 * behaviour — only exact slimefun-allocated carrier states are frozen.
 *
 * WIRING: this mixin must be listed in slimefun.mixins.json (integrator-owned).
 * Until it is, MushroomCarrierGuard reasserts corrupted states within a few
 * ticks as a fallback.
 */
@Mixin(HugeMushroomBlock.class)
public abstract class MushroomCarrierMixin {

    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void slimefun$protectCarrierStates(BlockState state, LevelReader level,
            ScheduledTickAccess tickAccess, BlockPos pos, Direction direction,
            BlockPos neighborPos, BlockState neighborState, RandomSource random,
            CallbackInfoReturnable<BlockState> cir) {
        if (com.slimefun.fabric.horizons.MushroomCarrierGuard.isCarrierState(state)) {
            cir.setReturnValue(state);
        }
    }
}
