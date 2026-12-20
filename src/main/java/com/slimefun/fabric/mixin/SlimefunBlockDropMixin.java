package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Slimefun blocks drop their slimefun item, not the vanilla base block
 * (SF4 BlockBreakHandler drops). Machine contents are still dropped by the
 * break handlers, which run after dropResources.
 */
@Mixin(Block.class)
public abstract class SlimefunBlockDropMixin {

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private static void slimefun$dropSlimefunItem(BlockState state, Level level, BlockPos pos,
            BlockEntity blockEntity, Entity entity, ItemStack tool, CallbackInfo ci) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null) {
            return;
        }
        if (SlimefunItems.get(id) != null
                && !com.slimefun.fabric.Mechanics.suppressSelfDrop(id)) {
            Block.popResource(level, pos, SlimefunItems.stack(id));
        }
        ci.cancel();
    }
}
