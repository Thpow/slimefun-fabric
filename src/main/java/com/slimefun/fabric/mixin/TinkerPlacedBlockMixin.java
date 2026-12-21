package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerPlacedBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Upstream BlockPlaceListener: player-placed blocks are tracked so breaking
 *  them does not fire Tinker's block-break traits or grant experience
 *  (prevents place-break farming). Crops are exempt upstream because their
 *  growth state is checked at break time instead. */
@Mixin(BlockItem.class)
public abstract class TinkerPlacedBlockMixin {

    @Inject(method = "place", at = @At("RETURN"))
    private void slimefun$trackPlacedBlock(BlockPlaceContext context,
            CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (!cir.getReturnValue().consumesAction()) {
            return;
        }
        var state = context.getLevel().getBlockState(context.getClickedPos());
        if (state.getBlock() instanceof net.minecraft.world.level.block.CropBlock) {
            return;
        }
        TinkerPlacedBlocks.mark(context.getLevel(), context.getClickedPos());
    }
}
