package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CultivationMechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.addons.ClayTechFood;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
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
        String captured = com.slimefun.fabric.BreakDropCapture.consume(level, pos);
        String id = captured != null ? captured : SlimefunBlocks.idAt(level, pos);
        if (id == null) {
            if (entity instanceof ServerPlayer player && ClayTechFood.harvest(player, state, tool)) {
                ci.cancel();
            }
            return;
        }
        if (state.is(Blocks.SPAWNER) && isRepairedSpawner(id)) {
            // SF4 RepairedSpawner#getDrops is empty. The typed Pickaxe of
            // Containment drop is produced by Consumables' break-event path,
            // which also works when vanilla considers the tool incorrect.
            ci.cancel();
            return;
        }
        if (SlimefunItems.get(id) != null
                && com.slimefun.fabric.CultivationTrees.treeOfLeaf(id) == null
                && !com.slimefun.fabric.Mechanics.suppressSelfDrop(id)) {
            // DynaTech degrading mills: an exhausted mill drops its degraded variant
            // (upstream WaterMill/WindMill/EggMill break handlers)
            String dropId = id;
            CompoundTag machineState = com.slimefun.fabric.BreakDropCapture.consumeState(level, pos);
            if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                var storage = com.slimefun.fabric.SlimefunStorage.get(sl.getServer());
                String posKey = com.slimefun.fabric.electric.Electric.posKey(
                        level.dimension().identifier().toString(), pos);
                String degraded = com.slimefun.fabric.electric.Electric.degradedDropFor(storage, posKey, id);
                if (degraded != null) {
                    dropId = degraded;
                }
                if (machineState == null) {
                    machineState = storage.machineStateOrNull(posKey);
                }
            }
            ItemStack drop = CultivationMechanics.blockDrop(dropId, machineState);
            com.slimefun.fabric.InfinityStorageMechanics.decorateDrop(drop, id, machineState);
            if ("HZ_ZERO_POINT_MODULE".equals(id)) {
                drop = com.slimefun.fabric.electric.Electric.decorateZeroPointDrop(drop, machineState);
            }
            Block.popResource(level, pos, drop);
            // vanilla keeps Silk-Touched bees in the block item this drop replaces
            if (blockEntity instanceof BeehiveBlockEntity hive
                    && EnchantmentHelper.hasTag(tool, EnchantmentTags.PREVENTS_BEE_SPAWNS_WHEN_MINING)) {
                // a null player releases them without making them attack the breaker
                hive.emptyAllLivingFromHive(null, state, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
            }
        }
        ci.cancel();
    }

    private static boolean isRepairedSpawner(String id) {
        return "REINFORCED_SPAWNER".equals(id);
    }
}
