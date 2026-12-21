package com.slimefun.fabric;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Port of upstream EntityDamageEvents trait handlers (62 methods): effects
 * triggered when the player attacks a living entity, plus the upstream
 * EntityDamagedListener damage pipeline (damageMod composition, charged and
 * segganesson special cases, quartz modification) driven from TinkerAttackMixin.
 */
public final class TinkerTraitEntityDamage {

    private TinkerTraitEntityDamage() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("EntityDamageEvents.headNice", TinkerTraitEntityDamage::headNice);
        handlers.put("EntityDamageEvents.headAluBrass", TinkerTraitEntityDamage::headAluBrass);
        handlers.put("EntityDamageEvents.headCopper", TinkerTraitEntityDamage::headCopper);
        handlers.put("EntityDamageEvents.rodAluminum", TinkerTraitEntityDamage::rodAluminum);
        handlers.put("EntityDamageEvents.charged", TinkerTraitEntityDamage::charged);
        handlers.put("EntityDamageEvents.headDuralium", TinkerTraitEntityDamage::headDuralium);
        handlers.put("EntityDamageEvents.headMagnesium", TinkerTraitEntityDamage::headMagnesium);
        handlers.put("EntityDamageEvents.headGold", TinkerTraitEntityDamage::headGold);
        handlers.put("EntityDamageEvents.headTin", TinkerTraitEntityDamage::headTin);
        handlers.put("EntityDamageEvents.headLead", TinkerTraitEntityDamage::headLead);
        handlers.put("EntityDamageEvents.linksIron", TinkerTraitEntityDamage::linksIron);
        handlers.put("EntityDamageEvents.headSteel", TinkerTraitEntityDamage::headSteel);
        handlers.put("EntityDamageEvents.headBrass", TinkerTraitEntityDamage::headBrass);
        handlers.put("EntityDamageEvents.rodAlubrass", TinkerTraitEntityDamage::rodAlubrass);
        handlers.put("EntityDamageEvents.headHard", TinkerTraitEntityDamage::headHard);
        handlers.put("EntityDamageEvents.headDamsteel", TinkerTraitEntityDamage::headDamsteel);
        handlers.put("EntityDamageEvents.headSingCopper", TinkerTraitEntityDamage::headSingCopper);
        handlers.put("EntityDamageEvents.headSingInfinity", TinkerTraitEntityDamage::headSingInfinity);
        handlers.put("EntityDamageEvents.headMetal", TinkerTraitEntityDamage::headMetal);
        handlers.put("EntityDamageEvents.rodMetal", TinkerTraitEntityDamage::rodMetal);
        handlers.put("EntityDamageEvents.headEarth", TinkerTraitEntityDamage::headEarth);
        handlers.put("EntityDamageEvents.rodVoid", TinkerTraitEntityDamage::rodVoid);
        handlers.put("EntityDamageEvents.headSingMagnesium", TinkerTraitEntityDamage::headSingMagnesium);
        handlers.put("EntityDamageEvents.headSingGold", TinkerTraitEntityDamage::headSingGold);
        handlers.put("EntityDamageEvents.headSingTin", TinkerTraitEntityDamage::headSingTin);
        handlers.put("EntityDamageEvents.headAdamantite", TinkerTraitEntityDamage::headAdamantite);
        handlers.put("EntityDamageEvents.headSingLead", TinkerTraitEntityDamage::headSingLead);
        handlers.put("EntityDamageEvents.headMagSteel", TinkerTraitEntityDamage::headMagSteel);
        handlers.put("EntityDamageEvents.rodSingAluminum", TinkerTraitEntityDamage::rodSingAluminum);
        handlers.put("EntityDamageEvents.headReinforcedDraconium", TinkerTraitEntityDamage::headReinforcedDraconium);
        handlers.put("EntityDamageEvents.headSegganesson", TinkerTraitEntityDamage::headSegganesson);
        handlers.put("EntityDamageEvents.headOsmiumSuperalloy", TinkerTraitEntityDamage::headOsmiumSuperalloy);
        handlers.put("EntityDamageEvents.rodOsmium", TinkerTraitEntityDamage::rodOsmium);
        handlers.put("EntityDamageEvents.headUnpatentabilum", TinkerTraitEntityDamage::headUnpatentabilum);
        handlers.put("EntityDamageEvents.rodRedstoneAlloy", TinkerTraitEntityDamage::rodRedstoneAlloy);
        handlers.put("EntityDamageEvents.headStarDust", TinkerTraitEntityDamage::headStarDust);
        handlers.put("EntityDamageEvents.rodStainlessSteel", TinkerTraitEntityDamage::rodStainlessSteel);
        handlers.put("EntityDamageEvents.headStainlessSteel", TinkerTraitEntityDamage::headStainlessSteel);
        handlers.put("EntityDamageEvents.headAdvancedAlloy", TinkerTraitEntityDamage::headAdvancedAlloy);
        handlers.put("EntityDamageEvents.rodRefinedIron", TinkerTraitEntityDamage::rodRefinedIron);
        handlers.put("EntityDamageEvents.headRefinedIron", TinkerTraitEntityDamage::headRefinedIron);
        handlers.put("EntityDamageEvents.headScrap", TinkerTraitEntityDamage::headScrap);
        handlers.put("EntityDamageEvents.rodIridium", TinkerTraitEntityDamage::rodIridium);
        handlers.put("EntityDamageEvents.plateMagnesium", TinkerTraitEntityDamage::plateMagnesium);
        handlers.put("EntityDamageEvents.gambesonSilicon", TinkerTraitEntityDamage::gambesonSilicon);
        handlers.put("EntityDamageEvents.plateZinc", TinkerTraitEntityDamage::plateZinc);
        handlers.put("EntityDamageEvents.linksCopper", TinkerTraitEntityDamage::linksCopper);
        handlers.put("EntityDamageEvents.gambesonLeather", TinkerTraitEntityDamage::gambesonLeather);
        handlers.put("EntityDamageEvents.plateBillon", TinkerTraitEntityDamage::plateBillon);
        handlers.put("EntityDamageEvents.plateCopper", TinkerTraitEntityDamage::plateCopper);
        handlers.put("EntityDamageEvents.plateSingCopper", TinkerTraitEntityDamage::plateSingCopper);
        handlers.put("EntityDamageEvents.linksAdamantite", TinkerTraitEntityDamage::linksAdamantite);
        handlers.put("EntityDamageEvents.plateSingMagnesium", TinkerTraitEntityDamage::plateSingMagnesium);
        handlers.put("EntityDamageEvents.linksSingIron", TinkerTraitEntityDamage::linksSingIron);
        handlers.put("EntityDamageEvents.plateSingZinc", TinkerTraitEntityDamage::plateSingZinc);
        handlers.put("EntityDamageEvents.linksSingCopper", TinkerTraitEntityDamage::linksSingCopper);
        handlers.put("EntityDamageEvents.plateMagic", TinkerTraitEntityDamage::plateMagic);
        handlers.put("EntityDamageEvents.linksSegganesson", TinkerTraitEntityDamage::linksSegganesson);
        handlers.put("EntityDamageEvents.linksScrap", TinkerTraitEntityDamage::linksScrap);
        handlers.put("EntityDamageEvents.plateScrap", TinkerTraitEntityDamage::plateScrap);
        handlers.put("EntityDamageEvents.binderLeather", TinkerTraitEntityDamage::binderLeather);
        handlers.put("EntityDamageEvents.headDaxiStrength", TinkerTraitEntityDamage::headDaxiStrength);
    }

    private static void dust(ServerLevel level, Entity entity, int rgb, int count, double spread) {
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(rgb, 1.0f),
                entity.getX(), entity.getY() + 0.5, entity.getZ(), count, spread, spread, spread, 1);
    }

    static void headNice(TinkerTraits.Friend friend) {
        friend.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Nice"));
    }

    static void headAluBrass(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 4) == 1) {
            Entity entity = friend.damagedEntity;
            double x = entity.getX() + ThreadLocalRandom.current().nextInt(-25, 26);
            double y = entity.getY() + ThreadLocalRandom.current().nextInt(0, 5);
            double z = entity.getZ() + ThreadLocalRandom.current().nextInt(-25, 26);
            if (entity.level().getBlockState(net.minecraft.core.BlockPos.containing(x, y, z)).isAir()) {
                entity.teleportTo(x, y, z);
            }
        }
    }

    static void headCopper(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
        friend.toolExpMod += 1;
    }

    static void rodAluminum(TinkerTraits.Friend friend) {
        friend.toolExpMod += 0.5;
    }

    static void charged(TinkerTraits.Friend friend) {
        friend.charged++;
    }

    static void headDuralium(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
        friend.toolExpMod = 0;
    }

    static void headMagnesium(TinkerTraits.Friend friend) {
        int rnd = ThreadLocalRandom.current().nextInt(1, 100);
        if (rnd < TinkerTraits.activeLevel(friend) * 5) {
            friend.damagedEntity.setRemainingFireTicks(100);
        }
    }

    static void headGold(TinkerTraits.Friend friend) {
        friend.damageMod -= 1;
    }

    static void headTin(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
    }

    static void headLead(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 5) == 1 && friend.damagedEntity instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0, true, true, false));
        }
    }

    static void linksIron(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.1;
        friend.playerExpMod += 0.1;
    }

    static void headSteel(TinkerTraits.Friend friend) {
        dust((ServerLevel) friend.damagedEntity.level(), friend.damagedEntity, 0xFF0000, 50, 1.5);
    }

    static void headBrass(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
    }

    static void rodAlubrass(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
        friend.toolExpMod += 0.5;
        friend.playerExpMod += 0.5;
    }

    static void headHard(TinkerTraits.Friend friend) {
        if (friend.damagedEntity instanceof LivingEntity living) {
            TinkerTraits.push(living, friend.player.position(), 3);
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3));
            dust((ServerLevel) living.level(), living, 0x5A461E, 25, 1);
        }
    }

    static void headDamsteel(TinkerTraits.Friend friend) {
        Player player = friend.player;
        if (TinkerTraits.day(player.level())) {
            friend.damageMod -= 0.5;
        } else {
            friend.damageMod += 0.5;
        }
        if (ThreadLocalRandom.current().nextInt(1, 4) == 1) {
            player.setHealth(Math.min(player.getHealth() + 1, (float) player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)));
        }
    }

    static void headSingCopper(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
        friend.toolExpMod += 2;
    }

    static void headSingInfinity(TinkerTraits.Friend friend) {
        friend.damageMod += 2;
        friend.toolExpMod += 2;
    }

    static void headMetal(TinkerTraits.Friend friend) {
        friend.damageMod += 1;
    }

    static void rodMetal(TinkerTraits.Friend friend) {
        friend.metalCheck = true;
    }

    static void headEarth(TinkerTraits.Friend friend) {
        if (friend.damagedEntity instanceof LivingEntity living) {
            TinkerTraits.push(living, friend.player.position(), 7);
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3));
            dust((ServerLevel) living.level(), living, 0x14961E, 25, 1);
        }
    }

    static void rodVoid(TinkerTraits.Friend friend) {
        if (friend.player.level().dimension() == Level.END) {
            friend.damageMod += 2;
        } else {
            friend.damageMod += 1;
        }
    }

    static void headSingMagnesium(TinkerTraits.Friend friend) {
        int rnd = ThreadLocalRandom.current().nextInt(1, 100);
        if (rnd < TinkerTraits.activeLevel(friend) * 10) {
            friend.damagedEntity.setRemainingFireTicks(200);
            ServerLevel level = (ServerLevel) friend.damagedEntity.level();
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, friend.damagedEntity.getX(),
                    friend.damagedEntity.getY() + 0.5, friend.damagedEntity.getZ(), 25, 1, 1, 1, 1);
        }
    }

    static void headSingGold(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
    }

    static void headSingTin(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
    }

    static void headAdamantite(TinkerTraits.Friend friend) {
        friend.playerExpMod += 0.5;
    }

    static void headSingLead(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 3) == 1 && friend.damagedEntity instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 2, true, true, false));
        }
    }

    static void headMagSteel(TinkerTraits.Friend friend) {
        ServerLevel level = (ServerLevel) friend.damagedEntity.level();
        dust(level, friend.damagedEntity, 0xC83232, 30, 3);
        dust(level, friend.damagedEntity, 0xDC144B, 30, 3);
        dust(level, friend.damagedEntity, 0xFA4B0A, 30, 3);
    }

    static void rodSingAluminum(TinkerTraits.Friend friend) {
        friend.toolExpMod += 1;
    }

    static void headReinforcedDraconium(TinkerTraits.Friend friend) {
        if (!(friend.damagedEntity instanceof EnderDragon)) {
            return;
        }
        int stacks = TinkerTraits.Draconic.activeStacks(friend.player.getUUID());
        if (stacks > 0) {
            friend.damageMod += 0.1 * stacks;
        }
    }

    static void headSegganesson(TinkerTraits.Friend friend) {
        friend.segganesson++;
        friend.segganessonDamage += friend.initialDamage;
    }

    static void headOsmiumSuperalloy(TinkerTraits.Friend friend) {
        int rnd = ThreadLocalRandom.current().nextInt(0, 10);
        friend.damageMod += rnd == 0 ? 2 : 0.5;
    }

    static void rodOsmium(TinkerTraits.Friend friend) {
        if (friend.damagedEntity instanceof LivingEntity living
                && friend.damagedEntity.getType() == net.minecraft.world.entity.EntityTypes.ENDERMAN) {
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 5, true, true, false));
        }
    }

    static void headUnpatentabilum(TinkerTraits.Friend friend) {
        if (TinkerTraits.day(friend.player.level())) {
            friend.playerExpMod += 1;
            friend.toolExpMod += 1;
        }
    }

    static void rodRedstoneAlloy(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 3) == 1) {
            ServerLevel level = (ServerLevel) friend.damagedEntity.level();
            net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(
                    net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
            bolt.setPos(friend.damagedEntity.position());
            level.addFreshEntity(bolt);
        }
    }

    static void headStarDust(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
        dust((ServerLevel) friend.damagedEntity.level(), friend.damagedEntity, 0xF0E664, 60, 3);
    }

    static void rodStainlessSteel(TinkerTraits.Friend friend) {
        if (friend.damagedEntity instanceof Animal) {
            Player player = friend.player;
            var food = player.getFoodData();
            food.setFoodLevel(Math.min(food.getFoodLevel() + 1, 20));
            food.setSaturation(Math.min(food.getSaturationLevel() + 1, food.getFoodLevel()));
        }
    }

    static void headStainlessSteel(TinkerTraits.Friend friend) {
        ServerLevel level = (ServerLevel) friend.damagedEntity.level();
        dust(level, friend.damagedEntity, 0xC83232, 60, 3);
        dust(level, friend.damagedEntity, 0xDC144B, 60, 3);
        dust(level, friend.damagedEntity, 0xFA4B0A, 60, 3);
    }

    static void headAdvancedAlloy(TinkerTraits.Friend friend) {
        // Cleave: nearby living entities (except the primary target) take the
        // initial damage, once per second per entity (cooldown on the entity is
        // tracked in a transient map rather than hidden entity NBT).
        ServerLevel level = (ServerLevel) friend.player.level();
        for (Entity entity : level.getEntities(friend.player, friend.player.getBoundingBox().inflate(2))) {
            if (!(entity instanceof LivingEntity living) || entity == friend.damagedEntity) {
                continue;
            }
            if (CLEAVE_COOLDOWN.getOrDefault(entity.getUUID(), 0L) > System.currentTimeMillis()) {
                continue;
            }
            CLEAVE_COOLDOWN.put(entity.getUUID(), System.currentTimeMillis() + 1000);
            living.hurtServer(level, friend.player.damageSources().playerAttack(friend.player),
                    (float) friend.initialDamage);
            dust(level, living, 0xFA4B0A, 2, 1);
        }
    }

    private static final java.util.Map<java.util.UUID, Long> CLEAVE_COOLDOWN = new java.util.HashMap<>();

    static void rodRefinedIron(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
        ServerLevel level = (ServerLevel) friend.damagedEntity.level();
        dust(level, friend.damagedEntity, 0xC83232, 30, 3);
        dust(level, friend.damagedEntity, 0x32C832, 30, 3);
        dust(level, friend.damagedEntity, 0x3232C8, 30, 3);
    }

    static void headRefinedIron(TinkerTraits.Friend friend) {
        int level = TinkerTraits.activeLevel(friend);
        if (level >= 10) {
            friend.damageMod += level * 0.1;
        }
    }

    static void headScrap(TinkerTraits.Friend friend) {
        friend.toolExpMod = 0;
    }

    static void rodIridium(TinkerTraits.Friend friend) {
        ItemStack tool = friend.tool;
        if (!TinkerTraits.onCooldown(tool, "WARP")) {
            // Rotate the victim to face the same direction as the player.
            friend.damagedEntity.setYRot(friend.player.getYRot());
            friend.damagedEntity.setXRot(friend.player.getXRot());
            TinkerTraits.setCooldown(tool, "WARP", 20000);
        } else {
            friend.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("This skill is on cooldown"));
        }
    }

    static void plateMagnesium(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.25;
    }

    static void gambesonSilicon(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.05 * TinkerTraits.activeLevel(friend));
    }

    static void plateZinc(TinkerTraits.Friend friend) {
        if (isFacingAway(friend.player, friend.damagedEntity)) {
            friend.damageMod += 1;
        }
    }

    static void linksCopper(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.2;
        friend.incrementItemExpMod(0.2);
    }

    static void gambesonLeather(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.1);
    }

    static void plateBillon(TinkerTraits.Friend friend) {
        if (friend.damagedEntity instanceof LivingEntity living) {
            friend.cancelEvent = true;
            living.setHealth(Math.min((float) living.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH),
                    living.getHealth() + (float) friend.initialDamage));
        }
    }

    static void plateCopper(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.2);
    }

    static void plateSingCopper(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.4);
    }

    static void linksAdamantite(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.1);
        friend.playerExpMod += 0.1;
    }

    static void plateSingMagnesium(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.5;
    }

    static void linksSingIron(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.1;
        friend.playerExpMod += 0.2;
    }

    static void plateSingZinc(TinkerTraits.Friend friend) {
        if (isFacingAway(friend.player, friend.damagedEntity)) {
            friend.damageMod += 1;
        }
    }

    static void linksSingCopper(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.2;
        friend.incrementItemExpMod(0.4);
    }

    static void plateMagic(TinkerTraits.Friend friend) {
        ServerLevel level = (ServerLevel) friend.damagedEntity.level();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 3; i++) {
            dust(level, friend.damagedEntity,
                    (random.nextInt(256) << 16) | (random.nextInt(256) << 8) | random.nextInt(256), 30, 3);
        }
    }

    static void linksSegganesson(TinkerTraits.Friend friend) {
        // upstream: attacking a monster adds souls/10000 to the damage mod and
        // killing blows increment the hidden soul count. Verbatim port including
        // the upstream Math.max(souls + 1, 10000) quirk (kills jump the counter
        // straight to 10000) — documented in the pack description.
        if (!(friend.damagedEntity instanceof net.minecraft.world.entity.monster.Monster)) {
            return;
        }
        ItemStack armor = friend.activeStack;
        if (armor.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.CustomData data = armor.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                : data.copyTag();
        long souls = tag.getLong("tinker_souls").orElse(0L);
        friend.damageMod += souls / 10000.0;
        if (friend.initialDamage >= ((net.minecraft.world.entity.LivingEntity) friend.damagedEntity).getHealth()) {
            souls = Math.max(souls + 1, 10000L);
            tag.putLong("tinker_souls", souls);
            armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
        }
    }

    static void linksScrap(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(2);
    }

    static void plateScrap(TinkerTraits.Friend friend) {
        friend.playerExpMod += 4;
    }

    static void binderLeather(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.5);
    }

    static void headDaxiStrength(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(20, 100)) {
            friend.damageMod += 1;
        }
    }

    /** Upstream EntityUtils.isFacingAway: the damaged entity is behind the player. */
    private static boolean isFacingAway(Player player, Entity entity) {
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 toEntity = entity.position().subtract(player.position()).normalize();
        return direction.dot(toEntity) < 0;
    }

    /**
     * Upstream EntityDamagedListener pipeline, driven from TinkerAttackMixin:
     * compose damageMod from tool + armour traits and the quartz modification,
     * apply charged/segganesson specials, settle potion effects, and compute
     * the final damage. Returns the modified damage value.
     */
    public static float applyDamagePipeline(Player player, Entity target, float damage) {
        if (!(target instanceof LivingEntity living)) {
            return damage;
        }
        ItemStack held = player.getMainHandItem();
        boolean tool = TinkerProgression.isTool(held);
        boolean armour = false;
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            if (TinkerProgression.isArmour(player.getItemBySlot(slot))) {
                armour = true;
                break;
            }
        }
        if (!tool && !armour) {
            return damage;
        }

        TinkerTraits.Friend friend = new TinkerTraits.Friend((net.minecraft.server.level.ServerPlayer) player);
        friend.damagedEntity = living;
        friend.initialDamage = damage;
        if (tool) {
            TinkerTraits.runToolEvent("ENTITY_DAMAGED", friend, held);
        }
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                TinkerTraits.runArmourEvent("ENTITY_DAMAGED", friend, piece, slot);
            }
        }

        // Upstream modCheckQuartz composes into the same damageMod.
        int quartz = TinkerMods.state(held, "QUARTZ").level();
        if (quartz > 0) {
            friend.damageMod += quartz * 0.2;
        }

        TinkerTraits.settlePotionEffects(friend);

        if (friend.cancelEvent) {
            return 0;
        }
        ServerLevel level = (ServerLevel) living.level();
        if (friend.segganesson == 10) {
            damage += (float) friend.segganessonDamage;
            dust(level, living, 0x3278C8, 50, 1);
        }
        if (friend.charged >= 2 && ThreadLocalRandom.current().nextInt(1, 6) == 1) {
            friend.damageMod *= 3;
            dust(level, living, 0xFFFF00, 50, 1);
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 99));
        }
        double result = friend.damageOverride != null ? friend.damageOverride : damage * friend.damageMod;
        return (float) Math.max(result, 0);
    }
}
