package com.slimefun.fabric.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunData;

/**
 * Registration surface handed to {@link SlimefunAddon}s. Everything funnels
 * into the same JSON tables the built-in catalog was extracted into, so
 * addon items are indistinguishable from vanilla Slimefun items in the
 * guide, recipes, research, and machine processing.
 *
 * <p>Slots accept {@code null} (empty), a {@code "sf:"}-prefixed Slimefun id,
 * or a vanilla item id like {@code "minecraft:iron_ingot"}.
 */
public final class SlimefunAddonRegistry {

    /** Plain-text display name. */
    public void item(String sfId, String baseItem, String name) {
        JsonObject n = new JsonObject();
        n.addProperty("text", name);
        item(sfId, baseItem, n);
    }

    /** Styled display name ({@code {text, color, bold}} like the extracted catalog). */
    public void item(String sfId, String baseItem, JsonObject name) {
        JsonObject def = new JsonObject();
        def.addProperty("base", baseItem);
        def.add("name", name);
        SlimefunData.items.add(sfId, def);
    }

    public void group(String key, String name, String iconSfId) {
        JsonObject g = new JsonObject();
        g.addProperty("key", key);
        JsonObject n = new JsonObject();
        n.addProperty("text", name);
        g.add("name", n);
        JsonObject icon = new JsonObject();
        icon.addProperty("sf", iconSfId);
        g.add("icon", icon);
        SlimefunData.groups.add(key, g);
    }

    /**
     * A positional 3×3 recipe. {@code slots} must contain exactly 9 entries;
     * each is {@code null}, a vanilla id ({@code "iron_ingot"} or
     * {@code "minecraft:iron_ingot"}), or {@code "sf:SOME_ID"}.
     */
    public void gridRecipe(String recipeType, String group, String outSfId, Object... slots) {
        if (slots.length != 9) {
            throw new IllegalArgumentException("gridRecipe needs exactly 9 slots");
        }
        JsonObject r = new JsonObject();
        r.addProperty("type", recipeType);
        r.addProperty("group", group);
        r.addProperty("out", outSfId);
        JsonArray grid = new JsonArray();
        for (Object slot : slots) {
            grid.add(slotJson(slot));
        }
        r.add("grid", grid);
        SlimefunData.recipes.add(r);
    }

    /** A single-input machine recipe (Grind Stone, Ore Crusher, …). */
    public void singleRecipe(String recipeType, Object in, Object out) {
        JsonObject r = new JsonObject();
        r.addProperty("type", recipeType);
        r.addProperty("group", "");
        r.add("out", slotJson(out));
        JsonArray grid = new JsonArray();
        for (int i = 0; i < 9; i++) {
            grid.add(i == 0 ? slotJson(in) : com.google.gson.JsonNull.INSTANCE);
        }
        r.add("grid", grid);
        SlimefunData.recipes.add(r);
    }

    public void research(String key, int id, String name, int cost, String... itemIds) {
        JsonObject r = new JsonObject();
        r.addProperty("key", key);
        r.addProperty("id", id);
        r.addProperty("name", name);
        r.addProperty("cost", cost);
        JsonArray items = new JsonArray();
        for (String s : itemIds) {
            items.add(s);
        }
        r.add("items", items);
        SlimefunData.researches.add(r);
    }

    /** Backpack with the given chest inventory size (multiple of 9). */
    public void backpack(String sfId, int size) {
        SlimefunData.backpacks.addProperty(sfId, size);
    }

    private static com.google.gson.JsonElement slotJson(Object slot) {
        if (slot == null) {
            return com.google.gson.JsonNull.INSTANCE;
        }
        String s = slot.toString();
        JsonObject o = new JsonObject();
        if (s.startsWith("sf:")) {
            o.addProperty("sf", s.substring(3));
        } else {
            o.addProperty("item", s);
        }
        return o;
    }
}
