package com.slimefun.fabric;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;

/**
 * Visible stave/charged-plate state for CrystamaeHistoria.
 *
 * <p>Upstream {@code InstanceStave} only displays spell and charge in lore;
 * {@code InstancePlate} also keeps cooldown in server-side persistent data.
 * This vanilla-client port stores all three values in lore, since that is the
 * available persistent per-stack representation that remains visible.
 */
public final class CrystaSpells {
    private static final String[] SLOTS = {
        "LEFT_CLICK", "RIGHT_CLICK", "SHIFT_LEFT_CLICK", "SHIFT_RIGHT_CLICK"
    };

    private CrystaSpells() {}

    /** One configured plate, equivalent to upstream {@code InstancePlate}. */
    public record Plate(int tier, String spell, int crysta, long cooldownUntil) {
        public Plate {
            if (tier < 1 || tier > 3 || crysta < 0 || spell == null || spell.isBlank()) {
                throw new IllegalArgumentException("Invalid Crystamae plate state");
            }
        }

        public boolean canCast(int cost, long nowMillis) {
            return cost >= 0 && crysta >= cost && nowMillis >= cooldownUntil;
        }

        public Plate spent(int cost, long nowMillis, long cooldownMillis) {
            if (!canCast(cost, nowMillis) || cooldownMillis < 0) {
                throw new IllegalStateException("Plate is empty or cooling down");
            }
            return new Plate(tier, spell, crysta - cost, nowMillis + cooldownMillis);
        }
    }

    public static Map<String, Plate> read(ItemStack stave) {
        Map<String, Plate> result = new HashMap<>();
        var lore = stave.get(DataComponents.LORE);
        if (lore == null) return result;
        String slot = null, spell = null;
        int crysta = 0, tier = 1;
        long cooldown = 0;
        for (var line : lore.lines()) {
            String text = line.getString();
            if (text.startsWith("Plate: ")) {
                slot = text.substring(7);
            } else if (text.startsWith("Spell: ")) {
                spell = text.substring(7).toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
            } else if (text.startsWith("Crysta: ")) {
                crysta = parseNonNegative(text.substring(8), 0);
            } else if (text.startsWith("Tier: ")) {
                tier = parseNonNegative(text.substring(6), 1);
            } else if (text.startsWith("Cooldown until: ")) {
                cooldown = parseNonNegativeLong(text.substring(16), 0);
                if (slot != null && spell != null) {
                    result.put(slot, new Plate(tier, spell, crysta, cooldown));
                }
                slot = null; spell = null; crysta = 0; tier = 1; cooldown = 0;
            }
        }
        return Map.copyOf(result);
    }

    private static int parseNonNegative(String text, int fallback) {
        try {
            int value = Integer.parseInt(text);
            return value >= 0 ? value : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static long parseNonNegativeLong(String text, long fallback) {
        try {
            long value = Long.parseLong(text);
            return value >= 0 ? value : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    /** Stores the plate map and rebuilds readable lore, as upstream does. */
    public static void write(ItemStack stave, Map<String, Plate> plates) {
        var lore = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        lore.add(net.minecraft.network.chat.Component.literal("A stave with the ability to hold"));
        lore.add(net.minecraft.network.chat.Component.literal("magically charged plates."));
        for (String slot : SLOTS) {
            Plate plate = plates.get(slot);
            if (plate != null) {
                lore.add(net.minecraft.network.chat.Component.literal(""));
                lore.add(net.minecraft.network.chat.Component.literal("Plate: " + slot));
                lore.add(net.minecraft.network.chat.Component.literal("Tier: " + plate.tier()));
                lore.add(net.minecraft.network.chat.Component.literal("Spell: " + title(plate.spell())));
                lore.add(net.minecraft.network.chat.Component.literal("Crysta: " + plate.crysta()));
                lore.add(net.minecraft.network.chat.Component.literal("Cooldown until: " + plate.cooldownUntil()));
            }
        }
        stave.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lore));
    }

    private static String title(String id) {
        String[] words = id.toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

}
