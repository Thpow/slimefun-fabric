package com.slimefun.fabric.addons;

import com.slimefun.fabric.SlimefunItems;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class ClayTechOxygen {
    private static final Pattern GAUGE = Pattern.compile("^Oxygen: (\\d+)/(\\d+)$");
    private static final Map<EquipmentSlot, String> PIECES = Map.of(
            EquipmentSlot.HEAD, "CT_SPACESUIT_HELMET",
            EquipmentSlot.CHEST, "CT_SPACESUIT_CHESTPLATE",
            EquipmentSlot.LEGS, "CT_SPACESUIT_LEGGINGS",
            EquipmentSlot.FEET, "CT_SPACESUIT_BOOTS");
    private static final Map<ServerPlayer, Long> NEXT_DRAIN = new WeakHashMap<>();

    public record Gauge(int current, int capacity) {}

    private ClayTechOxygen() {}

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> NEXT_DRAIN.keySet().removeIf(player ->
                player.isRemoved() || !"slimefun:the_moon".equals(player.level().dimension().identifier().toString())));
    }

    public static Gauge gauge(ItemStack stack) {
        var id = SlimefunItems.idOf(stack);
        var lore = stack.get(DataComponents.LORE);
        if (id == null || !PIECES.containsValue(id) || lore == null) {
            return null;
        }
        for (Component line : lore.lines()) {
            var match = GAUGE.matcher(line.getString());
            if (match.matches()) {
                return new Gauge(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)));
            }
        }
        return null;
    }

    public static void setOxygen(ItemStack stack, int amount, int capacity) {
        var lines = new ArrayList<>(stack.get(DataComponents.LORE).lines());
        lines.replaceAll(line -> GAUGE.matcher(line.getString()).matches()
                ? Component.literal("Oxygen: " + amount + "/" + capacity).setStyle(line.getStyle()) : line);
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    public static void resetDrain(ServerPlayer player) {
        NEXT_DRAIN.remove(player);
    }

    /** Returns whether ClayTech handled this Moon breath instead of Galactifun. */
    public static boolean tickMoon(ServerPlayer player, long now) {
        if (PIECES.entrySet().stream().noneMatch(piece ->
                piece.getValue().equals(SlimefunItems.idOf(player.getItemBySlot(piece.getKey()))))) {
            NEXT_DRAIN.remove(player);
            return false;
        }
        long next = NEXT_DRAIN.computeIfAbsent(player, ignored -> now + 1200);
        for (var piece : PIECES.entrySet()) {
            ItemStack stack = player.getItemBySlot(piece.getKey());
            var gauge = gauge(stack);
            if (!piece.getValue().equals(SlimefunItems.idOf(stack)) || gauge == null || gauge.current() <= 0) {
                player.setHealth(Math.max(0, player.getHealth() - 5));
                player.sendOverlayMessage(Component.literal("You need a full ClayTech spacesuit with oxygen."));
                return true;
            }
        }
        if (now >= next) {
            for (EquipmentSlot slot : PIECES.keySet()) {
                ItemStack stack = player.getItemBySlot(slot);
                var gauge = gauge(stack);
                setOxygen(stack, gauge.current() - 1, gauge.capacity());
            }
            NEXT_DRAIN.put(player, now + 1200);
        }
        return true;
    }
}
