package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slimefun blocks are unmovable: SF4's BlockPhysicsListener cancels the whole
 * piston event when the piston itself, any block in the push line, or a
 * destination position has slimefun block data. Returning false from
 * {@code resolve()} reproduces that — the piston simply does not move.
 */
@Mixin(PistonStructureResolver.class)
public abstract class PistonGuardMixin {

    @Shadow
    @Final
    private Level level;

    @Shadow
    @Final
    private Direction pushDirection;

    @Shadow
    @Final
    private BlockPos pistonPos;

    @Shadow
    @Final
    private List<BlockPos> toPush;

    @Shadow
    @Final
    private List<BlockPos> toDestroy;

    @Inject(method = "resolve", at = @At("RETURN"), cancellable = true)
    private void slimefun$guardSlimefunBlocks(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || SlimefunBlocks.idAt(level, pistonPos) != null) {
            cir.setReturnValue(false);
            return;
        }
        for (BlockPos p : toPush) {
            if (SlimefunBlocks.idAt(level, p) != null
                    || SlimefunBlocks.idAt(level, p.relative(pushDirection)) != null) {
                cir.setReturnValue(false);
                return;
            }
        }
        for (BlockPos p : toDestroy) {
            if (SlimefunBlocks.idAt(level, p) != null) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
