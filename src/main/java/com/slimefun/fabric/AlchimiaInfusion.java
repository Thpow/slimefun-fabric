package com.slimefun.fabric;

import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

enum AlchimiaInfusion {
    DESTRUCTIVE_CRITS("Destructive Criticals", "(axe|sword)"),
    PHANTOM_CRITS("Phantom Criticals", "(axe|sword)"),
    FORCEFUL("Forceful", ""), HEALING("Healing", ""), TRUE_AIM("True Aim", ""),
    VOLATILE("Volatility", ""), TOTEM_BATTERY("Battery of Totems", "chestplate"),
    KNOCKBACK("Knockback", "fishing_rod"), AUTO_REPLANT("Automatic Re-plant", "hoe");

    private final String line;
    private final String gear;

    AlchimiaInfusion(String name, String gear) {
        line = "› " + name;
        this.gear = gear;
    }

    private boolean accepts(ItemStack stack) {
        String type = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (gear.isEmpty()) return type.equals("bow") || type.equals("crossbow");
        if (this == KNOCKBACK) return type.equals(gear);
        return type.matches("(golden|iron|diamond|netherite)_" + gear);
    }

    static AlchimiaInfusion of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        var lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
        for (int i = 1; i < lore.size(); i++) {
            if (!lore.get(i - 1).getString().equals("Infusion:")) continue;
            for (var kind : values()) if (kind.line.equals(lore.get(i).getString())) return kind;
        }
        return null;
    }

    static ItemStack apply(String id, ItemStack gear) {
        if (gear.isEmpty() || of(gear) != null) return ItemStack.EMPTY;
        for (var kind : values()) {
            if (!id.equals("AV_" + kind.name() + "_INFUSION") || !kind.accepts(gear)) continue;
            var lines = new ArrayList<>(gear.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            if (lines.size() > 252) return ItemStack.EMPTY;
            lines.add(Component.empty());
            lines.add(Component.literal("Infusion:"));
            lines.add(Component.literal(kind.line));
            if (kind == TOTEM_BATTERY) lines.add(chargeLine(0));
            ItemStack result = gear.copyWithCount(1);
            result.set(DataComponents.LORE, new ItemLore(lines));
            return result;
        }
        return ItemStack.EMPTY;
    }

    private static Component chargeLine(int n) { return Component.literal("Stored totems: " + n + "/8"); }

    static boolean changeCharge(ItemStack chest, int delta) {
        if (of(chest) != TOTEM_BATTERY) return false;
        var lines = new ArrayList<>(chest.get(DataComponents.LORE).lines());
        for (int i = 1; i < lines.size(); i++) {
            if (!lines.get(i - 1).getString().equals(TOTEM_BATTERY.line)) continue;
            for (int n = 0; n <= 8; n++) {
                if (!lines.get(i).getString().equals(chargeLine(n).getString())) continue;
                if (n + delta < 0 || n + delta > 8) return false;
                lines.set(i, chargeLine(n + delta));
                chest.set(DataComponents.LORE, new ItemLore(lines));
                return true;
            }
        }
        return false;
    }
}
