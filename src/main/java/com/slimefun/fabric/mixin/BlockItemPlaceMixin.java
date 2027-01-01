package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.FluffyMachinesMechanics;
import com.slimefun.fabric.HotbarPetMechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Exact slimefun placement registration: vanilla BlockItem.place only returns
 * success after the block is truly in the world at context.getClickedPos() —
 * position, owner and timing are captured precisely, replacing the old
 * click-heuristic that ghost-registered nodes and misread wall heads.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemPlaceMixin {

    // placing the final item of a stack zeroes its count before place() returns,
    // which makes the stack "empty" and unreadable — snapshot identity at HEAD.
    private static final ThreadLocal<net.minecraft.world.item.ItemStack> SNAPSHOT = new ThreadLocal<>();

    // upstream HotbarPets GeneralListener: pet heads cannot be placed. place() is
    // only reached when the clicked block did not consume the click, so containers
    // open without costing food.
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void slimefun$keepPets(BlockPlaceContext context,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (HotbarPetMechanics.isPet(context.getItemInHand())) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                // the client predicted the placement instead of sending an item use
                UseItemCallback.EVENT.invoker().interact(player, context.getLevel(), context.getHand());
                player.containerMenu.sendAllDataToRemote();
            }
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void slimefun$snapshot(BlockPlaceContext context,
            CallbackInfoReturnable<InteractionResult> cir) {
        var stack = context.getItemInHand();
        String id = SlimefunItems.idOf(stack);
        if (!context.getLevel().isClientSide()
                && context.getPlayer() instanceof ServerPlayer wonderPlacer
                && com.slimefun.fabric.still.StillWonders.isWonder(id)
                && !com.slimefun.fabric.still.StillWonders.canPlace(wonderPlacer, context, id)) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (!context.getLevel().isClientSide() && FluffyMachinesMechanics.isEnderNode(id)
                && !FluffyMachinesMechanics.canPlaceEnderNode(context)) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (stack.is(net.minecraft.world.item.Items.BEACON)
                && "CHUNK_LOADER".equals(id)
                && context.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && (!(context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player)
                || !com.slimefun.fabric.FoxyChunk.canPlace(player, level, context.getClickedPos()))) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        SNAPSHOT.set(stack.copy());
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void slimefun$exactPlacement(BlockPlaceContext context,
            CallbackInfoReturnable<InteractionResult> cir) {
        var stack = SNAPSHOT.get();
        SNAPSHOT.remove();
        if (stack == null || !cir.getReturnValue().consumesAction() || context.getLevel().isClientSide()) {
            return;
        }
        String id = SlimefunItems.idOf(stack);
        if (id == null) {
            return;
        }
        var player = context.getPlayer();
        var custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        SlimefunBlocks.onExactPlacement(context.getLevel(), context.getClickedPos(), id,
                player != null ? player.getUUID() : new java.util.UUID(0, 0),
                custom != null ? custom.getString() : null,
                player != null ? player.getYRot() : 0f,
                com.slimefun.fabric.Consumables.spawnerEntity(stack),
                com.slimefun.fabric.InfinityStorageMechanics.contentsOf(stack), stack);
        if (FluffyMachinesMechanics.isEnderNode(id) && player instanceof ServerPlayer placer) {
            FluffyMachinesMechanics.registerEnderNode(placer, context.getClickedPos(), id);
        }
        if ("CHUNK_LOADER".equals(id) && context.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            com.slimefun.fabric.FoxyChunk.onPlaced(level, context.getClickedPos());
        }
        CultivationMechanics.onSeedPlaced(context.getLevel(), context.getClickedPos(), id, stack);
    }
}
