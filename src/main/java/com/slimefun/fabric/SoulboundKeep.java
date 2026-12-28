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
    private static final Map<UUID, Map<Integer, ItemStack>> PENDING_SLOTS = new HashMap<>();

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

    /** Slot-indexed variant: full-inventory keeps (rank 12) must restore armor
     *  and the offhand to their own slots — a flat add() overflows a full
     *  inventory and scatters the overflow on the ground. */
    public static void stashSlotted(UUID player, Map<Integer, ItemStack> slots) {
        PENDING_SLOTS.computeIfAbsent(player, k -> new HashMap<>()).putAll(slots);
    }

    public static void register() {
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            if (alive) {
                return;
            }
            List<ItemStack> kept = PENDING.remove(oldPlayer.getUUID());
            Map<Integer, ItemStack> slotted = PENDING_SLOTS.remove(oldPlayer.getUUID());
            if ((kept == null && slotted == null)
                    || !(newPlayer.level() instanceof net.minecraft.server.level.ServerLevel sl)
                    || sl.getGameRules().get(GameRules.KEEP_INVENTORY)) {
                return;
            }
            if (slotted != null) {
                for (var entry : slotted.entrySet()) {
                    if (entry.getKey() >= 0
                            && entry.getKey() < newPlayer.getInventory().getContainerSize()) {
                        newPlayer.getInventory().setItem(entry.getKey(), entry.getValue());
                    } else if (!newPlayer.getInventory().add(entry.getValue())) {
                        newPlayer.level().addFreshEntity(new ItemEntity(
                                newPlayer.level(), newPlayer.getX(), newPlayer.getY() + 0.5,
                                newPlayer.getZ(), entry.getValue()));
                    }
                }
            }
            if (kept != null) {
                for (ItemStack stack : kept) {
                    if (!newPlayer.getInventory().add(stack)) {
                        ServerPlayer sp = newPlayer;
                        sp.level()
                                .addFreshEntity(new ItemEntity(
                                        sp.level(), sp.getX(), sp.getY() + 0.5, sp.getZ(), stack));
                    }
                }
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (alive) {
                return;
            }
            // rank 12: death puts the player back on their seat
            var storage = SlimefunStorage.get(newPlayer.level().getServer());
            if (com.slimefun.fabric.still.StillPath.rank(storage, newPlayer.getUUID()) < 12) {
                return;
            }
            String seatKey = storage.still(newPlayer.getUUID()).getStringOr("seat", "");
            if (seatKey.isEmpty()) {
                return;
            }
            String[] parts = seatKey.split(";");
            if (parts.length != 4) {
                return;
            }
            try {
                var level = newPlayer.level().getServer().getLevel(
                        net.minecraft.resources.ResourceKey.create(
                                net.minecraft.core.registries.Registries.DIMENSION,
                                net.minecraft.resources.Identifier.parse(parts[0])));
                if (level == null) {
                    return;
                }
                newPlayer.teleportTo(level, Integer.parseInt(parts[1]) + 0.5,
                        Integer.parseInt(parts[2]) + 1.0, Integer.parseInt(parts[3]) + 0.5,
                        java.util.Set.of(), newPlayer.getYRot(), newPlayer.getXRot(), true);
            } catch (NumberFormatException ignored) {
            }
        });
    }
}
