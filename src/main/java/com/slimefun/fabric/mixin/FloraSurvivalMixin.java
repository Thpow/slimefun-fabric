package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slimefun flora is planted explicitly on slimefun-valid soil (e.g. farmland
 *  for sapling-base bushes) that vanilla survival rules reject — without this
 *  the plant pops off on the first neighbor update. Growth/harvest is driven
 *  server-side, so sf-registered flora never pops. Targets the public state
 *  entry point so every block class (saplings, crops, stems) is covered. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class FloraSurvivalMixin {
    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
    private void slimefun$floraSurvives(LevelReader reader, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (reader instanceof Level level && SlimefunBlocks.idAt(level, pos) != null) {
            cir.setReturnValue(true);
        }
    }
}
