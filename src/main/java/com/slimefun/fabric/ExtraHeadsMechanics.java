package com.slimefun.fabric;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.api.ModInitializer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * ExtraHeads addon mechanics: 5% chance to drop mob heads on player kills,
 * multiplied by 1.8 when killed with SWORD_OF_BEHEADING.
 * 
 * Upstream: io.github.thebusybiscuit.extraheads.listeners.HeadListener
 * - Base chance: 5% (configurable, default in config.yml)
 * - Sword of Beheading multiplier: 1.8x (configurable, default in config.yml)
 * - Result: 5% base → 9% with sword
 * 
 * This port uses fixed upstream defaults; the MOB_DROP recipes in extraheads.json
 * define which entity types drop which head items.
 */
public final class ExtraHeadsMechanics implements ModInitializer {

    private static final double BASE_CHANCE = 5.0;
    private static final double BEHEADING_MULTIPLIER = 1.8;

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register(ExtraHeadsMechanics::onKill);
    }

    private static void onKill(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (entity.level() instanceof ServerLevel level) {
            onKill(entity, source, level.getRandom().nextInt(100));
        }
    }

    /** Roll is explicit in the testable overload; production passes nextInt(100),
     *  matching upstream ThreadLocalRandom.current().nextInt(100). */
    static void onKill(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source,
            int roll) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Player killer = entity.getKillCredit() instanceof Player p ? p : null;

        // Find matching MOB_DROP recipe for this entity type
        EntityType<?> type = entity.getType();
        String sfHeadId = findHeadForEntity(type);
        if (sfHeadId == null) {
            return;
        }

        // Check addon enabled
        if (SlimefunItems.disabledFor(level.getServer(), sfHeadId)) {
            return;
        }

        // Calculate chance: base 5%, multiplied by 1.8 if using Sword of Beheading
        double chance = BASE_CHANCE;
        if (killer instanceof ServerPlayer serverPlayer) {
            ItemStack weapon = serverPlayer.getMainHandItem();
            if ("SWORD_OF_BEHEADING".equals(SlimefunItems.idOf(weapon))
                    && !SlimefunItems.disabledFor(level.getServer(), "SWORD_OF_BEHEADING")) {
                chance *= BEHEADING_MULTIPLIER;
            }
        }

        // Roll and drop
        if (roll < chance) {
            ItemStack head = SlimefunItems.stack(sfHeadId);
            if (!head.isEmpty()) {
                entity.spawnAtLocation(level, head);
            }
        }
    }

    /**
     * Find the Slimefun head item ID for the given entity type by scanning
     * DECAPITATION recipes. Returns null if no match.
     */
    private static String findHeadForEntity(EntityType<?> type) {
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        
        // Scan recipes for DECAPITATION with a matching entity
        for (var el : SlimefunData.recipes) {
            var r = el.getAsJsonObject();
            if (!"DECAPITATION".equals(r.get("type").getAsString())
                    || !"extra_heads".equals(r.get("group").getAsString())) {
                continue;
            }
            var center = r.getAsJsonArray("grid").get(4);
            if (center.isJsonNull() || !center.getAsJsonObject().has("mob")) {
                continue;
            }
            String mob = center.getAsJsonObject().get("mob").getAsString().toLowerCase();
            if (!(entityId.equals(mob) || entityId.equals("minecraft:" + mob))) {
                continue;
            }
            
            // Check if this is an ExtraHeads recipe (not SoulJar or other)
            boolean hasCustomInput = false;
            for (int i = 0; i < r.getAsJsonArray("grid").size(); i++) {
                if (i != 4 && !r.getAsJsonArray("grid").get(i).isJsonNull()) {
                    hasCustomInput = true;
                    break;
                }
            }
            if (hasCustomInput) {
                continue; // SoulJar or other mechanic
            }
            
            // Check if the output starts with one of the ExtraHeads prefixes
            String out = r.get("out").getAsString();
            if (out.endsWith("_HEAD") && !out.equals("PLAYER_HEAD")) {
                return out;
            }
        }
        return null;
    }
}
