package com.slimefun.fabric.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;

/**
 * Recipes extracted from Slimefun4, keyed by recipe type.
 * Grid recipes are positional 3x3 patterns; single recipes transform one slot.
 */
public final class SlimefunRecipes {

    public record GridRecipe(String type, String group, Ingredient[] grid, Ingredient out, boolean guideOnly) {}

    public record SingleRecipe(String type, Ingredient in, Ingredient out) {}

    private static final Map<String, List<GridRecipe>> GRID = new HashMap<>();
    private static final Map<String, List<SingleRecipe>> SINGLE = new HashMap<>();
    private static final List<GridRecipe> ALL_GRID = new ArrayList<>();

    public static void init() {
        // Built-in machine recipes (registerDefaultRecipes in Slimefun4) load
        // first: they are the machine's intrinsic function and must win over
        // same-input recipes that addon packs add on top.
        Map<String, List<String>> defaultInputs = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : SlimefunData.machineDefaults.entrySet()) {
            String type = machineType(e.getKey());
            for (JsonElement el : e.getValue().getAsJsonArray()) {
                JsonObject pair = el.getAsJsonObject();
                Ingredient in = Ingredient.parse(pair.getAsJsonObject("in"));
                Ingredient out = Ingredient.parse(pair.getAsJsonObject("out"));
                if (in != null && out != null) {
                    SINGLE.computeIfAbsent(type, k -> new ArrayList<>())
                            .add(new SingleRecipe(type, in, out));
                    defaultInputs.computeIfAbsent(type, k -> new ArrayList<>())
                            .add(key(in));
                }
            }
        }

        for (JsonElement el : SlimefunData.recipes) {
            JsonObject r = el.getAsJsonObject();
            String type = r.get("type").getAsString();
            if (!r.has("group") || !r.has("grid")) {
                // structural lint: a missing group/grid used to NPE the entrypoint
                com.slimefun.fabric.DataLint.error("RECIPE_STRUCTURE", type, "typed grid recipe missing group/grid");
                continue;
            }
            String group = r.get("group").getAsString();
            Ingredient[] grid = new Ingredient[9];
            com.google.gson.JsonArray g = r.getAsJsonArray("grid");
            for (int i = 0; i < 9; i++) {
                JsonElement s = g.get(i);
                grid[i] = s.isJsonNull() ? null : Ingredient.parse(s.getAsJsonObject());
            }
            Ingredient out;
            if (r.get("out").isJsonPrimitive()) {
                int outCount = r.has("outCount") ? r.get("outCount").getAsInt() : 1;
                out = Ingredient.sf(r.get("out").getAsString(), outCount);
            } else {
                out = Ingredient.parse(r.getAsJsonObject("out"));
            }
            if (out == null) {
                continue;
            }
            boolean guideOnly = r.has("guideOnly") && r.get("guideOnly").getAsBoolean();
            GridRecipe recipe = new GridRecipe(type, group, grid, out, guideOnly);
            ALL_GRID.add(recipe);

            int nonNull = 0;
            Ingredient only = null;
            for (Ingredient ing : grid) {
                if (ing != null) {
                    nonNull++;
                    only = ing;
                }
            }
            // A single-input recipe that collides with a machine default stays
            // guide-visible (ALL_GRID) but never machine-matchable — the default
            // (e.g. Smeltery dust->ingot) is the machine's canonical function.
            if (nonNull == 1
                    && defaultInputs.getOrDefault(type, List.of()).contains(key(only))) {
                continue;
            }
            if (guideOnly) {
                // Horizons policy J2: visible in the guide book (ALL_GRID) but never
                // craftable — the fabricator/altar station is the real path.
                continue;
            }
            GRID.computeIfAbsent(type, k -> new ArrayList<>()).add(recipe);
            if (nonNull == 1) {
                SINGLE.computeIfAbsent(type, k -> new ArrayList<>()).add(new SingleRecipe(type, only, out));
            }
        }
    }

    private static String key(Ingredient in) {
        return in.sfId() != null ? "sf:" + in.sfId() : "item:" + in.item();
    }

    private static String machineType(String machineClass) {
        return switch (machineClass) {
            case "GrindStone" -> "GRIND_STONE";
            case "OreCrusher" -> "ORE_CRUSHER";
            case "Compressor" -> "COMPRESSOR";
            case "Smeltery" -> "SMELTERY";
            case "OreWasher" -> "ORE_WASHER";
            case "PressureChamber" -> "PRESSURE_CHAMBER";
            case "Juicer" -> "JUICER";
            default -> machineClass;
        };
    }

    public static int count() {
        return ALL_GRID.size();
    }

    public static List<GridRecipe> gridRecipes(String type) {
        return GRID.getOrDefault(type, List.of());
    }

    public static List<SingleRecipe> singleRecipes(String type) {
        return SINGLE.getOrDefault(type, List.of());
    }

    /** Mutable view for machine tables that inject single-slot recipes at init. */
    public static List<SingleRecipe> singleRecipesMutable(String type) {
        return SINGLE.computeIfAbsent(type, k -> new ArrayList<>());
    }

    /** First grid recipe producing the given slimefun item id (any machine type),
     *  flattened to its non-null ingredients — used by SmartFactory decomposition. */
    public static java.util.List<Ingredient> firstRecipeOf(String sfOutId) {
        for (GridRecipe recipe : ALL_GRID) {
            if (recipe.out() != null && sfOutId.equals(recipe.out().sfId())) {
                java.util.List<Ingredient> ingredients = new ArrayList<>();
                for (Ingredient ing : recipe.grid()) {
                    if (ing != null) {
                        ingredients.add(ing);
                    }
                }
                return ingredients;
            }
        }
        return null;
    }
    public static List<GridRecipe> allGrid() {
        return ALL_GRID;
    }

    /** @return the grid recipe matching the dispenser's 9 slots exactly, or null. */
    public static GridRecipe matchGrid(String type, DispenserBlockEntity dispenser) {
        for (GridRecipe recipe : gridRecipes(type)) {
            if (matches(dispenser, recipe)) {
                return recipe;
            }
        }
        return null;
    }

    /** @return the index and recipe for the first slot matching a single-item recipe, or null. */
    public static SingleMatch matchSingle(String type, DispenserBlockEntity dispenser) {
        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            if (slot.isEmpty()) {
                continue;
            }
            for (SingleRecipe recipe : singleRecipes(type)) {
                if (recipe.in().matches(slot)) {
                    return new SingleMatch(recipe, i);
                }
            }
        }
        return null;
    }

    /**
     * Smeltery-style matching: every non-null recipe input must exist
     * somewhere in the dispenser in its required amount, possibly split across
     * stacks (position is ignored).
     * The recipe with the most inputs wins (upstream getRecipeInputList), so a
     * subset such as dust -&gt; ingot cannot shadow an alloy.
     */
    public static GridRecipe matchUnordered(String type, DispenserBlockEntity dispenser) {
        int size = dispenser.getContainerSize();
        ItemStack[] stacks = new ItemStack[size];
        int[] baseCounts = new int[size];
        for (int i = 0; i < size; i++) {
            stacks[i] = dispenser.getItem(i);
            baseCounts[i] = stacks[i].isEmpty() ? 0 : stacks[i].getCount();
        }
        GridRecipe best = null;
        int bestTotal = 0;
        int bestInputs = 0;
        outer:
        for (GridRecipe recipe : gridRecipes(type)) {
            int[] left = baseCounts.clone();
            int inputs = 0;
            int total = 0;
            for (Ingredient in : recipe.grid()) {
                if (in == null) {
                    continue;
                }
                inputs++;
                int needed = in.count();
                total += needed;
                for (int i = 0; i < size && needed > 0; i++) {
                    if (left[i] > 0 && in.matchesIgnoreCount(stacks[i])) {
                        int take = Math.min(needed, left[i]);
                        left[i] -= take;
                        needed -= take;
                    }
                }
                if (needed > 0) {
                    continue outer;
                }
            }
            if (total > bestTotal || (total == bestTotal && inputs > bestInputs)) {
                best = recipe;
                bestTotal = total;
                bestInputs = inputs;
            }
        }
        return best;
    }

    public record SingleMatch(SingleRecipe recipe, int slot) {}

    private static boolean matches(DispenserBlockEntity dispenser, GridRecipe recipe) {
        Ingredient[] grid = recipe.grid();
        boolean anyInput = false;
        for (Ingredient in : grid) {
            if (in != null) {
                anyInput = true;
                break;
            }
        }
        if (!anyInput) {
            // mangled all-empty recipe grids must never match an empty dispenser
            // (the empty-click-creates-snowballs duplication class)
            return false;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack slot = dispenser.getItem(i);
            if (grid[i] == null) {
                if (!slot.isEmpty()) {
                    return false;
                }
            } else if (!grid[i].matches(slot)) {
                return false;
            }
        }
        return true;
    }
}
