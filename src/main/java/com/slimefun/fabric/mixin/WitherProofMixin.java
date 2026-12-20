package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wither-proof blocks cannot be destroyed by any explosion. */
@Mixin(ExplosionDamageCalculator.class)
public abstract class WitherProofMixin {

    @Inject(method = "shouldBlockExplode", at = @At("HEAD"), cancellable = true)
    private void slimefun$witherProof(Explosion explosion, BlockGetter level, BlockPos pos,
            BlockState state, float power, CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof net.minecraft.server.level.ServerLevel l) {
            String sfId = SlimefunStorage.get(l.getServer()).idAt(
                    l.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
            if ("WITHER_PROOF_OBSIDIAN".equals(sfId) || "WITHER_PROOF_GLASS".equals(sfId)) {
                cir.setReturnValue(false);
            }
        }
    }
}
