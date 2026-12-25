package com.slimefun.fabric;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class SupremeTech {
    private SupremeTech() {}

    private static final Pattern MUTANT = Pattern.compile("SUPREME_(BERSERK|INTELLIGENCE|LUCK|LOCK)_(BEE|GOLEM|ZOMBIE)");
    private static final List<String> TIERS = List.of("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX");
    private static final Map<String, String> MUTATIONS = Map.of(
            "SUPREME_DUST_NETHERITE:ANCIENT_RUNE_FIRE", "SUPREME_GENE_BERSERK",
            "SUPREME_DUST_GLOW_INK:ANCIENT_RUNE_LIGHTNING", "SUPREME_GENE_LUCK",
            "SUPREME_DUST_AMETHYST:ANCIENT_RUNE_RAINBOW", "SUPREME_GENE_INTELLIGENCE",
            "URANIUM:URANIUM", "NEPTUNIUM", "NEPTUNIUM:NEPTUNIUM", "PLUTONIUM",
            "PLUTONIUM:URANIUM", "BOOSTED_URANIUM");

    private static String id(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id == null ? "" : id;
    }

    static int tier(ItemStack stack) {
        var info = SupremeMobTechCards.mobTechInfo(stack);
        for (var line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith("Mob Tech Tier: ")) return TIERS.indexOf(text.substring(15));
        }
        return info == null ? 1 : info.tier();
    }

    private record Job(String output, int tier, int chance, int amount) {
        ItemStack product() {
            var stack = SlimefunItems.stack(output);
            if (tier > 1) stack.set(DataComponents.LORE, stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY)
                    .withLineAdded(Component.literal("Mob Tech Tier: " + TIERS.get(tier))));
            return stack;
        }
    }

    private static Job recipe(Container inv, String machine) {
        var first = inv.getItem(0);
        String a = id(first);
        int tier = tier(first);
        int factor = machine.endsWith("_III") ? 4 : machine.endsWith("_II") ? 2 : 1;
        var second = inv.getItem(1);
        String b = id(second);
        String fixed = MUTATIONS.get(a + ":" + b);
        if (fixed != null) return new Job(fixed, 0, 100, 1);
        String result;
        if (a.startsWith("SUPREME_SIMPLE_") && a.endsWith("_0") && b.startsWith("SUPREME_GENE_")) {
            String mob = a.substring("SUPREME_SIMPLE_".length(), a.length() - "_0".length());
            result = ("SUPREME_" + b.substring(13) + "_" + mob).replace("LUCK_GOLEM", "LOCK_GOLEM");
            if (!MUTANT.matcher(result).matches()) return null;
            tier = 0;
        } else if (a.equals(b) && MUTANT.matcher(a).matches() && tier > 0 && tier < 9 && tier == tier(second)) {
            result = a;
        } else return null;
        return new Job(result, tier + 1, factor * (result.contains("BERSERK") ? 25 : 20), 1);
    }

    static boolean process(Container inv, CompoundTag state, ServerLevel level, String machine) {
        if (!state.contains("supremeJob")) {
            Job job = recipe(inv, machine);
            if (job == null) return false;
            if (!SupremeMechanics.insert(inv, 2, job.product(), 1, false)) return false;
            inv.removeItem(0, job.amount());
            inv.removeItem(1, 1);
            state.putString("supremeJob", job.output());
            state.putInt("supremeTier", job.tier());
            state.putInt("supremeChance", job.chance());
            state.putInt("progress", 0);
            return false;
        }
        var job = new Job(state.getStringOr("supremeJob", ""), state.getIntOr("supremeTier", 0),
                state.getIntOr("supremeChance", 0), 0);
        var product = job.product();
        if (!SupremeMechanics.insert(inv, 2, product, 1, false)) return false;
        if (SupremeMechanics.advance(state, 1, 120)) {
            if (level.getRandom().nextInt(100) < job.chance()) SupremeMechanics.insert(inv, 2, product, 1, true);
            state.remove("supremeJob");
            state.remove("supremeTier");
            state.remove("supremeChance");
        }
        return true;
    }
}
