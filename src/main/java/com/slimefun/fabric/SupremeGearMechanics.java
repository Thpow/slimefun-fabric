package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.world.entity.EquipmentSlot;

/** Installs the existing data-driven Supreme gear effect annotations. */
public final class SupremeGearMechanics implements ModInitializer {
    private static final String[] TIERS = {
            "THORNIUM", "MAGIC", "RARE", "EPIC", "LEGENDARY", "SUPREME"};

    @Override
    public void onInitialize() {
        // ArmorEffects already applies the armor_effects field loaded from addon JSON.
        // The Supreme pack's custom gear behavior is entirely enchantments and these effects.
    }

    /** Visible gear identity lookup, useful to GameTests and other mechanic integrations. */
    public static String armorId(String tier, EquipmentSlot slot) {
        String piece = switch (slot) {
            case HEAD -> "HELMET";
            case CHEST -> "CHESTPLATE";
            case LEGS -> "LEGGINGS";
            case FEET -> "BOOTS";
            default -> null;
        };
        if (piece == null) {
            throw new IllegalArgumentException("Not an armor slot: " + slot);
        }
        return "SUPREME_" + piece + "_" + tier.toUpperCase(java.util.Locale.ROOT);
    }

    public static boolean isThorniumArmor(String itemId) {
        if (itemId == null) return false;
        for (String tier : TIERS) {
            for (EquipmentSlot slot : new EquipmentSlot[] {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                if (armorId(tier, slot).equals(itemId)) return true;
            }
        }
        return false;
    }
}
