package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.still.StillSiddhi;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.FarmlandBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rank 2 (Sweeper) passive: no trampling of farmland. Cancels the soil conversion
 * only for still-path players of rank 2+; the landing itself is untouched.
 * INTEGRATOR WIRING: this mixin must be listed in {@code slimefun.mixins.json} —
 * it is inert until then.
 */
@Mixin(FarmlandBlock.class)
public abstract class StillTrampleMixin {

    @Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
    private void slimefun$stillNoTrample(Entity entity,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && level != null && level.getServer() != null) {
            if (StillSiddhi.effectiveRank(player, SlimefunStorage.get(level.getServer())) >= 2) {
                ci.cancel();
            }
        }
    }
}
