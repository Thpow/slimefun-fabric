package com.slimefun.fabric.addons;

import com.slimefun.fabric.SlimefunItems;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class ClayTechOxygen {
    private static final String DISTRIBUTER = "CT_OXYGEN_DISTRIBUTER";
    private static final int DISTRIBUTER_CAPACITY = 120;
    private static final Pattern GAUGE = Pattern.compile("^Oxygen: (\\d+)/(\\d+)$");
    private static final Pattern PROTECTION = Pattern.compile("^Protecting Level: (\\d+)$");
    private static final Map<EquipmentSlot, String> PIECES = Map.of(
            EquipmentSlot.HEAD, "CT_SPACESUIT_HELMET",
            EquipmentSlot.CHEST, "CT_SPACESUIT_CHESTPLATE",
            EquipmentSlot.LEGS, "CT_SPACESUIT_LEGGINGS",
            EquipmentSlot.FEET, "CT_SPACESUIT_BOOTS");
    private static final Map<ServerPlayer, Long> NEXT_DRAIN = new WeakHashMap<>();

    public record Gauge(int current, int capacity) {}

    private ClayTechOxygen() {}

    static void register() {
        UseItemCallback.EVENT.register((entity, level, hand) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);
            if (!DISTRIBUTER.equals(SlimefunItems.idOf(held))) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(level.getServer(), DISTRIBUTER)) {
                return InteractionResult.FAIL;
            }
            distribute(player, held);
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> NEXT_DRAIN.keySet().removeIf(player ->
                player.isRemoved() || !ClayTechPlanets.MOON.dimension().equals(player.level().dimension())));
    }

    public static Gauge gauge(ItemStack stack) {
        var id = SlimefunItems.idOf(stack);
        boolean distributer = DISTRIBUTER.equals(id);
        if (!distributer && (id == null || !PIECES.containsValue(id))) {
            return null;
        }
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            var match = GAUGE.matcher(line.getString());
            if (match.matches()) {
                return new Gauge(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)));
            }
        }
        return distributer ? new Gauge(0, DISTRIBUTER_CAPACITY) : null;
    }

    public static void setOxygen(ItemStack stack, int amount, int capacity) {
        var lines = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        String text = "Oxygen: " + amount + "/" + capacity;
        boolean replaced = false;
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (GAUGE.matcher(line.getString()).matches()) {
                lines.set(i, Component.literal(text).setStyle(line.getStyle()));
                replaced = true;
            }
        }
        if (!replaced) {
            lines.add(Component.literal(text).withStyle(ChatFormatting.GOLD));
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private static void distribute(ServerPlayer player, ItemStack held) {
        var nonFull = new ArrayList<ItemStack>();
        for (var piece : PIECES.entrySet()) {
            ItemStack equipped = player.getItemBySlot(piece.getKey());
            Gauge oxygen = gauge(equipped);
            if (!piece.getValue().equals(SlimefunItems.idOf(equipped)) || oxygen == null) {
                player.sendSystemMessage(Component.literal("Equip all four ClayTech spacesuit pieces."));
                return;
            }
            if (oxygen.current() < oxygen.capacity()) {
                nonFull.add(equipped);
            }
        }
        Gauge stored = gauge(held);
        if (stored == null || stored.current() < 4) {
            player.sendSystemMessage(Component.literal("The Oxygen Distributer needs at least 4 oxygen."));
            return;
        }
        if (nonFull.isEmpty()) {
            player.sendSystemMessage(Component.literal("Your spacesuit is full of oxygen."));
            return;
        }
        int share = stored.current() / nonFull.size();
        int remaining = stored.current();
        for (ItemStack equipped : nonFull) {
            Gauge oxygen = gauge(equipped);
            int added = Math.min(share, oxygen.capacity() - oxygen.current());
            setOxygen(equipped, oxygen.current() + added, oxygen.capacity());
            remaining -= added;
        }
        if (held.getCount() == 1) {
            setOxygen(held, remaining, stored.capacity());
        } else {
            ItemStack used = held.split(1);
            setOxygen(used, remaining, stored.capacity());
            if (!player.getInventory().add(used)) {
                player.drop(used, false, Prediction.SERVER_ONLY);
            }
        }
        player.sendSystemMessage(Component.literal("Oxygen distributed."));
    }

    static void resetDrain(ServerPlayer player) {
        NEXT_DRAIN.remove(player);
    }

    static void tickMoon(ServerPlayer player, long now, int harm) {
        for (var piece : PIECES.entrySet()) {
            ItemStack stack = player.getItemBySlot(piece.getKey());
            var gauge = gauge(stack);
            if (!piece.getValue().equals(SlimefunItems.idOf(stack)) || gauge == null || gauge.current() <= 0
                    || protection(stack) < harm) {
                resetDrain(player);
                player.setHealth(Math.max(0, player.getHealth() - 5));
                player.sendOverlayMessage(Component.literal("You need a full ClayTech spacesuit with oxygen and adequate protection."));
                return;
            }
        }
        long next = NEXT_DRAIN.computeIfAbsent(player, ignored -> now + 1200);
        if (now >= next) {
            for (EquipmentSlot slot : PIECES.keySet()) {
                ItemStack stack = player.getItemBySlot(slot);
                var gauge = gauge(stack);
                setOxygen(stack, gauge.current() - 1, gauge.capacity());
            }
            NEXT_DRAIN.put(player, now + 1200);
        }
    }

    private static int protection(ItemStack stack) {
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            var match = PROTECTION.matcher(line.getString());
            if (match.matches()) {
                return Integer.parseInt(match.group(1));
            }
        }
        return 0;
    }
}
