package com.slimefun.fabric.addons;

import com.google.gson.JsonObject;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;

/**
 * Bounded port of ClayTech's Blind Sword hit effect.
 *
 * <p>Like upstream, the wielder must have the Slimefun item in their main hand;
 * effects are applied only to player victims of player melee or arrow damage.
 * The item identity, config and resulting effect use normal server-side data.
 */
public final class ClayTechMechanics implements ModInitializer {

    private static final String BLIND_SWORD = "CT_BLIND_SWORD";

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(ClayTechMechanics::afterDamage);
    }

    private static void afterDamage(
            LivingEntity victim, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
        if (!(victim instanceof ServerPlayer target)
                || !(source.getEntity() instanceof ServerPlayer attacker)
                || !(source.getDirectEntity() == attacker
                        || source.getDirectEntity() instanceof AbstractArrow)
                || !isSupportedWeapon(attacker)
                || SlimefunItems.disabledFor(attacker.level().getServer(), BLIND_SWORD)
                || !Researches.isUnlocked(attacker, BLIND_SWORD)) {
            return;
        }

        target.addEffect(new MobEffectInstance(
                MobEffects.BLINDNESS, configInt("duration", 100), configInt("amplifier", 4)));
    }

    private static boolean isSupportedWeapon(ServerPlayer attacker) {
        if (!BLIND_SWORD.equals(SlimefunItems.idOf(attacker.getMainHandItem()))) {
            return false;
        }
        JsonObject config = weaponConfig();
        return config != null
                && "blindness".equals(config.has("effect") ? config.get("effect").getAsString() : null)
                && "players".equals(config.has("targets") ? config.get("targets").getAsString() : null)
                && hasTrigger(config, "melee")
                && hasTrigger(config, "arrow");
    }

    private static boolean hasTrigger(JsonObject config, String trigger) {
        if (!config.has("triggers")) {
            return false;
        }
        for (var element : config.getAsJsonArray("triggers")) {
            if (trigger.equals(element.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static int configInt(String key, int fallback) {
        JsonObject config = weaponConfig();
        if (config == null || !config.has(key)) {
            return fallback;
        }
        int value = config.get(key).getAsInt();
        return "duration".equals(key)
                ? Math.max(1, Math.min(value, 600))
                : Math.max(0, Math.min(value, 4));
    }

    private static JsonObject weaponConfig() {
        if (!SlimefunData.items.has(BLIND_SWORD)) {
            return null;
        }
        JsonObject item = SlimefunData.items.getAsJsonObject(BLIND_SWORD);
        return item.has("claytech_weapon") ? item.getAsJsonObject("claytech_weapon") : null;
    }
}
