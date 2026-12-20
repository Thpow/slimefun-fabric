package com.slimefun.fabric.crafting;

import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One slot of a recipe: a vanilla item or a Slimefun item, with a required count. */
public record Ingredient(Item item, String sfId, int count) {

    public static Ingredient of(Item item, int count) {
        return new Ingredient(item, null, count);
    }

    public static Ingredient sf(String id, int count) {
        return new Ingredient(null, id, count);
    }

    public static Ingredient parse(JsonObject o) {
        int count = o.has("count") ? o.get("count").getAsInt() : 1;
        if (o.has("sf")) {
            return sf(o.get("sf").getAsString(), count);
        }
        if (o.has("item")) {
            Item item = BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace(o.get("item").getAsString().toLowerCase()));
            if (item == null || item == Items.AIR) {
                item = Items.BARRIER;
            }
            return of(item, count);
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

    /** Type/id match only — used by single-slot machines and smelteries. */
    public boolean matchesIgnoreCount(ItemStack stack) {
        if (sfId != null) {
            return sfId.equals(SlimefunItems.idOf(stack));
        }
        return stack.getItem() == item && SlimefunItems.idOf(stack) == null;
    }

    public Component display() {
        if (sfId != null) {
            SlimefunItems.SfItem def = SlimefunItems.get(sfId);
            return def != null ? def.name() : Component.literal(sfId);
        }
        return new ItemStack(item).getHoverName();
    }
}
