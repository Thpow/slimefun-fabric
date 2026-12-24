package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.AncientAltar;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * CrystamaeHistoria rune mechanics.
 *
 * <p>Upstream runes are plain {@code UnplaceableBlock} crafting products: they
 * have no right-click, block or ticking behavior. Their entire mechanic is the
 * Ancient Altar recipe, always catalysed by an Arcane Sigil. The shared
 * {@link AncientAltar} ritual already implements rotational pedestal matching,
 * consumption, particles and output drops, so this class is the thin
 * Crystamae-facing validation/matching facade used by tests and DataLint.
 */
public final class CrystamaeRunes {

    public record RuneRecipe(String outputId, SlimefunRecipes.GridRecipe recipe) {}

    /** All addon rune recipes whose catalyst is an Arcane Sigil. */
    public static List<RuneRecipe> runeRecipes() {
        List<RuneRecipe> out = new ArrayList<>();
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("ANCIENT_ALTAR")) {
            String output = recipe.out().sfId();
            if (output != null && output.startsWith("CRY_RUNE_")) {
                out.add(new RuneRecipe(output, recipe));
            }
        }
        return out;
    }

    /** Upstream invariant: every Crystamae rune uses CRY_ARCANE_SIGIL in the center. */
    public static boolean usesArcaneSigilCatalyst(SlimefunRecipes.GridRecipe recipe) {
        return recipe.grid().length > 4
                && recipe.grid()[4] != null
                && "CRY_ARCANE_SIGIL".equals(recipe.grid()[4].sfId());
    }

    /** Match a rune craft through the real shared Ancient Altar matcher. */
    public static SlimefunRecipes.GridRecipe match(ItemStack catalyst, List<ItemStack> inputs) {
        SlimefunRecipes.GridRecipe match = AncientAltar.matchAltar(catalyst, inputs);
        return match != null
                && match.out().sfId() != null
                && match.out().sfId().startsWith("CRY_RUNE_") ? match : null;
    }

    /** Raw-data invariant check used by DataLint. */
    public static List<String> validateRawData() {
        List<String> errors = new ArrayList<>();
        int count = 0;
        for (JsonElement element : SlimefunData.recipes) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject row = element.getAsJsonObject();
            String output = row.has("out") && row.get("out").isJsonPrimitive()
                    ? row.get("out").getAsString() : "";
            if (!output.startsWith("CRY_RUNE_")) {
                continue;
            }
            count++;
            if (!"ANCIENT_ALTAR".equals(row.get("type").getAsString())) {
                errors.add(output + " is not an ANCIENT_ALTAR recipe");
            }
            JsonElement center = row.getAsJsonArray("grid").size() > 4 ? row.getAsJsonArray("grid").get(4) : null;
            if (center != null && !center.isJsonObject()
                    || !"CRY_ARCANE_SIGIL".equals(center.getAsJsonObject().get("sf").getAsString())) {
                errors.add(output + " does not use CRY_ARCANE_SIGIL as its center catalyst");
            }
        }
        if (count != 26) {
            errors.add("expected 26 Crystamae rune recipes, found " + count);
        }
        return errors;
    }

    private CrystamaeRunes() {}
}
