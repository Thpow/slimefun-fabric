package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Source-backed Alchimia Vitae Soul Collector drops and Condensed Soul dye
 * protection. This class is a standalone Fabric entrypoint.
 */
public final class AlchimiaVitaeMechanics implements ModInitializer {

    private static final String SOUL_COLLECTOR = "AV_SOUL_COLLECTOR";
    private static final String CONDENSED_SOUL = "AV_CONDENSED_SOUL";

    @Override
    public void onInitialize() {
        UseEntityCallback.EVENT.register(AlchimiaVitaeMechanics::onUseEntity);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(AlchimiaVitaeMechanics::allowDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(AlchimiaVitaeMechanics::onDeath);
    }

    private static InteractionResult onUseEntity(
            Player player, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand, Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (!level.isClientSide()
                && Addons.isEnabled("alchimiavitae")
                && entity instanceof Sheep
                && CONDENSED_SOUL.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    private static boolean allowDamage(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source,
            float damageAmount) {
        return !(Addons.isEnabled("alchimiavitae")
                && entity instanceof Player
                && source.getEntity() instanceof Player attacker
                && SOUL_COLLECTOR.equals(SlimefunItems.idOf(attacker.getMainHandItem())));
    }

    private static void onDeath(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level)
                || !Addons.isEnabled("alchimiavitae")
                || entity instanceof Player
                || !(entity.getKillCredit() instanceof Player killer)
                || !SOUL_COLLECTOR.equals(SlimefunItems.idOf(killer.getMainHandItem()))
                || level.getRandom().nextInt(3) != 0) {
            return;
        }

        int souls = 1;
        if (entity.getType() == net.minecraft.world.entity.EntityTypes.WITHER) {
            souls = 1 + level.getRandom().nextInt(15);
        } else if (entity.getType() == net.minecraft.world.entity.EntityTypes.WITHER_SKELETON) {
            souls = 1 + level.getRandom().nextInt(5);
        }
        ItemStack soul = SlimefunItems.stack(CONDENSED_SOUL);
        for (int i = 0; i < souls; i++) {
            entity.spawnAtLocation(level, soul.copy());
        }
    }
}
