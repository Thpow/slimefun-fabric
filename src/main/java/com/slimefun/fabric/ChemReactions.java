package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Called by the electric consumer after its power and addon checks. */
public final class ChemReactions {
    private ChemReactions() {}

    public static boolean tick(String id, CompoundTag state, RandomSource random) {
        ListTag in = state.getListOrEmpty("in");
        if (in.isEmpty()) return false;
        if (id.equals("CHEMICAL_DISSOLVER")) {
            for (int i = 0; i < in.size(); i++) {
                ItemStack input = Electric.decodeStack(in.getCompoundOrEmpty(i));
                if (input.isEmpty()) continue;
                int before = input.getCount();
                for (int n = 0; n < Math.min(16, before); n++) {
                    Ingredient product = roll(input, random);
                    if (product == null || !push(state, product.stack())) break;
                    input.shrink(1);
                }
                if (before == input.getCount()) return false;
                in.set(i, Electric.encodeStack(input));
                return true;
            }
            return false;
        }

        // Exact quantities distinguish e.g. OH, H2O and H2O2. Aggregate split stacks.
        List<ItemStack> stacks = in.stream().map(t -> Electric.decodeStack(t.asCompound().orElseThrow()))
                .filter(s -> !s.isEmpty()).toList();
        for (var recipe : Electric.recipesFor(id)) {
            int total = recipe.in().stream().mapToInt(Ingredient::count).sum();
            if (total != stacks.stream().mapToInt(ItemStack::getCount).sum()) continue;
            boolean match = true;
            for (Ingredient ingredient : recipe.in()) {
                int need = recipe.in().stream().filter(i -> i.sfId().equals(ingredient.sfId()))
                        .mapToInt(Ingredient::count).sum();
                if (need != stacks.stream().filter(ingredient::matchesIgnoreCount).mapToInt(ItemStack::getCount).sum()) {
                    match = false;
                    break;
                }
            }
            if (!match) continue;
            if (!push(state, recipe.out().getFirst().stack())) return false;
            state.put("in", new ListTag());
            return true;
        }
        return false;
    }

    private static boolean push(CompoundTag state, ItemStack result) {
        ListTag out = state.getListOrEmpty("out");
        int free = -1;
        for (int i = 0; i < 6; i++) {
            ItemStack current = Electric.decodeStack(out.getCompoundOrEmpty(i));
            if (current.isEmpty() && free < 0) free = i;
            if (ItemStack.isSameItemSameComponents(current, result)
                    && current.getCount() + result.getCount() <= current.getMaxStackSize()) {
                current.grow(result.getCount());
                out.set(i, Electric.encodeStack(current));
                return true;
            }
        }
        if (free < 0 && out.size() < 6) free = out.size();
        if (free < 0) return false;
        if (free == out.size()) out.add(Electric.encodeStack(result));
        else out.set(free, Electric.encodeStack(result));
        state.put("out", out);
        return true;
    }

    private static Ingredient molecule(String name, int amount) {
        return Ingredient.sf("MOLECULE_" + name, amount);
    }

    private static Ingredient roll(ItemStack s, RandomSource random) {
        String id = SlimefunItems.idOf(s);
        if (id != null) {
            for (var r : Electric.recipesFor("CHEMICAL_COMBINER")) {
                if (!id.equals(r.out().getFirst().sfId())) continue;
                // ChemicalDissolver.makeRecipe takes only getNewItems()[0] per constituent.
                var choices = r.in().stream().filter(i -> r.in().stream()
                        .filter(j -> j.sfId().equals(i.sfId())).findFirst().orElseThrow() == i).toList();
                return choices.get(random.nextInt(choices.size()));
            }
            return null;
        }
        int p = random.nextInt(100);
        if (s.is(Items.COAL_ORE)) return p < 90 ? Ingredient.sf("ELEMENT_CARBON", 12) : molecule("SILICON_DIOXIDE", 5);
        if (s.is(Items.IRON_ORE)) {
            if (p < 50) return molecule("IRON_III_OXIDE", 4);
            if (p < 80) return molecule("IRON_II_OXIDE", 4);
            if (p < 90) return molecule("SILICON_DIOXIDE", 5);
            return p < 96 ? molecule("IRON_PERSULFIDE", 7) : molecule("COPPER_IRON_SULFIDE", 6);
        }
        if (s.is(Items.GOLD_ORE)) return p < 70 ? molecule("GOLD_TELLURIDE", 4)
                : p < 90 ? molecule("GOLD_ANTIMONIDE", 4) : molecule("SILICON_DIOXIDE", 5);
        if (s.is(Items.REDSTONE_ORE)) {
            if (p < 60) return molecule("COPPER_I_OXIDE", 4);
            if (p < 80) return molecule("PENTACOPPER_IRON_TETRASULFIDE", 3);
            return p < 90 ? molecule("COPPER_II_OXIDE", 3) : molecule("SILICON_DIOXIDE", 5);
        }
        if (s.is(Items.EMERALD_ORE)) return p < 90 ? molecule("BERYLLIUM_ALUMINUM_CYCLOSILICATE", 6) : molecule("SILICATE", 9);
        if (s.is(Items.ANCIENT_DEBRIS)) return p < 80 ? molecule("SEABORGIUM_III_OXIDE", 4) : molecule("SILICON_DIOXIDE", 25);
        if (s.is(Items.WHEAT)) return molecule(p < 90 ? "CELLULOSE" : "PROTEIN", 2);
        if (s.is(ItemTags.BOATS)) return molecule("CELLULOSE", 10);
        if (s.is(ItemTags.LOGS) || s.is(ItemTags.FENCE_GATES)) return molecule("CELLULOSE", 8);
        if (s.is(ItemTags.SIGNS) || s.is(ItemTags.WOODEN_PRESSURE_PLATES)) return molecule("CELLULOSE", 4);
        if (s.is(ItemTags.WOODEN_STAIRS) || s.is(ItemTags.WOODEN_FENCES)) return molecule("CELLULOSE", 3);
        if (s.is(ItemTags.PLANKS) || s.is(ItemTags.WOODEN_BUTTONS) || s.is(ItemTags.WOODEN_DOORS)) return molecule("CELLULOSE", 2);
        if (s.is(ItemTags.WOODEN_SLABS) || s.is(Items.STICK)) return molecule("CELLULOSE", 1);
        return null;
    }
}
