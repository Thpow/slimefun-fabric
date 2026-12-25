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
            return sfId.equals(SlimefunItems.idOf(stack));
        }
        return stack.getItem() == item && SlimefunItems.idOf(stack) == null
                && (item != Items.BOOK || !SlimefunMod.isGuideBook(stack));
    }

    public Component display() {
        if (sfId != null) {
            SlimefunItems.SfItem def = SlimefunItems.get(sfId);
            return def != null ? def.name() : Component.literal(sfId);
        }
        return new ItemStack(item).getHoverName();
    }
}
