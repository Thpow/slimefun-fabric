package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Creative pick-block on a slimefun block yields the slimefun item, not the
 * vanilla base block (SF4 MiddleClickListener).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class PickBlockMixin {

    @Inject(method = "getCloneItemStack(Lnet/minecraft/world/level/LevelReader;"
            + "Lnet/minecraft/core/BlockPos;Z)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$pickSlimefunItem(LevelReader level, BlockPos pos,
            boolean includeData, CallbackInfoReturnable<ItemStack> cir) {
        if (level instanceof Level l) {
            String id = SlimefunBlocks.idAt(l, pos);
            if (id != null && SlimefunItems.get(id) != null) {
                cir.setReturnValue(SlimefunItems.stack(id));
            }
        }
    }
}
