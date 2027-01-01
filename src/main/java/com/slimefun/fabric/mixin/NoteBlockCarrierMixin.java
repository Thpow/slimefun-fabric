package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NoteBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Polymer-carrier protection: slimefun machines render through unused note_block
 * states. Vanilla note tuning / redstone powering must never alter those states,
 * so every interaction and neighbor update at a registered machine position is
 * swallowed here.
 */
@Mixin(NoteBlock.class)
public abstract class NoteBlockCarrierMixin {

    private static boolean slimefun$carrierAt(Level level, BlockPos pos) {
        if (level.isClientSide()) return false;
        var server = level.getServer();
        if (server == null) return false;
        String dim = level.dimension().identifier().toString();
        return !SlimefunStorage.get(server).blockId(dim, pos.getX(), pos.getY(), pos.getZ()).isEmpty();
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void slimefun$noTune(net.minecraft.world.level.block.state.BlockState state, Level level, BlockPos pos,
                                 net.minecraft.world.entity.player.Player player,
                                 net.minecraft.world.phys.BlockHitResult hit,
                                 CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        if (slimefun$carrierAt(level, pos)) {
            cir.setReturnValue(net.minecraft.world.InteractionResult.PASS);
        }
    }

    /** Vanilla re-syncs a note block's instrument to the block below whenever a
     *  shape update arrives along the Y axis (block placed/broken/changed above or
     *  below). At machine positions that would repaint the carrier — a machine
     *  stacked on another takes on whatever instrument the lower block implies. */
    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void slimefun$noInstrumentResync(net.minecraft.world.level.block.state.BlockState state,
                                             net.minecraft.world.level.LevelReader level,
                                             net.minecraft.world.level.ScheduledTickAccess ticks,
                                             BlockPos pos, net.minecraft.core.Direction direction,
                                             BlockPos neighborPos,
                                             net.minecraft.world.level.block.state.BlockState neighborState,
                                             net.minecraft.util.RandomSource random,
                                             CallbackInfoReturnable<net.minecraft.world.level.block.state.BlockState> cir) {
        if (level instanceof Level realLevel && slimefun$carrierAt(realLevel, pos)) {
            cir.setReturnValue(state);
        }
    }

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void slimefun$noPower(net.minecraft.world.level.block.state.BlockState state, Level level, BlockPos pos,
                                  net.minecraft.world.level.block.Block block,
                                  net.minecraft.world.level.redstone.Orientation orientation, boolean moved,
                                  CallbackInfo ci) {
        if (slimefun$carrierAt(level, pos)) {
            ci.cancel();
        }
    }
}
