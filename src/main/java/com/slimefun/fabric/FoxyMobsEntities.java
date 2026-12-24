package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;

/** Vanilla-client compositions for FoxyMachines custom mobs and boss drops. */
public final class FoxyMobsEntities implements ModInitializer {
    private static final String TAG = "foxymachines:mob/";

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyMobsEntities::onDeath);
        UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer p
                ? useEgg(p, hand) : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> player instanceof ServerPlayer p
                ? useEgg(p, hand) : InteractionResult.PASS);
    }

    private static InteractionResult useEgg(ServerPlayer player, InteractionHand hand) {
        if (player.isSpectator()) return InteractionResult.PASS;
        var egg = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(egg);
        if (!"PIXIE_QUEEN_SPAWN_EGG".equals(id) && !"HEADLESS_HORSEMAN_SPAWN_EGG".equals(id)) {
            return InteractionResult.PASS;
        }
        var level = player.level();
        if (!FoxyMachinesMechanics.enabled(player, id) || !level.mayInteract(player, player.blockPosition())) {
            return InteractionResult.FAIL;
        }
        String boss = id.substring(0, id.length() - "_SPAWN_EGG".length());
        if (spawn(level, boss, player.getX(), player.getY(), player.getZ()) == null) {
            return InteractionResult.FAIL;
        }
        egg.consume(1, player);
        return InteractionResult.SUCCESS_SERVER;
    }

    public static LivingEntity spawn(ServerLevel level, String id, double x, double y, double z) {
        EntityType<? extends LivingEntity> type = switch (id) {
            case "PIXIE", "PIXIE_QUEEN" -> net.minecraft.world.entity.EntityTypes.VEX;
            case "HELLDOG" -> net.minecraft.world.entity.EntityTypes.WOLF;
            case "HEADLESS_HORSEMAN" -> net.minecraft.world.entity.EntityTypes.SKELETON;
            case "SKELETON_HORSE" -> net.minecraft.world.entity.EntityTypes.SKELETON_HORSE;
            default -> null;
        };
        if (type == null) return null;
        LivingEntity entity = type.create(level, EntitySpawnReason.COMMAND);
        if (entity == null) return null;
        entity.setPos(x, y, z);
        double health = switch (id) {
            case "PIXIE" -> 5;
            case "PIXIE_QUEEN" -> 800;
            case "HELLDOG" -> 30;
            case "SKELETON_HORSE" -> 132;
            default -> 1;
        };
        if (entity instanceof Mob mob) {
            var maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
            if (maxHealth != null) maxHealth.setBaseValue(health);
            mob.setHealth((float) health);
            mob.setPersistenceRequired();
        }
        String name = switch (id) {
            case "PIXIE" -> "Pixie";
            case "PIXIE_QUEEN" -> "Pixie Queen";
            case "HELLDOG" -> "Helldog";
            case "HEADLESS_HORSEMAN" -> "Headless Horseman";
            default -> "";
        };
        if (!name.isEmpty()) {
            entity.setCustomName(net.minecraft.network.chat.Component.literal(name));
            entity.setCustomNameVisible(true);
        }
        if (entity instanceof Vex vex) {
            var damage = vex.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(id.equals("PIXIE_QUEEN") ? 28 : 24);
            if (id.equals("PIXIE_QUEEN")) vex.setGlowingTag(true);
        } else if (entity instanceof Wolf wolf) {
            wolf.startPersistentAngerTimer();
            wolf.setPersistentAngerEndTime(Long.MAX_VALUE);
            wolf.igniteForTicks(1_000_000);
            var damage = wolf.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(26);
        } else if (entity instanceof Skeleton skeleton && id.equals("HEADLESS_HORSEMAN")) {
            skeleton.setInvisible(true);
            skeleton.setItemSlot(EquipmentSlot.FEET, new ItemStack(net.minecraft.world.item.Items.NETHERITE_BOOTS));
            skeleton.setItemSlot(EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS));
            skeleton.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
            skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.CARVED_PUMPKIN));
            for (var slot : new EquipmentSlot[] {EquipmentSlot.FEET, EquipmentSlot.LEGS,
                    EquipmentSlot.CHEST, EquipmentSlot.HEAD}) skeleton.setDropChance(slot, 0);
            var damage = skeleton.getAttribute(Attributes.ATTACK_DAMAGE);
            if (damage != null) damage.setBaseValue(28);
        } else if (id.equals("SKELETON_HORSE")) {
            var armor = entity.getAttribute(Attributes.ARMOR);
            if (armor != null) armor.setBaseValue(30);
            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.RESISTANCE, -1, 4, false, false));
        }
        entity.addTag(TAG + id);
        if (!level.addFreshEntity(entity)) return null;
        if (id.equals("HEADLESS_HORSEMAN")) {
            var horse = spawn(level, "SKELETON_HORSE", x, y, z);
            if (horse != null) entity.startRiding(horse, true, false);
        }
        return entity;
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)) return;
        if (entity.entityTags().contains(TAG + "PIXIE_QUEEN")) {
            reward(level, entity, "PIXIE_QUEEN_HEART", 1400, 600);
        } else if (entity.entityTags().contains(TAG + "HEADLESS_HORSEMAN")) {
            reward(level, entity, "VILE_PUMPKIN", 2000, 800);
        } else if (entity.entityTags().contains(TAG + "PIXIE") && level.getRandom().nextFloat() < 0.5f) {
            ItemStack dust = SlimefunItems.stack("PIXIE_DUST");
            if (!dust.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), dust);
        }
    }

    private static void reward(ServerLevel level, LivingEntity entity, String id, int baseXp, int range) {
        entity.spawnAtLocation(level, SlimefunItems.stack(id));
        level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(level, entity.getX(), entity.getY(),
                entity.getZ(), baseXp + level.getRandom().nextInt(range)));
    }
}
