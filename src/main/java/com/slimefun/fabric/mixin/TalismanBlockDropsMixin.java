package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Talismans;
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
 * Miner &amp; Farmer talismans: chance to double the non-block drops of
 * matching blocks (ores for Miner, crops for Farmer). Silk Touch exempt.
 */
@Mixin(Block.class)
public abstract class TalismanBlockDropsMixin {

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL"))
    private static void slimefun$talismanDoubleDrops(BlockState state, Level level, BlockPos pos,
            BlockEntity blockEntity, Entity entity, ItemStack tool, CallbackInfo ci) {
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            Talismans.onBlockDrops(serverLevel, pos, state, blockEntity, entity, tool);
        }
    }
}
