package com.slimefun.fabric;

import java.util.Set;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Station-specific restrictions on using Slimefun items in vanilla recipes.
 */
public final class VanillaCraftingGuard {

    /** SF4 items registered with setUseableInWorkbench(true). */
    private static final Set<String> WORKBENCH_USABLE = Set.of(
            "SYNTHETIC_SAPPHIRE", "SYNTHETIC_DIAMOND", "ORE_WASHER",
            "SYNTHETIC_SHULKER_SHELL", "SYNTHETIC_EMERALD");

    private VanillaCraftingGuard() {}

    /** A slimefun item that vanilla crafting must ignore (SF4 isCraftingUnallowed). */
    public static boolean blockedInCrafting(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return (id != null && !WORKBENCH_USABLE.contains(id)) || SlimefunMod.isGuideBook(stack);
    }

    /** General restriction for station inputs without a specific exception. */
    public static boolean blockedInStation(ItemStack stack) {
        return SlimefunItems.idOf(stack) != null || SlimefunMod.isGuideBook(stack);
    }

    public static boolean blockedInGrindstone(ItemStack first, ItemStack second) {
        if (first.isEmpty() == second.isEmpty()) {
            return blockedInStation(first) || blockedInStation(second);
        }
        ItemStack input = first.isEmpty() ? second : first;
        if (SlimefunMod.isGuideBook(input)) {
            return true;
        }
        String id = SlimefunItems.idOf(input);
        if (id == null) {
            return false;
        }
        var item = SlimefunItems.get(id);
        if (item == null || "EnchantedItem".equals(item.itemClass()) || !item.enchantments().isEmpty()
                || input.is(Items.BOOK) || input.is(Items.ENCHANTED_BOOK)) {
            return true;
        }
        var enchants = EnchantmentHelper.getEnchantmentsForCrafting(input);
        return !enchants.isEmpty() && enchants.keySet().stream()
                .allMatch(enchant -> enchant.is(EnchantmentTags.CURSE));
    }

    public static boolean blockedInSmithing(ItemStack template, ItemStack addition) {
        return blockedInStation(template) || blockedInStation(addition);
    }

    public static boolean anyBlocked(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (blockedInStation(container.getItem(i))) {
                return true;
            }
        }
        return false;
    }
}
