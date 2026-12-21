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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

public final class SupremeTech {
    private SupremeTech() {}

    private static final Pattern ROBOT = Pattern.compile("SUPREME_(ACCELERATION|EFFICIENCY|CLONING)_(BEE|GOLEM|ZOMBIE)");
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
        if (machine.startsWith("SUPREME_TECH_ROBOTIC")) {
            int cost = 64 / factor;
            return ROBOT.matcher(a).matches() && tier > 0 && tier < 9 && first.getCount() >= cost
                    ? new Job(a, tier + 1, 100, cost) : null;
        }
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

    // SetupSimpleCard and SetupAdvancedCard. The upstream custom-bc option defaults to false.
    static ItemStack cardOutput(String card) {
        if (!card.startsWith("SUPREME_CARD_")) return ItemStack.EMPTY;
        String name = card.substring(13);
        var vanilla = switch (name) {
            case "STONE" -> Items.COBBLESTONE;
            case "GRANITE" -> Items.GRANITE;
            case "DIORITE" -> Items.DIORITE;
            case "ANDESITE" -> Items.ANDESITE;
            case "GRAVEL" -> Items.GRAVEL;
            case "SAND" -> Items.SAND;
            case "ENDSTONE" -> Items.END_STONE;
            case "CLAY" -> Items.CLAY;
            case "SNOW" -> Items.SNOW_BLOCK;
            case "APPLE" -> Items.APPLE;
            case "NETHER_STAR" -> Items.NETHER_STAR;
            case "WITHER_ROSE" -> Items.WITHER_ROSE;
            case "SLIME_BALL" -> Items.SLIME_BALL;
            case "INK_SAC" -> Items.INK_SAC;
            case "GLOW_INK_SAC" -> Items.GLOW_INK_SAC;
            case "HONEY_BOTTLE" -> Items.HONEY_BOTTLE;
            case "COAL" -> Items.COAL;
            case "IRON" -> Items.IRON_INGOT;
            case "COPPER" -> Items.COPPER_INGOT;
            case "GOLD" -> Items.GOLD_INGOT;
            case "QUARTZ" -> Items.QUARTZ;
            case "QUARTZ_BLOCK" -> Items.QUARTZ_BLOCK;
            case "LAPIS" -> Items.LAPIS_LAZULI;
            case "REDSTONE" -> Items.REDSTONE;
            case "DIAMOND" -> Items.DIAMOND;
            case "EMERALD" -> Items.EMERALD;
            case "BLAZE_ROD" -> Items.BLAZE_ROD;
            case "NETHERITE" -> Items.NETHERITE_INGOT;
            case "AMETHYST" -> Items.AMETHYST_SHARD;
            default -> null;
        };
        if (vanilla != null) return new ItemStack(vanilla);
        return SlimefunItems.stack(switch (name) {
            case "SOLDER", "BILLON", "BRONZE", "BRASS", "STEEL", "NICKEL", "COBALT", "DURALUMIN",
                    "ALUMINUM_BRONZE", "ALUMINUM_BRASS", "CORINTHIAN_BRONZE", "HARDENED_METAL", "REINFORCED_ALLOY" -> name + "_INGOT";
            case "DAMASCUS" -> "DAMASCUS_STEEL_INGOT";
            case "GOLD24K" -> "GOLD_24K";
            case "CARBON_PRESS" -> "COMPRESSED_CARBON";
            default -> name;
        });
    }

    public static int energy(Container inv, int base) {
        var upgrade = inv.getItem(1);
        String id = id(upgrade);
        if (!ROBOT.matcher(id).matches() && !MUTANT.matcher(id).matches()) return base;
        int delta = Math.round(base / 100F * (tier(upgrade) + 1) * upgrade.getCount() * 0.15625F);
        if (id.contains("EFFICIENCY") || id.contains("INTELLIGENCE")) return Math.max(1, base - delta);
        return id.contains("ACCELERATION") || id.contains("BERSERK") ? base + delta : base;
    }

    static boolean generate(Container inv, CompoundTag state) {
        int pending = state.getIntOr("supremePending", 0);
        if (pending > 0) {
            var product = cardOutput(state.getStringOr("supremeCard", ""));
            deliver(inv, state, product, pending);
            return false;
        }
        String card = id(inv.getItem(0));
        if (!card.equals(state.getStringOr("supremeCard", ""))) {
            state.putInt("progress", 0);
            state.putString("supremeCard", card);
        }
        if (!card.startsWith("SUPREME_CARD_")) return false;
        var upgrade = inv.getItem(1);
        String type = id(upgrade);
        int step = 1, amount = 64;
        if (ROBOT.matcher(type).matches() || MUTANT.matcher(type).matches()) {
            int tier = tier(upgrade);
            int bonus = Math.round(upgrade.getCount() / 64F);
            step += bonus * (type.contains("ACCELERATION") || type.contains("BERSERK") ? tier + 1 : 1);
            if (type.contains("CLONING") || type.contains("LUCK") || type.contains("LOCK"))
                amount += Math.min(64, upgrade.getCount() * tier) * (tier >= 9 ? 4 : tier >= 6 ? 3 : tier >= 4 ? 2 : 1);
        }
        if (state.getIntOr("progress", 0) + step < 3600) {
            SupremeMechanics.advance(state, step, 3600);
            return true;
        }
        var product = cardOutput(card);
        if (!SupremeMechanics.insert(inv, 2, product, 64, false)) return false;
        SupremeMechanics.advance(state, step, 3600);
        deliver(inv, state, product, amount);
        return true;
    }

    // A cloned batch of honey bottles can exceed six output slots. Drain it before starting again.
    private static void deliver(Container inv, CompoundTag state, ItemStack product, int amount) {
        while (amount > 0) {
            int batch = Math.min(amount, product.getMaxStackSize());
            if (!SupremeMechanics.insert(inv, 2, product, batch, false)) break;
            SupremeMechanics.insert(inv, 2, product, batch, true);
            amount -= batch;
        }
        state.putInt("supremePending", amount);
    }
}
