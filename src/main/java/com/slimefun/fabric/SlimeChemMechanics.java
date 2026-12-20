package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Isolated, source-backed behaviors for the SlimeChem addon. */
public final class SlimeChemMechanics implements ModInitializer {

    private static final String CAFFEINE = "MOLECULE_CAFFEINE";
    private static final int CAFFEINE_DURATION = 600;
    private static final int CAFFEINE_AMPLIFIER = 1;

    @Override
    public void onInitialize() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!isCaffeine(stack, player, level)) {
                return InteractionResult.PASS;
            }
            applyCaffeine(player, player, stack);
            return InteractionResult.CONSUME;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!(entity instanceof LivingEntity target) || !isCaffeine(stack, player, level)) {
                return InteractionResult.PASS;
            }
            applyCaffeine(player, target, stack);
            return InteractionResult.SUCCESS_SERVER;
        });
    }

    private static boolean isCaffeine(ItemStack stack, Player player, Level level) {
        if (level.isClientSide() || !(player instanceof net.minecraft.server.level.ServerPlayer)
                || !CAFFEINE.equals(SlimefunItems.idOf(stack))) {
            return false;
        }
        if (SlimefunItems.disabledFor(level.getServer(), CAFFEINE)) {
            return false;
        }
        return Researches.isUnlocked(player, CAFFEINE);
    }

    private static void applyCaffeine(Player user, LivingEntity target, ItemStack stack) {
        if (!user.getAbilities().instabuild) {
            stack.shrink(1);
        }
        target.addEffect(new MobEffectInstance(
                MobEffects.SPEED, CAFFEINE_DURATION, CAFFEINE_AMPLIFIER));
    }
}
