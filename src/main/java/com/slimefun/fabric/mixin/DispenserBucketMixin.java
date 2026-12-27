package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A bucket can never be emptied onto a slimefun block's position: SF4's
 * BlockPhysicsListener cancels PlayerBucketEmptyEvent and DispenserListener
 * cancels dispenser bucket dispensing in that case. Dispensers call
 * {@code emptyContents} with a null entity, so this hook covers both paths —
 * the bucket simply stays full.
 */
@Mixin(BucketItem.class)
public abstract class DispenserBucketMixin {

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack slimefun$bucketFillBonus(BucketPickup pickup, LivingEntity entity, LevelAccessor level,
            BlockPos pos, BlockState state, Operation<ItemStack> original, @Local(argsOnly = true) InteractionHand hand) {
        ServerPlayer player = entity instanceof ServerPlayer sp ? sp : null;
        boolean eligible = player != null
                && player.getItemInHand(hand).is(Items.BUCKET)
                && SlimefunItems.idOf(player.getItemInHand(hand)) == null
                && SlimefunBlocks.idAt(player.level(), pos) == null;
        ItemStack filled = original.call(pickup, entity, level, pos, state);
        if (eligible && !filled.isEmpty()) {
            CultivationMechanics.onBucketFill(player, state.getBlock());
        }
        return filled;
    }

    @Inject(method = "emptyContents", at = @At("HEAD"), cancellable = true)
    private void slimefun$noBucketOnSfBlock(LivingEntity entity, Level level, BlockPos pos,
            BlockHitResult hitResult, CallbackInfoReturnable<Boolean> cir) {
        if (SlimefunBlocks.idAt(level, pos) != null) {
            cir.setReturnValue(false);
        }
    }
}
