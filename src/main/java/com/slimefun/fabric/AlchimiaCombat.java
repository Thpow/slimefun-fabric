package com.slimefun.fabric;

import com.slimefun.fabric.mixin.AbstractArrowAccessor;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class AlchimiaCombat {
    private static final String HOOK = "av_knockback";
    private static final String SHOT = "av_shot";

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register(AlchimiaCombat::launch);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!Addons.isEnabled("alchimiavitae")) return;
            for (var player : server.getPlayerList().getPlayers()) {
                FishingHook hook = player.fishing;
                if (hook == null || !hook.entityTags().contains(HOOK)) continue;
                Entity target = hook.getHookedIn();
                if (target == null) continue;
                knockback(player, target, hook);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
            if (!(source.getDirectEntity() instanceof AbstractArrow arrow) || !Addons.isEnabled("alchimiavitae")
                    || AlchimiaInfusion.of(arrow.getWeaponItem()) != AlchimiaInfusion.HEALING) return true;
            int amplifier = (int) (((AbstractArrowAccessor) arrow).slimefun$getBaseDamage() / 5);
            victim.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, amplifier));
            arrow.discard();
            return false;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, damage, blocked) -> {
            // Upstream checks the victim's fall distance, not the attacker's.
            if (blocked || !(source.getDirectEntity() instanceof Player p) || victim.fallDistance <= 0
                    || !Addons.isEnabled("alchimiavitae")) return;
            var infusion = AlchimiaInfusion.of(p.getMainHandItem());
            var random = victim.getRandom();
            if (infusion == AlchimiaInfusion.DESTRUCTIVE_CRITS) {
                if (victim instanceof Player) {
                    for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                        victim.getItemBySlot(slot).hurtAndBreak(1 + random.nextInt(5), victim, slot);
                    }
                }
                if (random.nextInt(4) == 0) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 1));
                if (random.nextInt(4) == 0) victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 1));
                if (random.nextInt(8) == 0) victim.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 5, 3));
            } else if (infusion == AlchimiaInfusion.PHANTOM_CRITS && random.nextInt(4) == 0) {
                victim.setHealth(victim.getHealth() - (float) (Math.pow(damage, 1.15) * 5 / 8));
            }
        });
    }

    static void knockback(Player p, Entity target, FishingHook hook) {
        if (!(target instanceof Player other) || p.canHarmPlayer(other)) {
            target.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p), 0);
        }
        hook.discard();
    }

    private static void launch(Entity entity, ServerLevel level) {
        if (!Addons.isEnabled("alchimiavitae")) return;
        if (entity instanceof FishingHook hook && hook.getOwner() instanceof Player p
                && AlchimiaInfusion.of(p.getMainHandItem()) == AlchimiaInfusion.KNOCKBACK) hook.addTag(HOOK);
        if (!(entity instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof Player p)
                || arrow.entityTags().contains(SHOT)) return;
        var infusion = AlchimiaInfusion.of(arrow.getWeaponItem());
        if (infusion == null) return;
        arrow.addTag(SHOT);
        Vec3 velocity = arrow.getDeltaMovement();
        switch (infusion) {
            case TRUE_AIM -> arrow.setNoGravity(true);
            case FORCEFUL -> arrow.setDeltaMovement(velocity.scale(2));
            case VOLATILE -> {
                float force = (float) Math.min(1, velocity.length() / 3);
                var fireball = new RitualFireball(level, p, velocity.normalize(), force);
                fireball.setPos(arrow.position());
                fireball.setDeltaMovement(velocity.normalize());
                arrow.discard();
                level.addFreshEntity(fireball);
            }
            default -> { }
        }
    }

    // Keep the vanilla entity type on the wire, but never ignite or destroy blocks.
    private static final class RitualFireball extends LargeFireball {
        private final float force;

        RitualFireball(ServerLevel level, Player owner, Vec3 direction, float force) {
            super(level, owner, direction, 0);
            this.force = force;
        }

        @Override public boolean shouldBeSaved() { return false; }

        @Override protected void onHit(HitResult hit) {
            if (hit instanceof net.minecraft.world.phys.EntityHitResult target) onHitEntity(target);
            if (force >= 0.3f) level().explode(this, getX(), getY(), getZ(), force * 3, false, Level.ExplosionInteraction.NONE);
            discard();
        }
    }
}
