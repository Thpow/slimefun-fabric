package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.Mechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Explosions (TNT, creepers, lucky-block rolls) destroy blocks through
 * {@code BlockBehaviour.onExplosionHit}, which pops loot-table drops directly
 * and never reaches {@code Block.dropResources} — so without this mixin an
 * exploded Slimefun block dropped its vanilla base item (e.g. a bare player
 * head). Substitute the Slimefun item drop and clear the block's stored state.
 * Block removal itself is left to the explosion logic.
 */
@Mixin(BlockBehaviour.class)
public abstract class SlimefunExplosionDropMixin {

    @Inject(method = "onExplosionHit", at = @At("HEAD"), cancellable = true)
    private void slimefun$explosionDropsSlimefunItem(BlockState state, ServerLevel level,
            BlockPos pos, Explosion explosion,
            java.util.function.BiConsumer<ItemStack, BlockPos> dropConsumer,
            CallbackInfo ci) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null) {
            return;
        }
        ci.cancel();
        String dim = level.dimension().identifier().toString();
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if (!"REINFORCED_SPAWNER".equals(id)
                && SlimefunItems.get(id) != null && !Mechanics.suppressSelfDrop(id)) {
            var machineState = storage.machineStateOrNull(key);
            var drop = CultivationMechanics.blockDrop(id, machineState);
            if ("HZ_ZERO_POINT_MODULE".equals(id)) {
                drop = com.slimefun.fabric.electric.Electric.decorateZeroPointDrop(drop, machineState);
            }
            dropConsumer.accept(drop, pos);
        }
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(key);
    }
}
