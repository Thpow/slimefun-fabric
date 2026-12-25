package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Upstream ChargeUtils/Rechargeable: item charge lives ENTIRELY in the visible
 *  lore line "⇨ ⚡ <charge> / <max> J" (dark-gray arrow, yellow bolt, gray text)
 *  and is parsed back out of it — no hidden state. */
public final class ItemCharge {

    private static final Pattern LINE = Pattern.compile("⇨ ⚡ ([0-9.]+) / ([0-9.]+) J");

    private ItemCharge() {}

    public static float getCharge(ItemStack stack) {
        return getCharge(stack, 0);
    }

    public static float getCharge(ItemStack stack, float fallback) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return fallback;
        }
        for (Component line : lore.lines()) {
            Matcher m = LINE.matcher(line.getString());
            if (m.find()) {
                return Float.parseFloat(m.group(1));
            }
        }
        return fallback;
    }

    public static float capacityOf(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id == null) {
            return 0;
        }
        return SlimefunData.chargeCapacity(id);
    }

    /** Upstream Rechargeable#setItemCharge: rewrites the visible lore line. */
    public static void setCharge(ItemStack stack, float charge, float capacity) {
        if (charge < 0 || charge > capacity) {
            throw new IllegalArgumentException("charge must be in [0, " + capacity + "]");
        }
        ItemLore lore = stack.get(DataComponents.LORE);
        List<Component> lines = new ArrayList<>();
        boolean replaced = false;
        if (lore != null) {
            lines.addAll(lore.lines());
        }
        Component chargeLine = format(charge, capacity);
        for (int i = 0; i < lines.size(); i++) {
            if (LINE.matcher(lines.get(i).getString()).find()) {
                lines.set(i, chargeLine);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            lines.add(chargeLine);
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    /** Adds charge up to capacity, or debits a negative amount if enough charge remains. */
    public static boolean addCharge(ItemStack stack, float charge) {
        float capacity = capacityOf(stack);
        if (capacity <= 0) {
            return false;
        }
        float current = getCharge(stack);
        if ((charge >= 0 && current >= capacity) || current + charge < 0) {
            return false;
        }
        setCharge(stack, Math.min(current + charge, capacity), capacity);
        return true;
    }

    private static Component format(float charge, float capacity) {
        return Component.literal("⇨ ⚡ " + trim(charge) + " / " + trim(capacity) + " J")
                .withColor(0xAAAAAA);
    }

    private static String trim(float value) {
        if (value == Math.floor(value)) {
            return String.valueOf((int) value);
        }
        return String.valueOf(Math.round(value * 100f) / 100f);
    }
}
