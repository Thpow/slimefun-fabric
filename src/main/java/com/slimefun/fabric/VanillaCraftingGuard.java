package com.slimefun.fabric;

import com.slimefun.fabric.SlimefunItems;
import java.util.Set;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Slimefun items must not feed vanilla crafting stations (SF4's
 * SlimefunCraftingListener family): crafting recipes reject inputs unless the
 * item is workbench-usable; anvils, grindstones, cartography tables, smithing
 * tables, brewing stands, cauldrons and villager trades reject all slimefun
 * items outright.
 */
public final class VanillaCraftingGuard {

    /** SF4 items registered with setUseableInWorkbench(true). */
    private static final Set<String> WORKBENCH_USABLE = Set.of(
            "SYNTHETIC_SAPPHIRE", "SYNTHETIC_DIAMOND", "ORE_WASHER",
            "SYNTHETIC_SHULKER_SHELL");

    private VanillaCraftingGuard() {}

    /** A slimefun item that vanilla crafting must ignore (SF4 isCraftingUnallowed). */
    public static boolean blockedInCrafting(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return (id != null && !WORKBENCH_USABLE.contains(id)) || SlimefunMod.isGuideBook(stack);
    }

    /** A slimefun item that anvils/grindstones/etc. must reject (SF4 isUnallowed). */
    public static boolean blockedInStation(ItemStack stack) {
        return SlimefunItems.idOf(stack) != null || SlimefunMod.isGuideBook(stack);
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
