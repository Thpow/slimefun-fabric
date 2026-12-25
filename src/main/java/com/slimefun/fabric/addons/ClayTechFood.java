package com.slimefun.fabric.addons;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

public final class ClayTechFood {
    private record Drop(String id, int chance) {}

    private static final RandomSource HARVEST_RANDOM = RandomSource.createThreadSafe();
    private static final Map<String, String> CLEANING = Map.of(
            "CT_DIRTY_DRINK_BOTTLE", "CT_DRINK_BOTTLE",
            "CT_DIRTY_TEA", "CT_RAW_TEA");
    private static final Map<Block, List<Drop>> HARVEST = Map.of(
            Blocks.OAK_LEAVES, List.of(new Drop("CT_CLAY_LEMON", 1)),
            Blocks.SHORT_GRASS, List.of(new Drop("CT_DIRTY_TEA", 1), new Drop("CT_GREEN_GRASS", 10)),
            Blocks.WHEAT, List.of(new Drop("CT_FLOUR", 6)),
            Blocks.POTATOES, List.of(new Drop("CT_STARCH", 6), new Drop("CT_CLAY_SWEET_POTATO", 6)));
    private static final List<Drop> FISHING = List.of(
            new Drop("CT_SNAIL_HEALTHY", 10), new Drop("CT_SNAIL_BAD", 10), new Drop("CT_TUNA_FISH", 8));

    private static final Map<String, Integer> HUNGER = Map.ofEntries(
            Map.entry("CT_CLAY_COFFEE", 5), Map.entry("CT_LEMON_POWDER_DRINK", 6),
            Map.entry("CT_TEA_DRINK", 6), Map.entry("CT_LEMON_TEA_DRINK", 12),
            Map.entry("CT_CHICKEN_FOOT", 8), Map.entry("CT_RAW_BREAD", 4),
            Map.entry("CT_RAW_VEGETABLE", 1), Map.entry("CT_CLAY_LEMON", 1),
            Map.entry("CT_SPICY_CHICKEN_BURGER", 15), Map.entry("CT_BABA_BURGER", -15),
            Map.entry("CT_SNAIL_BAD", -20), Map.entry("CT_CHOCOLATE", 15),
            Map.entry("CT_SNAIL_FOOD", 12), Map.entry("CT_HONEY_SWEET", 8),
            Map.entry("CT_COOKED_SWEET_POTATO", 6), Map.entry("CT_TUNA_FISH", 6),
            Map.entry("CT_GREEN_GRASS", 1));

    private ClayTechFood() {}

    public static boolean handles(String id) {
        return id != null && HUNGER.containsKey(id);
    }

    static void register() {
        UseItemCallback.EVENT.register((entity, level, hand) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return InteractionResult.PASS;
            }
            var stack = player.getItemInHand(hand);
            String id = SlimefunItems.idOf(stack);
            String clean = id == null ? null : CLEANING.get(id);
            if (clean != null) {
                return SlimefunItems.disabledFor(level.getServer(), id)
                        ? InteractionResult.FAIL : wash(player, stack, clean);
            }
            Integer change = id == null ? null : HUNGER.get(id);
            if (change == null) {
                return InteractionResult.PASS;
            }
            if (player.getFoodData().getFoodLevel() >= 20
                    || SlimefunItems.disabledFor(level.getServer(), id) || !Researches.isUnlocked(player, id)) {
                return InteractionResult.FAIL;
            }
            var food = player.getFoodData();
            int hunger = food.getFoodLevel() + change;
            food.setFoodLevel(Math.clamp(hunger, 0, 20));
            if (hunger > 20) {
                food.setSaturation(Math.min(20, food.getSaturationLevel() + hunger - 20));
            }
            var def = SlimefunItems.get(id);
            for (var effect : def.effects()) {
                BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(effect.id()))
                        .ifPresent(type -> player.addEffect(new MobEffectInstance(
                                type, effect.duration(), effect.level() - 1)));
            }
            stack.shrink(1);
            boolean drink = "drink".equals(def.edible());
            if (drink) {
                var bottle = SlimefunItems.stack("CT_DIRTY_DRINK_BOTTLE");
                if (!player.getInventory().add(bottle)) {
                    player.drop(bottle, false, Prediction.SERVER_ONLY);
                }
            }
            level.playSound(null, player,
                    drink ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1, 1);
            return InteractionResult.SUCCESS;
        });
    }

    private static InteractionResult wash(ServerPlayer player, ItemStack dirty, String cleanId) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack water = inventory.getItem(slot);
            if (water.is(Items.WATER_BUCKET) && SlimefunItems.idOf(water) == null) {
                inventory.removeItem(slot, 1);
                dirty.shrink(1);
                give(player, new ItemStack(Items.BUCKET));
                give(player, SlimefunItems.stack(cleanId));
                player.sendSystemMessage(Component.literal("Item washed."));
                return InteractionResult.SUCCESS;
            }
        }
        player.sendSystemMessage(Component.literal("You need a water bucket to wash this item."));
        return InteractionResult.FAIL;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, Prediction.SERVER_ONLY);
        }
    }

    public static boolean harvest(ServerPlayer player, BlockState state, ItemStack tool) {
        var drops = HARVEST.get(state.getBlock());
        if (drops == null || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL || tool.is(Items.SHEARS)
                || !player.level().getGameRules().get(GameRules.BLOCK_DROPS)) {
            return false;
        }
        var silkTouch = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        return EnchantmentHelper.getItemEnchantmentLevel(silkTouch, tool) == 0
                && dropRolled(player, drops, HARVEST_RANDOM);
    }

    public static boolean fish(ServerPlayer player, RandomSource random) {
        return dropRolled(player, FISHING, random);
    }

    private static boolean dropRolled(ServerPlayer player, List<Drop> drops, RandomSource random) {
        boolean replaced = false;
        for (Drop drop : drops) {
            if (SlimefunItems.disabledFor(player.level().getServer(), drop.id())
                    || random.nextInt(100) >= drop.chance()) {
                continue;
            }
            var level = player.level();
            var item = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), SlimefunItems.stack(drop.id()));
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
            replaced = true;
        }
        return replaced;
    }
}
