package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.TinkerPlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * BlockPlacer: a tracked dispenser that places the item it would have
 * dispensed as a block in its facing direction instead of throwing it.
 */
@Mixin(DispenserBlock.class)
public abstract class DispenserPlacerMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void slimefun$blockPlacer(BlockState state, ServerLevel level, BlockPos pos,
            RandomSource random, CallbackInfo ci) {
        String sfId = SlimefunBlocks.idAt(level, pos);
        if (sfId == null) {
            return;
        }
        // AndroidInterface suppresses dispensing entirely; androids read its inventory.
        if (sfId.startsWith("ANDROID_INTERFACE")) {
            ci.cancel();
            return;
        }
        if (!"BLOCK_PLACER".equals(sfId)) {
            return;
        }
        ci.cancel();
        var facing = state.getValue(BlockStateProperties.FACING);
        BlockPos target = pos.relative(facing);
        if (!level.getBlockState(target).isAir()) {
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof DispenserBlockEntity dispenser)) {
            return;
        }
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack stack = dispenser.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            String itemSfId = SlimefunItems.idOf(stack);
            if (itemSfId != null) {
                var def = SlimefunItems.get(itemSfId);
                if (def != null && def.itemClass() != null
                        && com.slimefun.fabric.SlimefunBlocks.NOT_PLACEABLE
                        .contains(def.itemClass())) {
                    continue; // SF4: block placers cannot place NotPlaceable items
                }
            }
            BlockState placed = null;
            if (itemSfId != null) {
                // Slimefun item: place its base block + record the sf id.
                var base = stack.getItem();
                if (base instanceof BlockItem bi) {
                    placed = bi.getBlock().defaultBlockState();
                }
            } else if (stack.getItem() instanceof BlockItem bi) {
                placed = bi.getBlock().defaultBlockState();
            }
            if (placed == null) {
                continue;
            }
            if (!level.setBlock(target, placed, 3)) {
                return;
            }
            TinkerPlacedBlocks.mark(level, target);
            com.slimefun.fabric.addons.RelicDrops.markPlacerPlaced(level, target);
            if (itemSfId != null) {
                String dim = level.dimension().identifier().toString();
                SlimefunStorage.get(level.getServer())
                        .putBlock(dim, target.getX(), target.getY(), target.getZ(), itemSfId);
                // visual carriers: the placer bypasses BlockItemPlaceMixin, so the
                // note-block/mushroom state rewrites must happen here too
                var noteCarrier = com.slimefun.fabric.Carriers.MAP.get(itemSfId);
                if (noteCarrier != null && level.getBlockState(target).is(
                        net.minecraft.world.level.block.Blocks.NOTE_BLOCK)) {
                    try {
                        level.setBlock(target, level.getBlockState(target)
                                .setValue(net.minecraft.world.level.block.NoteBlock.INSTRUMENT,
                                        net.minecraft.world.level.block.state.properties.NoteBlockInstrument.valueOf(
                                                noteCarrier.instrument().toUpperCase(java.util.Locale.ROOT)))
                                .setValue(BlockStateProperties.NOTE, noteCarrier.note())
                                .setValue(BlockStateProperties.POWERED, false), 2);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                var mushState = com.slimefun.fabric.horizons.MushroomCarrierGuard.stateFor(itemSfId);
                if (mushState != null && level.getBlockState(target).is(mushState.getBlock())) {
                    level.setBlock(target, mushState, 2);
                    com.slimefun.fabric.horizons.MushroomCarrierGuard.registerOnce();
                }
                SlimefunBlocks.restorePlacedItemState(level, target, itemSfId, stack);
                com.slimefun.fabric.CultivationMechanics.onSeedPlaced(level, target, itemSfId, stack);
            }
            stack.shrink(1);
            dispenser.setChanged();
            return;
        }
    }
}
