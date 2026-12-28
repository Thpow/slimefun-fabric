package com.slimefun.fabric.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.crafting.Ingredient;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Guide-side view of horizons/structures.json. The megastructure engine owns
 *  runtime execution; this small read-only index lets the guide expose the same
 *  canonical recipes, layouts and attunements without duplicating their data. */
final class HorizonsGuide {

    private static final String RESOURCE = "/slimefun/horizons/structures.json";
    private static JsonObject root;

    private HorizonsGuide() {}

    static JsonObject root() {
        if (root == null) {
            try (var reader = new InputStreamReader(
                    HorizonsGuide.class.getResourceAsStream(RESOURCE), StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (Exception ex) {
                throw new IllegalStateException("Could not read " + RESOURCE, ex);
            }
        }
        return root;
    }

    static JsonObject structureForController(String controller) {
        for (Map.Entry<String, JsonElement> entry : root().entrySet()) {
            JsonObject structure = entry.getValue().getAsJsonObject();
            if (controller.equals(structure.get("controller").getAsString())) {
                return structure;
            }
        }
        return null;
    }

    /** One megastructure recipe ingredient. Un-namespaced ids are Slimefun ids;
     *  namespaced ids are vanilla registry keys, matching structures.json. */
    static Ingredient ingredient(String key, int count) {
        if (key.indexOf(':') < 0) {
            return Ingredient.sf(key, count);
        }
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(key));
        return Ingredient.of(item == null ? Items.BARRIER : item, count);
    }
}
