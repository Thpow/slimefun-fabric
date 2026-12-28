package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Rank passives for ranks 1-2 (slice 1). Personal and bounded: no items, no
 * energy, no machine throughput. Abilities (Listen, raking) arrive with their
 * practice slices.
 *
 * Rank 1: hunger drains 20% slower — implemented as a 20% refund chance per
 *   shank lost, so it never creates food, only slows the drain.
 * Rank 2: +50% sneaking speed while sneaking; farmland trample protection lives
 *   in {@code mixin/StillTrampleMixin} (integrator wiring).
 */
public final class StillSiddhi {

    private StillSiddhi() {}

    private static final Identifier SNEAK_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_sneak_speed");
    private static final Map<UUID, Integer> lastFood = new HashMap<>();
    private static int tick = 0;

    public static void tickPassives(MinecraftServer server) {
        if (++tick % 20 != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int rank = StillPath.rank(storage, player.getUUID());
            if (rank >= 1) {
                hungerPassive(player);
            }
            sneakPassive(player, rank >= 2);
        }
    }

    private static void hungerPassive(ServerPlayer player) {
        int food = player.getFoodData().getFoodLevel();
        Integer last = lastFood.put(player.getUUID(), food);
        if (last != null && food < last) {
            // refund 20% of lost shanks in expectation, never above the previous level
            int lost = last - food;
            for (int i = 0; i < lost; i++) {
                if (player.level().getRandom().nextFloat() < 0.2f) {
                    player.getFoodData().setFoodLevel(Math.min(last, food + 1));
                    break;
                }
            }
        }
    }

    private static void sneakPassive(ServerPlayer player, boolean active) {
        var attribute = player.getAttribute(Attributes.SNEAKING_SPEED);
        if (attribute == null) {
            return;
        }
        boolean present = attribute.getModifier(SNEAK_MOD) != null;
        boolean want = active && player.isShiftKeyDown();
        if (want && !present) {
            attribute.addTransientModifier(new AttributeModifier(SNEAK_MOD, 0.5,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else if (!want && present) {
            attribute.removeModifier(SNEAK_MOD);
        }
    }
}
