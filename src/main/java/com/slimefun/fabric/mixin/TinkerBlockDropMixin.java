package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.TinkerModifierEffects;
import com.slimefun.fabric.TinkerProgression;
import com.slimefun.fabric.TinkerTraits;
import com.slimefun.fabric.TinkerPlacedBlocks;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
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
 * Upstream's static BlockMap tool-type matching is approximated with vanilla
 * harvest-tool logic.
 */
@Mixin(Block.class)
public abstract class TinkerBlockDropMixin {

    private static final ThreadLocal<TinkerTraits.Friend> slimefun$miningExperience = new ThreadLocal<>();
    private static final EquipmentSlot[] slimefun$armourSlots = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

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
        if (state.hasBlockEntity() || blockEntity != null || SlimefunBlocks.idAt(level, pos) != null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        boolean tinkerTool = TinkerProgression.isTool(held);
        boolean tinkerArmour = false;
        for (EquipmentSlot slot : slimefun$armourSlots) {
            if (TinkerProgression.isArmour(player.getItemBySlot(slot))) {
                tinkerArmour = true;
                break;
            }
        }
        if (!tinkerTool && !tinkerArmour) {
            return;
        }
        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        friend.blockState = state;
        friend.blockPos = pos;
        friend.drops = new ArrayList<>(Block.getDrops(state, serverLevel, pos, blockEntity, entity, tool));
        if (tinkerTool) {
            TinkerTraits.runToolEvent("BLOCK_BREAK", friend, held);
        }
        for (EquipmentSlot slot : slimefun$armourSlots) {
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
        var previous = slimefun$miningExperience.get();
        slimefun$miningExperience.set(friend);
        try {
            state.spawnAfterBreak(serverLevel, pos, tool, true);
        } finally {
            if (previous == null) {
                slimefun$miningExperience.remove();
            } else {
                slimefun$miningExperience.set(previous);
            }
        }
    }

    @Inject(method = "popExperience", at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerBlockExperience(ServerLevel level, BlockPos pos, int experience, CallbackInfo ci) {
        var friend = slimefun$miningExperience.get();
        if (friend != null && friend.metalCheck && friend.blockPos.equals(pos) && friend.player.level() == level) {
            TinkerProgression.addExp(friend.tool, (experience + 9) / 10, friend.player, true);
            ci.cancel();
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
