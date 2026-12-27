package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.SlimefunBlocks;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TreeGrower.class)
public abstract class TreeGrowerMixin {
    @WrapOperation(method = "findTwoByTwoSaplingPos", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/grower/TreeGrower;isTwoByTwoSapling"
                    + "(Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/List;)Z"))
    private static boolean slimefun$excludeTrackedSaplings(BlockState state,
            List<Pair<BlockState, BlockPos>> blocks, Operation<Boolean> original,
            ServerLevel level) {
        return original.call(state, blocks)
                && blocks.stream().noneMatch(block -> SlimefunBlocks.idAt(level, block.getSecond()) != null);
    }
}
