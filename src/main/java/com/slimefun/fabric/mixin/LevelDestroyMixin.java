package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Non-player block destruction (wither, pistons, falling blocks, misc
 * destroyBlock callers) on slimefun blocks: drops the slimefun item plus
 * stored contents, clears all block data, and keeps wither-proof blocks
 * standing (SF4 WitherListener).
 */
@Mixin(Level.class)
public abstract class LevelDestroyMixin {

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;Z"
            + "Lnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$destroySlimefunBlock(BlockPos pos, boolean dropBlock, Entity entity,
            int maxUpdateDepth, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null) {
            return;
        }
        if (entity instanceof WitherBoss
                && ("WITHER_PROOF_OBSIDIAN".equals(id) || "WITHER_PROOF_GLASS".equals(id))) {
            cir.setReturnValue(false);
            return;
        }
        String dim = level.dimension().identifier().toString();
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        if (dropBlock && SlimefunItems.get(id) != null
                && !com.slimefun.fabric.Mechanics.suppressSelfDrop(id)) {
            Block.popResource(level, pos, CultivationMechanics.blockDrop(id, st.machineStateOrNull(key)));
            var ped = st.pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());
            if (!ped.isEmpty()) {
                Block.popResource(level, pos, ped);
            }
            Electric.dropStateItems(level, pos, st.machineState(key));
            Electric.dropStateItems(level, pos, st.machineState("cargo:" + key));
        }
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            com.slimefun.fabric.horizons.Rigs.onBroken(sl, pos);
            com.slimefun.fabric.Holograms.clear(sl, st.machineState(key));
        }
        st.clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
        st.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        st.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        st.clearMachineState(key);
        st.clearMachineState("cargo:" + key);
        st.clearCharge(key);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        cir.setReturnValue(true);
    }
}
