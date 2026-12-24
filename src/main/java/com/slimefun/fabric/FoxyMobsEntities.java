package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;

/** Vanilla-client compositions for FoxyMachines custom mobs and boss drops. */
public final class FoxyMobsEntities implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyMobsEntities::onDeath);
    }

    /**
     * Creates the upstream mob's vanilla base entity with visible name, health,
     * damage and gear. Boss bars, attack phases, summons and mount behavior
     * require custom entity support and are not represented here.
     */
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
            var maxHealth = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (maxHealth != null) maxHealth.setBaseValue(health);
            mob.setHealth((float) health);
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
        }
        level.addFreshEntity(entity);
        return entity;
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)) return;
        String name = entity.hasCustomName() && entity.getCustomName() != null
                ? entity.getCustomName().getString() : "";
        if (name.equals("Pixie Queen")) {
            ItemStack heart = SlimefunItems.stack("PIXIE_QUEEN_HEART");
            if (!heart.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), heart);
            level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(level, entity.getX(), entity.getY(),
                    entity.getZ(), 1400 + level.getRandom().nextInt(600)));
        } else if (name.equals("Pixie") && level.getRandom().nextFloat() < 0.5f) {
            ItemStack dust = SlimefunItems.stack("PIXIE_DUST");
            if (!dust.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), dust);
        }
    }
}
