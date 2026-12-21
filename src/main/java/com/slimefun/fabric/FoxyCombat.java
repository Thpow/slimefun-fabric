package com.slimefun.fabric;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.level.block.Blocks;

final class FoxyCombat {
    private static final Identifier OVERHEAL = Identifier.parse("foxymachines:elucidator");
    private static boolean applyingBonus;

    static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(FoxyCombat::sword);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> sacrifice(entity));
    }

    private static void sword(LivingEntity victim, DamageSource source, float raw, float taken, boolean blocked) {
        if (applyingBonus || blocked || !source.is(DamageTypes.PLAYER_ATTACK)
                || !(source.getDirectEntity() instanceof ServerPlayer p)) return;
        String id = SlimefunItems.idOf(p.getMainHandItem());
        if (id == null || !FoxyMachinesMechanics.enabled(p, id)) return;
        var level = p.level();
        var random = level.getRandom();
        float multiplier = 1;
        float bypass;
        switch (id) {
            case "CURSED_SWORD" -> {
                multiplier = 1.4f;
                bypass = .05f;
                p.heal(1.25f);
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1, false, false));
                victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 20, false, false));
                victim.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 3, false, false));
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1, false, false));
                level.sendParticles(ParticleTypes.SQUID_INK, victim.getX(), victim.getY()+1.8, victim.getZ(), 10, .6, .2, .6, 0);
                if (random.nextInt(1000) < 25) switch (random.nextInt(5)) {
                    case 0 -> p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 10, false, false));
                    case 1 -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 10, false, false));
                    case 2 -> p.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 2, false, false));
                    case 3 -> p.hurtServer(level, level.damageSources().generic(), raw * .7f);
                    default -> p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 150, 2, false, false));
                }
            }
            case "CELESTIAL_SWORD" -> {
                bypass = .16f;
                victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));
                if (random.nextInt(100) < 15) {
                    var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
                    bolt.setVisualOnly(true);
                    bolt.setPos(victim.position());
                    level.addFreshEntity(bolt);
                    victim.hurtServer(level, level.damageSources().generic(), 8);
                }
            }
            case "ELUCIDATOR" -> {
                multiplier = 2;
                bypass = .128f;
                float excess = p.getHealth() + 1.5f - p.getMaxHealth();
                p.heal(1.5f);
                if (excess > 0 && p.getAbsorptionAmount() < 12) {
                    var cap = p.getAttribute(Attributes.MAX_ABSORPTION);
                    if (!cap.hasModifier(OVERHEAL)) cap.addTransientModifier(new AttributeModifier(
                            OVERHEAL, 12, AttributeModifier.Operation.ADD_VALUE));
                    p.setAbsorptionAmount(Math.min(12, p.getAbsorptionAmount() + excess / 2));
                }
            }
            default -> { return; }
        }
        // Within the hurt cooldown Minecraft applies only the difference from lastHurt.
        if (multiplier > 1 && victim.isAlive()) {
            applyingBonus = true;
            try { victim.hurtServer(level, source, raw * multiplier); }
            finally { applyingBonus = false; }
        }
        float extra = Math.max(0, raw - taken) * bypass;
        if (extra > 0 && victim.isAlive()) {
            float absorbed = Math.min(extra, victim.getAbsorptionAmount());
            victim.setAbsorptionAmount(victim.getAbsorptionAmount() - absorbed);
            victim.setHealth(Math.max(0, victim.getHealth() - (extra - absorbed)));
            if (!victim.isAlive()) victim.die(source);
        }
    }

    private static void sacrifice(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level) || !Addons.isEnabled("foxymachines")
                || e.getType() == EntityTypes.ARMOR_STAND) return;
        var center = e.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1,-1,-1), center.offset(1,1,1))) {
            if (!level.getBlockState(pos).is(Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)
                    || !"SACRIFICIAL_ALTAR_BLACKSTONE_PRESSURE_PLATE".equals(SlimefunBlocks.idAt(level, pos))) continue;
            var type = e.getType();
            if (type == EntityTypes.RABBIT) drop(e, level, "CURSED_RABBIT_PAW", 100, 0);
            if (type == EntityTypes.PLAYER) drop(e, level, "HUMAN_SKULL", 100, 0);
            if (type == EntityTypes.WITHER_SKELETON) drop(e, level, "UNHOLY_WITHER_SKELETON_BONE", 75, 33);
            if (e instanceof Fox fox && fox.getVariant() == Fox.Variant.SNOW) drop(e, level, "POLAR_FOX_HIDE", 75, 33);
            if (type == EntityTypes.MAGMA_CUBE) drop(e, level, "MAGMA_ESSENCE", 50, 25);
            if (type == EntityTypes.PARROT) drop(e, level, "PARROT_FEATHER", 75, 33);
            if (type == EntityTypes.TROPICAL_FISH) drop(e, level, "TROPICAL_FISH_SCALE", 75, 33);
            drop(e, level, "BLOOD", 33, 25);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, e.getX(), e.getY()+1.6, e.getZ(), 16, .6,.4,.6,0);
            level.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY(), e.getZ(), 40, 0,0,0,0);
            return;
        }
    }

    private static void drop(LivingEntity e, ServerLevel level, String id, int chance, int twice) {
        if (level.getRandom().nextInt(100) < chance)
            e.spawnAtLocation(level, SlimefunItems.stack(id).copyWithCount(level.getRandom().nextInt(100) < twice ? 2 : 1));
    }
}
