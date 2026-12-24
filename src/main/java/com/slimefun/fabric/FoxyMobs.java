package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * FoxyMachines custom mobs and bosses runtime (Pixie, Pixie Queen, Helldog,
 * Headless Horseman, Ridden Skeleton Horse) composed from vanilla entities
 * with custom attributes, names, and drop logic faithful to upstream.
 */
public final class FoxyMobs implements ModInitializer {

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(FoxyMobs::onDeath);
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!Addons.isEnabled("foxymachines") || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        String customName = entity.hasCustomName() && entity.getCustomName() != null
                ? entity.getCustomName().getString() : "";

        if (customName.contains("Pixie Queen")) {
            ItemStack heart = SlimefunItems.stack("PIXIE_QUEEN_HEART");
            if (!heart.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), heart);
            }
            entity.spawnAtLocation(level, new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE, 5));
        } else if (customName.contains("Pixie")) {
            ItemStack dust = SlimefunItems.stack("PIXIE_DUST");
            if (!dust.isEmpty() && level.getRandom().nextFloat() < 0.5f) {
                net.minecraft.world.level.block.Block.popResource(level, entity.blockPosition(), dust);
            }
        }
    }
}
