package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In 26.3 the fabric AFTER-break event fires inside ServerPlayerGameMode.destroyBlock
 * BEFORE playerDestroy/dropResources — so the slimefun break cleanup wipes the
 * block registration before SlimefunBlockDropMixin can read it, and machines drop
 * as bare vanilla base blocks. playerWillDestroy runs before any of that, so we
 * capture the slimefun id here and hand it to the drop mixin.
 */
@Mixin(Block.class)
public abstract class PlayerWillDestroyCaptureMixin {

    @Inject(method = "playerWillDestroy", at = @At("HEAD"))
    private void slimefun$captureSlimefunId(Level level, BlockPos pos, BlockState state,
            Player player, CallbackInfoReturnable<BlockState> cir) {
        if (level.isClientSide()) {
            return;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id != null) {
            com.slimefun.fabric.BreakDropCapture.capture(level, pos, id);
            if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                String key = level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
                com.slimefun.fabric.BreakDropCapture.captureState(level, pos,
                        com.slimefun.fabric.SlimefunStorage.get(sl.getServer()).machineState(key));
            }
        }
    }
}
