package com.slimefun.fabric.horizons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Flips the note-block carrier's {@code powered} property so the resource pack
 * swaps the machine's visual to its {@code _on} (running) model. The vanilla
 * note-block redstone/tuning behavior at machine positions is already cancelled
 * by {@code NoteBlockCarrierMixin}, so the property is exclusively owned here.
 */
public final class CarrierState {
    private CarrierState() {}

    public static void setRunning(Level level, BlockPos pos, boolean running) {
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.NOTE_BLOCK)) {
            return;
        }
        boolean powered = state.getValue(BlockStateProperties.POWERED);
        if (powered == running) {
            return;
        }
        // UPDATE_CLIENTS only: vanilla note blocks re-sync their instrument to the
        // block below on shape updates, which the mixin cannot cancel — a running
        // machine under another would otherwise repaint the upper machine.
        level.setBlock(pos, state.setValue(BlockStateProperties.POWERED, running), 2);
    }

    public static boolean isRunning(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(Blocks.NOTE_BLOCK) && state.getValue(BlockStateProperties.POWERED);
    }
}
