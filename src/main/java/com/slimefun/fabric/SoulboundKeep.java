package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Mirrors {@code SoulboundListener}: soulbound items are pulled out of the
 * inventory before {@code Player.die} drops it (see the mixin) and restored
 * to the respawned player via {@link ServerPlayerEvents#COPY_FROM}.
 */
public final class SoulboundKeep {

    private static final Set<String> SOULBOUND = Set.of(
            "SOULBOUND_SWORD",
            "SOULBOUND_BOW",
            "SOULBOUND_TRIDENT",
            "SOULBOUND_PICKAXE",
            "SOULBOUND_AXE",
            "SOULBOUND_SHOVEL",
            "SOULBOUND_HOE",
            "SOULBOUND_HELMET",
            "SOULBOUND_CHESTPLATE",
            "SOULBOUND_LEGGINGS",
            "SOULBOUND_BOOTS",
            "SOULBOUND_ELYTRA",
            "SOULBOUND_BACKPACK",
            "INFINITY_CROWN",
            "INFINITY_CHESTPLATE",
            "INFINITY_LEGGINGS",
            "INFINITY_BOOTS",
            "INFINITY_MATRIX",
            "INFINITY_SHIELD",
            "INFINITY_BLADE",
            "INFINITY_PICKAXE",
            "INFINITY_AXE",
            "INFINITY_SHOVEL",
            "INFINITY_BOW",
            "ESSENCE_OF_AFTERLIFE");

    private static final Map<UUID, List<ItemStack>> PENDING = new HashMap<>();

    public static boolean isSoulbound(ItemStack stack) {
        if (TinkerTools.cannotDrop(stack)) {
            return true;
        }
        String id = SlimefunItems.idOf(stack);
        if (id != null && SOULBOUND.contains(id)) {
            return true;
        }
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr("soulbound", false);
    }

    public static void stash(UUID player, List<ItemStack> stacks) {
        PENDING.computeIfAbsent(player, k -> new ArrayList<>()).addAll(stacks);
    }

    public static void register() {
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            if (alive) {
                return;
            }
            List<ItemStack> kept = PENDING.remove(oldPlayer.getUUID());
            if (kept == null
                    || !(newPlayer.level() instanceof net.minecraft.server.level.ServerLevel sl)
                    || sl.getGameRules().get(GameRules.KEEP_INVENTORY)) {
                return;
            }
            for (ItemStack stack : kept) {
                if (!newPlayer.getInventory().add(stack)) {
                    ServerPlayer sp = newPlayer;
                    sp.level()
                            .addFreshEntity(new ItemEntity(
                                    sp.level(), sp.getX(), sp.getY() + 0.5, sp.getZ(), stack));
                }
            }
        });
    }
}
