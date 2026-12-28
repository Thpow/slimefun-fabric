package com.slimefun.fabric.crafting;

import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One slot of a recipe: a vanilla item or a Slimefun item, with a required count. */
public record Ingredient(Item item, String sfId, int count, int weight) {

    /**
     * Horizons seal ladder, weakest to strongest: a recipe requiring seal N accepts
     * any seal of tier N or higher, so a player only ever needs their highest seal.
     */
    private static final java.util.List<String> SEAL_LADDER = java.util.List.of(
            "HZ_SEAL_FORGE", "HZ_SEAL_CURRENT", "HZ_SEAL_VERDANT", "HZ_SEAL_INDUSTRY",
            "HZ_SEAL_ARCANE", "HZ_SEAL_MATTER", "HZ_SEAL_ORBIT", "HZ_SEAL_VOID", "HZ_SEAL_INFINITY");

    public static boolean isSeal(String sfId) {
        return sfId != null && sfId.startsWith("HZ_SEAL_");
    }

    /** Ladder position, or -1 for non-seals and seals unknown to the ladder. */
    public static int sealTier(String sfId) {
        return sfId == null ? -1 : SEAL_LADDER.indexOf(sfId);
    }

    /** A required seal matches any seal of equal or higher ladder tier. */
    private static boolean sealMatches(String required, ItemStack stack) {
        String actual = SlimefunItems.idOf(stack);
        if (!isSeal(actual)) {
            return false;
        }
        int requiredTier = sealTier(required);
        int actualTier = sealTier(actual);
        if (requiredTier < 0 || actualTier < 0) {
            return required.equals(actual);
        }
        return actualTier >= requiredTier;
    }

    // upstream Supreme VirtualAquarium/MobCollector: outputs carry weights and exactly
    // one is chosen at random per craft (weight 0 = deterministic output)
    public Ingredient(Item item, String sfId, int count) {
        this(item, sfId, count, 0);
    }

    public static Ingredient of(Item item, int count) {
        return new Ingredient(item, null, count);
    }

    public static Ingredient sf(String id, int count) {
        return new Ingredient(null, id, count);
    }

    public static Ingredient parse(JsonObject o) {
        int count = o.has("count") ? o.get("count").getAsInt() : 1;
        int weight = o.has("weight") ? o.get("weight").getAsInt() : 0;
        if (o.has("sf")) {
            Ingredient base = sf(o.get("sf").getAsString(), count);
            return weight == 0 ? base : new Ingredient(null, base.sfId(), count, weight);
        }
        if (o.has("item")) {
            Item item = BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace(o.get("item").getAsString().toLowerCase()));
            if (item == null || item == Items.AIR) {
                item = Items.BARRIER;
            }
            return weight == 0 ? of(item, count) : new Ingredient(item, null, count, weight);
        }
        return null;
    }

    /** @return a fresh display stack for this ingredient. */
    public ItemStack stack() {
        if (sfId != null) {
            return SlimefunItems.get(sfId) != null
                    ? SlimefunItems.stack(sfId, count)
                    : new ItemStack(Items.BARRIER, count);
        }
        return new ItemStack(item, count);
    }

    public boolean matches(ItemStack stack) {
        return stack.getCount() >= count && matchesIgnoreCount(stack);
    }

    /** Type/id match only, ignoring the required count. */
    public boolean matchesIgnoreCount(ItemStack stack) {
        if (sfId != null) {
            if (isSeal(sfId)) {
                return sealMatches(sfId, stack);
            }
            return sfId.equals(SlimefunItems.idOf(stack));
        }
        return stack.getItem() == item && SlimefunItems.idOf(stack) == null
                && (item != Items.BOOK || !SlimefunMod.isGuideBook(stack));
    }

    public Component display() {
        if (sfId != null) {
            SlimefunItems.SfItem def = SlimefunItems.get(sfId);
            Component base = def != null ? def.name() : Component.literal(sfId);
            if (isSeal(sfId) && sealTier(sfId) >= 0) {
                return base.copy().append(Component.literal(" or higher")
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            return base;
        }
        return new ItemStack(item).getHoverName();
    }
}
