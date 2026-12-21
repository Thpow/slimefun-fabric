package com.slimefun.fabric;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Port of upstream DurabilityEvents trait handlers. durabilityMod scales the
 *  durability damage taken; cancelEvent prevents it entirely. */
public final class TinkerTraitDurability {

    private TinkerTraitDurability() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("DurabilityEvents.headSmithium", TinkerTraitDurability::headSmithium);
        handlers.put("DurabilityEvents.rodAluBronze", TinkerTraitDurability::rodAluBronze);
        handlers.put("DurabilityEvents.headSolder", TinkerTraitDurability::headSolder);
        handlers.put("DurabilityEvents.headAluminum", TinkerTraitDurability::headAluminum);
        handlers.put("DurabilityEvents.rodAluminum", TinkerTraitDurability::rodAluminum);
        handlers.put("DurabilityEvents.explosive", TinkerTraitDurability::explosive);
        handlers.put("DurabilityEvents.headSingInfinity", TinkerTraitDurability::headSingInfinity);
        handlers.put("DurabilityEvents.headMythril", TinkerTraitDurability::headMythril);
        handlers.put("DurabilityEvents.headInfinity", TinkerTraitDurability::headInfinity);
        handlers.put("DurabilityEvents.headSingAluminum", TinkerTraitDurability::headSingAluminum);
        handlers.put("DurabilityEvents.rodSingAluminum", TinkerTraitDurability::rodSingAluminum);
        handlers.put("DurabilityEvents.rodAdvancedAlloy", TinkerTraitDurability::rodAdvancedAlloy);
        handlers.put("DurabilityEvents.headScrap", TinkerTraitDurability::headScrap);
        handlers.put("DurabilityEvents.plateBrass", TinkerTraitDurability::plateBrass);
        handlers.put("DurabilityEvents.linksBrass", TinkerTraitDurability::linksBrass);
        handlers.put("DurabilityEvents.plateHardened", TinkerTraitDurability::plateHardened);
    }

    private static void mod(TinkerTraits.Friend friend, double amount) {
        friend.durabilityMod += amount;
    }

    static void headSmithium(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 3) == 1) {
            friend.cancelEvent = true;
        }
    }

    static void rodAluBronze(TinkerTraits.Friend friend) {
        mod(friend, 1);
    }

    static void headSolder(TinkerTraits.Friend friend) {
        ItemStack tool = friend.activeStack;
        if (tool.getMaxDamage() > 0) {
            tool.setDamageValue(tool.getMaxDamage() - 1);
        }
        friend.cancelEvent = true;
    }

    static void headAluminum(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 4) == 1) {
            TinkerTraits.incrementRepair(friend.activeStack);
            friend.cancelEvent = true;
        }
    }

    static void rodAluminum(TinkerTraits.Friend friend) {
        mod(friend, 1);
    }

    static void explosive(TinkerTraits.Friend friend) {
        mod(friend, 17);
    }

    static void headSingInfinity(TinkerTraits.Friend friend) {
        friend.durabilityMod = 0;
    }

    static void headMythril(TinkerTraits.Friend friend) {
        mod(friend, 0.5);
    }

    static void headInfinity(TinkerTraits.Friend friend) {
        friend.durabilityMod = 0;
    }

    static void headSingAluminum(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 4) == 1) {
            TinkerTraits.incrementRepair(friend.activeStack); TinkerTraits.incrementRepair(friend.activeStack);
            friend.cancelEvent = true;
        }
    }

    static void rodSingAluminum(TinkerTraits.Friend friend) {
        mod(friend, 1);
    }

    static void rodAdvancedAlloy(TinkerTraits.Friend friend) {
        ItemStack tool = friend.activeStack;
        if (tool.getDamageValue() < 50) {
            return;
        }
        var inventory = friend.player.getInventory();
        int slot = inventory.findSlotMatchingItem(new ItemStack(Items.IRON_INGOT));
        if (slot == -1) {
            return;
        }
        inventory.removeItem(slot, 1);
        tool.setDamageValue(Math.max(0, tool.getDamageValue() - 50));
        friend.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Your tool was repaired with some iron you had lying around!"));
    }

    static void headScrap(TinkerTraits.Friend friend) {
        mod(friend, 3);
    }

    static void plateBrass(TinkerTraits.Friend friend) {
        mod(friend, 2);
    }

    static void linksBrass(TinkerTraits.Friend friend) {
        mod(friend, 1);
    }

    static void plateHardened(TinkerTraits.Friend friend) {
        friend.cancelEvent = true;
    }
}
