package com.slimefun.fabric.addons;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;

public final class ClayTechFood {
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
}
