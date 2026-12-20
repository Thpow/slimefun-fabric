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

    private static final Map<EntityType<?>, List<Ingredient>> DROPS = new HashMap<>();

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
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(
                    Identifier.withDefaultNamespace(mob));
            if (type == null) {
                continue;
            }
            Ingredient out = Ingredient.sf(r.get("out").getAsString(),
                    r.has("outCount") ? r.get("outCount").getAsInt() : 1);
            DROPS.computeIfAbsent(type, k -> new ArrayList<>()).add(out);
        }
        if (!DROPS.isEmpty()) {
            SlimefunMod.LOGGER.info("Mob drops registered for {} entit(y|ies)", DROPS.size());
        }
    }

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            List<Ingredient> drops = DROPS.get(entity.getType());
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
            for (Ingredient drop : drops) {
                // SF4 RandomMobDrop: golem-drop-chance defaults to 75.
                if (drop.sfId() != null && drop.sfId().equals("BASIC_CIRCUIT_BOARD")
                        && living.level().getRandom().nextInt(100) >= 75) {
                    continue;
                }
                ItemStack stack = drop.stack();
                if (!stack.isEmpty()) {
                    living.spawnAtLocation(sl, stack);
                }
            }
        });
    }
}
