package com.slimefun.fabric;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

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
        for (var line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith("Mob Tech Tier: ")) return TIERS.indexOf(text.substring(15));
        }
        return 1;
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
        if (a.startsWith("SUPREME_SIMPLE_") && b.startsWith("SUPREME_GENE_")) {
            result = ("SUPREME_" + b.substring(13) + "_" + a.substring(15)).replace("LUCK_GOLEM", "LOCK_GOLEM");
            if (!MUTANT.matcher(result).matches()) return null;
            tier = 0;
        } else if (a.equals(b) && MUTANT.matcher(a).matches() && tier > 0 && tier < 9 && tier == tier(second)) {
            result = a;
        } else return null;
        return new Job(result, tier + 1, factor * (result.contains("BERSERK") ? 25 : 20), 1);
    }

    private static Job collect(Container inv, ServerLevel level, BlockPos pos, int range) {
        int slot = id(inv.getItem(0)).equals("SUPREME_EMPTY_MOBTECH") ? 0 : 1;
        if (!id(inv.getItem(slot)).equals("SUPREME_EMPTY_MOBTECH")) return null;
        var box = new AABB(pos.getX() - range, pos.getY() - range, pos.getZ() - range,
                pos.getX() + range, pos.getY() + range, pos.getZ() + range);
        for (var type : List.of(EntityTypes.BEE, EntityTypes.IRON_GOLEM, EntityTypes.ZOMBIE)) {
            String mob = type == EntityTypes.BEE ? "BEE" : type == EntityTypes.IRON_GOLEM ? "GOLEM" : "ZOMBIE";
            var found = level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && e.getType() == type);
            if (found.isEmpty()) continue;
            Job job = new Job("SUPREME_SIMPLE_" + mob, 0, 100, 1);
            if (!SupremeMechanics.insert(inv, 2, job.product(), 1, false)) continue;
            found.forEach(LivingEntity::discard);
            inv.removeItem(slot, 1);
            return job;
        }
        return null;
    }

    static boolean process(Container inv, CompoundTag state, ServerLevel level, BlockPos pos, String machine) {
        boolean collector = machine.contains("MOB_TECH_COLLECTOR_MACHINE");
        if (!state.contains("supremeJob")) {
            int range = machine.endsWith("_III") ? 9 : machine.endsWith("_II") ? 6 : 3;
            Job job = collector ? collect(inv, level, pos, range) : recipe(inv, machine);
            if (job == null) return false;
            if (!collector) {
                if (!SupremeMechanics.insert(inv, 2, job.product(), 1, false)) return false;
                inv.removeItem(0, job.amount());
                if (machine.startsWith("SUPREME_TECH_MUTATION_")) inv.removeItem(1, 1);
            }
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
        if (SupremeMechanics.advance(state, 1, collector ? 15 : 120)) {
            if (level.getRandom().nextInt(100) < job.chance()) SupremeMechanics.insert(inv, 2, product, 1, true);
            state.remove("supremeJob");
            state.remove("supremeTier");
            state.remove("supremeChance");
        }
        return true;
    }
}
