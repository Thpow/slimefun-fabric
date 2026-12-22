package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.slimefun.fabric.crafting.Ingredient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * MOB_DROP recipes: a Slimefun item added to a mob's drops when killed by a
 * player. The mob comes from the recipe's center slot (a head named after
 * the entity), mirroring {@code RecipeType.registerMobDrop}.
 */
public final class MobDrops {

    private record Drop(Ingredient item, double chance) {}
    private static final Map<EntityType<?>, List<Drop>> DROPS = new HashMap<>();

    public static void init() {
        for (JsonElement el : SlimefunData.recipes) {
            var r = el.getAsJsonObject();
            if (!"MOB_DROP".equals(r.get("type").getAsString())) {
                continue;
            }
            JsonElement center = r.getAsJsonArray("grid").get(4);
            if (center.isJsonNull() || !center.getAsJsonObject().has("mob")) {
                continue;
            }
            String mob = center.getAsJsonObject().get("mob").getAsString().toLowerCase();
            EntityType<?> type = EntityLookup.byId(mob);
            if (type == null) {
                continue;
            }
            boolean hasCustomInput = false;
            for (int i = 0; i < r.getAsJsonArray("grid").size(); i++) {
                if (i != 4 && !r.getAsJsonArray("grid").get(i).isJsonNull()) {
                    hasCustomInput = true;
                    break;
                }
            }
            if (hasCustomInput) {
                // SoulJars displays its empty-jar input in the recipe grid,
                // but upstream consumes it in its own death listener rather
                // than as a free mob drop.
                continue;
            }
            Ingredient out = Ingredient.sf(r.get("out").getAsString(),
                    r.has("outCount") ? r.get("outCount").getAsInt() : 1);
            double chance = r.has("chance") ? r.get("chance").getAsDouble() : 1.0;
            DROPS.computeIfAbsent(type, k -> new ArrayList<>()).add(new Drop(out, chance));
        }
        if (!DROPS.isEmpty()) {
            SlimefunMod.LOGGER.info("Mob drops registered for {} entit(y|ies)", DROPS.size());
        }
    }

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            List<Drop> drops = DROPS.get(entity.getType());
            if (drops == null || drops.isEmpty()) {
                return;
            }
            LivingEntity living = entity;
            if (!(living.getKillCredit() instanceof Player)) {
                return;
            }
            if (!(living.level() instanceof net.minecraft.server.level.ServerLevel sl)) {
                return;
            }
            // upstream SwordOfBeheading: 30% beheading base handled by head
            // chance data; the sword multiplies head-drop odds (x1.8 upstream)
            boolean beheading = false;
            if (living.getKillCredit() instanceof Player p) {
                String wid = SlimefunItems.idOf(p.getMainHandItem());
                beheading = wid != null && wid.equals("SWORD_OF_BEHEADING");
            }
            for (Drop drop : drops) {
                // upstream RandomMobDrop: per-recipe chance (heads/plants ~5%).
                double chance = drop.chance();
                if (beheading && drop.item().sfId() != null
                        && drop.item().sfId().endsWith("_HEAD")) {
                    chance = Math.min(1.0, chance * 1.8);
                }
                if (chance < 1.0
                        && living.level().getRandom().nextDouble() >= chance) {
                    continue;
                }
                ItemStack stack = drop.item().stack();
                if (!stack.isEmpty()) {
                    living.spawnAtLocation(sl, stack);
                }
            }
        });
    }
}
