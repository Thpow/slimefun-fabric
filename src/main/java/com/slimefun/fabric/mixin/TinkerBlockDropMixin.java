package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.TinkerModifierEffects;
import com.slimefun.fabric.TinkerProgression;
import com.slimefun.fabric.TinkerTraits;
import com.slimefun.fabric.TinkerPlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 * Upstream BlockBreakListener drop settling: when a Tinker's tool breaks a
 * block, the block's natural drops are collected into the event friend,
 * block-break traits transform them (smelting, transmutation, doubling,
 * bonus ores) and the settled collections replace the vanilla drop spawn.
 * Deviations: ore-XP absorption (metalCheck) grants the tool experience but
 * does not cancel the experience orb drop, and upstream's static BlockMap
 * tool-type matching is approximated with vanilla harvest-tool logic.
 */
@Mixin(Block.class)
public abstract class TinkerBlockDropMixin {

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;"
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private static void slimefun$tinkerDropSettling(BlockState state, Level level, BlockPos pos,
            BlockEntity blockEntity, Entity entity, ItemStack tool, CallbackInfo ci) {
        if (ci.isCancelled() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        if (TinkerPlacedBlocks.isPlaced(level, pos)) {
            TinkerPlacedBlocks.unmark(level, pos);
            return;
        }
        if (SlimefunBlocks.idAt(level, pos) != null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!TinkerProgression.isTool(held)) {
            return;
        }

        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        friend.blockState = state;
        friend.blockPos = pos;
        friend.drops = new java.util.ArrayList<>(Block.getDrops(state, serverLevel, pos, blockEntity, entity, tool));
        TinkerTraits.runToolEvent("BLOCK_BREAK", friend, held);
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                TinkerTraits.runArmourEvent("BLOCK_BREAK", friend, piece, slot);
            }
        }
        if (!friend.actionTaken) {
            return;
        }

        // Upstream modChecks: the lapis modification composes its bonus into
        // the additional drops before settling.
        TinkerModifierEffects.lapisBonusInto(serverLevel, player, state, pos, blockEntity, friend);
        TinkerTraits.settlePotionEffects(friend);

        // Upstream: shouldGrantExp gates tool experience on the tool matching
        // the block (approximated by vanilla harvest correctness); metalCheck
        // converts ore experience into tool experience.
        if (TinkerProgression.shouldGrantExp(held, state)) {
            TinkerProgression.addExp(held, (int) Math.ceil(1 * friend.toolExpMod), player, true);
        }

        ci.cancel();
        for (ItemStack drop : friend.drops) {
            if (friend.removeDrops.contains(drop) || drop.isEmpty()) {
                continue;
            }
            spawnDrop(serverLevel, player, pos, drop.copy(), friend.blocksIntoInv);
        }
        for (ItemStack drop : friend.addDrops) {
            if (drop.isEmpty()) {
                continue;
            }
            spawnDrop(serverLevel, player, pos, drop.copy(), friend.blocksIntoInv);
        }
    }

    private static void spawnDrop(ServerLevel level, ServerPlayer player, BlockPos pos,
            ItemStack stack, boolean intoInv) {
        if (intoInv) {
            player.getInventory().add(stack);
            if (!stack.isEmpty()) {
                Block.popResource(level, pos, stack);
            }
            return;
        }
        Block.popResource(level, pos, stack);
    }
}
