package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A bucket can never be emptied onto a slimefun block's position: SF4's
 * BlockPhysicsListener cancels PlayerBucketEmptyEvent and DispenserListener
 * cancels dispenser bucket dispensing in that case. Dispensers call
 * {@code emptyContents} with a null entity, so this hook covers both paths —
 * the bucket simply stays full.
 */
@Mixin(BucketItem.class)
public abstract class DispenserBucketMixin {

    @Inject(method = "emptyContents", at = @At("HEAD"), cancellable = true)
    private void slimefun$noBucketOnSfBlock(LivingEntity entity, Level level, BlockPos pos,
            BlockHitResult hitResult, CallbackInfoReturnable<Boolean> cir) {
        if (SlimefunBlocks.idAt(level, pos) != null) {
            cir.setReturnValue(false);
        }
    }
}
