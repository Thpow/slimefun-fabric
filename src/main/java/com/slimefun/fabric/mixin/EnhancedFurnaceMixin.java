package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunStorage;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enhanced Furnace port: fuel efficiency multiplies burn duration, processing
 * speed multiplies cook speed (Slimefun4 adds speed*10 cook ticks per slimefun
 * tick ≈ (1+speed)x), and fortune randomly multiplies smelted output for
 * ores/raw metals (ENHANCED_FURNACE_LUCK_MATERIALS).
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class EnhancedFurnaceMixin {

    /** sfId -> {speed, fuelEfficiency, fortuneLevel}. */
    private static final Map<String, int[]> STATS = Map.ofEntries(
            Map.entry("ENHANCED_FURNACE", new int[] {1, 1, 1}),
            Map.entry("ENHANCED_FURNACE_2", new int[] {2, 1, 1}),
            Map.entry("ENHANCED_FURNACE_3", new int[] {2, 2, 1}),
            Map.entry("ENHANCED_FURNACE_4", new int[] {3, 2, 1}),
            Map.entry("ENHANCED_FURNACE_5", new int[] {3, 2, 2}),
            Map.entry("ENHANCED_FURNACE_6", new int[] {3, 3, 2}),
            Map.entry("ENHANCED_FURNACE_7", new int[] {4, 3, 2}),
            Map.entry("ENHANCED_FURNACE_8", new int[] {4, 4, 2}),
            Map.entry("ENHANCED_FURNACE_9", new int[] {5, 4, 2}),
            Map.entry("ENHANCED_FURNACE_10", new int[] {5, 5, 2}),
            Map.entry("ENHANCED_FURNACE_11", new int[] {5, 5, 3}),
            Map.entry("REINFORCED_FURNACE", new int[] {10, 10, 3}),
            Map.entry("CARBONADO_EDGED_FURNACE", new int[] {20, 10, 3}));

    private static final java.util.Set<Item> LUCK = java.util.Set.of(
            Items.COAL_ORE, Items.IRON_ORE, Items.COPPER_ORE, Items.GOLD_ORE,
            Items.REDSTONE_ORE, Items.EMERALD_ORE, Items.LAPIS_ORE, Items.DIAMOND_ORE,
            Items.DEEPSLATE_COAL_ORE, Items.DEEPSLATE_IRON_ORE, Items.DEEPSLATE_COPPER_ORE,
            Items.DEEPSLATE_GOLD_ORE, Items.DEEPSLATE_REDSTONE_ORE, Items.DEEPSLATE_EMERALD_ORE,
            Items.DEEPSLATE_LAPIS_ORE, Items.DEEPSLATE_DIAMOND_ORE,
            Items.NETHER_QUARTZ_ORE, Items.NETHER_GOLD_ORE,
            Items.RAW_IRON, Items.RAW_GOLD, Items.RAW_COPPER);

    @Shadow
    private int cookingTimer;

    @Shadow
    protected abstract NonNullList<ItemStack> getItems();

    @Unique
    private int slimefun$prevCooking = -1;
    @Unique
    private int slimefun$prevResultCount = -1;
    @Unique
    private Item slimefun$prevInput;

    private int[] slimefun$stats(ServerLevel level, BlockPos pos) {
        String sfId = SlimefunStorage.get(level.getServer()).idAt(
                level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
        return sfId != null ? STATS.get(sfId) : null;
    }

    @Inject(method = "getBurnDuration", at = @At("RETURN"), cancellable = true)
    private void slimefun$fuelEfficiency(ServerLevel level, ItemStack fuel,
            CallbackInfoReturnable<Integer> cir) {
        // DynaTech CoalCokeListener: coal coke burns 8x longer in ANY furnace
        // (vanilla included) — burnTime * 8 on FurnaceBurnEvent upstream
        if ("DYNATECH_COAL_COKE".equals(com.slimefun.fabric.SlimefunItems.idOf(fuel))) {
            cir.setReturnValue(Math.min(cir.getReturnValue() * 8, Short.MAX_VALUE - 1));
            return;
        }
        int[] stats = slimefun$stats(level,
                ((AbstractFurnaceBlockEntity) (Object) this).getBlockPos());
        if (stats != null && stats[1] > 0) {
            cir.setReturnValue(Math.min(cir.getReturnValue() * stats[1], Short.MAX_VALUE - 1));
        }
    }

    @Inject(method = "getSpeedMultiplier", at = @At("RETURN"), cancellable = true)
    private void slimefun$speed(ServerLevel level, ItemStack input,
            CallbackInfoReturnable<Float> cir) {
        int[] stats = slimefun$stats(level,
                ((AbstractFurnaceBlockEntity) (Object) this).getBlockPos());
        if (stats != null) {
            cir.setReturnValue(cir.getReturnValue() * (1 + stats[0]));
        }
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void slimefun$preTick(ServerLevel level, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            AbstractFurnaceBlockEntity be, CallbackInfo ci) {
        EnhancedFurnaceMixin self = (EnhancedFurnaceMixin) (Object) be;
        self.slimefun$prevCooking = self.cookingTimer;
        NonNullList<ItemStack> items = self.getItems();
        self.slimefun$prevResultCount = items.get(2).getCount();
        self.slimefun$prevInput = items.get(0).getItem();
    }

    @Inject(method = "serverTick", at = @At("TAIL"))
    private static void slimefun$postTick(ServerLevel level, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            AbstractFurnaceBlockEntity be, CallbackInfo ci) {
        EnhancedFurnaceMixin self = (EnhancedFurnaceMixin) (Object) be;
        ItemStack result = self.getItems().get(2);
        // a smelt completed: timer reset and the result slot grew
        if (self.slimefun$prevCooking > 0 && self.cookingTimer == 0
                && result.getCount() > self.slimefun$prevResultCount
                && LUCK.contains(self.slimefun$prevInput)) {
            String sfId = SlimefunStorage.get(level.getServer()).idAt(
                    level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
            int[] stats = sfId != null ? STATS.get(sfId) : null;
            if (stats != null && stats[2] > 0) {
                int bonus = level.getRandom().nextInt(stats[2] + 2);
                if (bonus > 0) {
                    result.grow(Math.min(bonus, result.getMaxStackSize() - result.getCount()));
                }
            }
        }
        self.slimefun$prevCooking = -1;
    }
}
