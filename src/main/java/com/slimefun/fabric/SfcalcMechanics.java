package com.slimefun.fabric;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.crafting.SlimefunRecipes.GridRecipe;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public final class SfcalcMechanics {
    private static final Set<String> BLACKLISTED_TYPES = Set.of(
            "ORE_WASHER", "GEO_MINER", "GOLD_PAN", "MOB_DROP", "BARTER_DROP", "ORE_CRUSHER", "NULL");
    private static final Set<String> BLACKLISTED_IDS = Set.of(
            "UU_MATTER", "SILICON", "FALLEN_METEOR", "RUBBER", "VOID_BIT", "CARBON");
    private static final Pattern NUMERIC = Pattern.compile("\\d+");
    private static final Map<String, GridRecipe> RECIPES = new HashMap<>();

    private SfcalcMechanics() {}

    public static void register() {
        for (GridRecipe recipe : SlimefunRecipes.allGrid()) {
            if (recipe.out().sfId() != null && !"BUCKETING".equals(recipe.type()) && !recipe.guideOnly()) {
                RECIPES.putIfAbsent(recipe.out().sfId(), recipe);
            }
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
            var command = dispatcher.register(Commands.literal("sfcalc")
                    .executes(c -> 0)
                    .then(Commands.argument("item and amount", StringArgumentType.greedyString())
                            .suggests((c, builder) -> {
                                String input = builder.getRemainingLowerCase();
                                if (input.chars().noneMatch(Character::isWhitespace)) {
                                    for (String id : SlimefunItems.ids()) {
                                        String lower = id.toLowerCase(Locale.ROOT);
                                        if (lower.contains(input)
                                                && !SlimefunItems.disabledFor(c.getSource().getServer(), id)) {
                                            builder.suggest(lower);
                                        }
                                    }
                                }
                                return builder.buildFuture();
                            })
                            .executes(c -> execute(c.getSource(),
                                    StringArgumentType.getString(c, "item and amount")))));
            dispatcher.register(Commands.literal("sfc").executes(c -> 0).redirect(command));
        });
    }

    private static int execute(CommandSourceStack source, String arguments) {
        String[] args = arguments.strip().split("\\s+");
        if (args.length > 2 || args[0].isEmpty()) return 0;
        int amount = 1;
        if (args.length == 2) {
            if (!NUMERIC.matcher(args[1]).matches()) {
                source.sendFailure(Component.literal("That's not a number!"));
                return 0;
            }
            try {
                amount = Integer.parseInt(args[1]);
                if (amount == 0) {
                    source.sendFailure(Component.literal("Invalid number!"));
                    return 0;
                }
            } catch (NumberFormatException e) {
                source.sendFailure(Component.literal("Invalid number!"));
                return 0;
            }
        }

        String id = args[0].toUpperCase(Locale.ROOT);
        var item = SlimefunItems.get(id);
        if (item == null) {
            source.sendFailure(Component.literal("That item was not found!"));
            return 0;
        }

        String name = item.name().getString();
        String header = "Recipe for " + (amount == 1 ? "" : amount + " ") + name + ":";
        Map<String, Long> result = calculate(id, amount);
        source.sendSuccess(() -> Component.literal(header)
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE), false);
        result.entrySet().stream().filter(e -> e.getValue() > 0).sorted(Map.Entry.comparingByValue())
                .forEach(e -> {
                    ItemStack stack = e.getKey().startsWith("sf:")
                            ? SlimefunItems.stack(e.getKey().substring(3))
                            : BuiltInRegistries.ITEM.getValue(Identifier.parse(e.getKey())).getDefaultInstance();
                    long count = e.getValue();
                    int max = stack.getMaxStackSize();
                    String displayAmount = count > max
                            ? count + " (" + count / max + " x" + max + " + " + count % max + ")"
                            : Long.toString(count);
                    Component material = e.getKey().startsWith("sf:")
                            ? Component.literal(stack.getHoverName().getString()) : stack.getHoverName();
                    source.sendSuccess(() -> Component.literal(displayAmount + " of ").append(material)
                            .withStyle(ChatFormatting.YELLOW), false);
                });
        return 1;
    }

    public static Map<String, Long> calculate(String id, long amount) {
        String target = id.toUpperCase(Locale.ROOT);
        GridRecipe recipe = RECIPES.get(target);
        Map<String, Long> ledger = new LinkedHashMap<>();
        if (amount <= 0) return ledger;
        if (recipe == null) {
            ledger.put("sf:" + target, amount);
            return ledger;
        }

        // The requested item bypasses the blacklist; only its ingredients are filtered.
        Set<String> terminal = new HashSet<>();
        terminal.add(target);
        findCycleBreaks(recipe, new HashSet<>(), new HashSet<>(), terminal);
        addIngredients(ledger, recipe, operations(amount, recipe.out().count()));

        Map.Entry<String, Long> next;
        while ((next = nextDemand(ledger, terminal)) != null) {
            recipe = RECIPES.get(next.getKey().substring(3));
            int output = recipe.out().count();
            long operations = operations(next.getValue(), output);
            // Negative balances are surplus for subsequent branches.
            next.setValue(next.getValue() - output * operations);
            addIngredients(ledger, recipe, operations);
        }
        return ledger;
    }

    private static long operations(long amount, int output) {
        return (amount - 1) / output + 1;
    }

    private static void addIngredients(Map<String, Long> ledger, GridRecipe recipe, long operations) {
        for (Ingredient ingredient : recipe.grid()) {
            if (ingredient == null) continue;
            String key = ingredient.sfId() != null ? "sf:" + ingredient.sfId()
                    : BuiltInRegistries.ITEM.getKey(ingredient.item()).toString();
            ledger.merge(key, ingredient.count() * operations, Long::sum);
        }
    }

    private static Map.Entry<String, Long> nextDemand(Map<String, Long> ledger, Set<String> terminal) {
        for (var entry : ledger.entrySet()) {
            if (entry.getValue() > 0 && entry.getKey().startsWith("sf:")
                    && expandable(entry.getKey().substring(3), terminal) != null) {
                return entry;
            }
        }
        return null;
    }

    private static GridRecipe expandable(String id, Set<String> terminal) {
        if (id == null || terminal.contains(id) || BLACKLISTED_IDS.contains(id)) return null;
        GridRecipe recipe = RECIPES.get(id);
        return recipe == null || BLACKLISTED_TYPES.contains(recipe.type()) ? null : recipe;
    }

    private static void findCycleBreaks(GridRecipe recipe, Set<String> path, Set<String> visited,
                                       Set<String> terminal) {
        String id = recipe.out().sfId();
        if (path.contains(id)) {
            terminal.add(id);
            return;
        }
        if (!visited.add(id)) return;
        path.add(id);
        for (Ingredient ingredient : recipe.grid()) {
            GridRecipe child = ingredient == null ? null : expandable(ingredient.sfId(), terminal);
            if (child != null) findCycleBreaks(child, path, visited, terminal);
        }
        path.remove(id);
    }
}
