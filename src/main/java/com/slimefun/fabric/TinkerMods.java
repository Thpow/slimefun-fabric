package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** Visible SlimeTinker modification state and upstream modification rules. */
public final class TinkerMods {

    private static final int CLICK_INFO = 0xe4ed32;
    private static final int PASSIVE = 0xaaaaaa;

    public record ModDefinition(String key, String display, Map<Integer, Integer> requirements,
            boolean tool, boolean armour) {}
    public record ModState(int level, int progress) {}
    public record Result(ItemStack item, int leftover, String error) {}

    private static final Map<String, ModDefinition> DEFINITIONS = new LinkedHashMap<>();

    static {
        define("REDSTONE", Items.REDSTONE, null, true, false,
                Map.of(1, 128, 2, 256, 3, 384, 4, 512, 5, 1024));
        define("LAPIS_LAZULI", Items.LAPIS_LAZULI, null, true, false,
                Map.of(1, 128, 2, 256, 3, 384, 4, 512, 5, 1024));
        define("QUARTZ", Items.QUARTZ, null, true, false,
                Map.of(1, 128, 2, 256, 3, 384, 4, 512, 5, 1024));
        define("DIAMOND", Items.DIAMOND, null, true, false,
                Map.of(1, 64, 2, 128, 3, 256, 4, 512));
        define("EMERALD", Items.EMERALD, null, true, false,
                Map.of(1, 256, 2, 512, 3, 1024, 4, 2048));
        define("MOD_PLATE", null, "MOD_PLATE", true, true,
                Map.of(1, 1, 2, 1, 3, 1, 4, 1, 5, 1, 6, 1, 7, 1, 8, 1, 9, 1, 10, 1));
    }

    private static void define(String key, net.minecraft.world.item.Item vanilla, String slimefun,
            boolean tool, boolean armour, Map<Integer, Integer> requirements) {
        DEFINITIONS.put(key, new ModDefinition(
                key, TinkerTools.titleCase(key), requirements, tool, armour));
    }

    private TinkerMods() {}

    public static ModDefinition definitionOf(ItemStack stack) {
        for (ModDefinition definition : DEFINITIONS.values()) {
            if ("MOD_PLATE".equals(definition.key())) {
                if ("MOD_PLATE".equals(SlimefunItems.idOf(stack))) {
                    return definition;
                }
            } else if (stack.is(switch (definition.key()) {
                case "REDSTONE" -> Items.REDSTONE;
                case "LAPIS_LAZULI" -> Items.LAPIS_LAZULI;
                case "QUARTZ" -> Items.QUARTZ;
                case "DIAMOND" -> Items.DIAMOND;
                case "EMERALD" -> Items.EMERALD;
                default -> Items.AIR;
            })) {
                return definition;
            }
        }
        return null;
    }

    public static Map<String, ModState> states(ItemStack stack) {
        Map<String, ModState> states = new LinkedHashMap<>();
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return states;
        }
        for (Component line : lore.lines()) {
            String text = line.getString();
            for (ModDefinition definition : DEFINITIONS.values()) {
                String prefix = definition.display() + " Level ";
                if (!text.startsWith(prefix)) {
                    continue;
                }
                Matcher matcher = Pattern.compile(Pattern.quote(prefix)
                        + "(\\d+) - \\((?:(\\d+)/(\\d+)|MAX)\\)").matcher(text);
                if (matcher.matches()) {
                    int progress = matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : 0;
                    states.put(definition.key(), new ModState(
                            Integer.parseInt(matcher.group(1)), progress));
                }
            }
        }
        return states;
    }

    public static ModState state(ItemStack stack, String key) {
        return states(stack).getOrDefault(key, new ModState(0, 0));
    }

    /** Apply the upstream ModificationStation operation without mutating the inputs. */
    public static Result apply(ItemStack input, ItemStack modInput) {
        if (input.isEmpty()) {
            return error("Input a tool/piece of armour into the first slot.");
        }
        if (input.getCount() > 1) {
            return error("Nope - nerd");
        }
        boolean tool = TinkerProgression.isTool(input);
        boolean armour = TinkerProgression.isArmour(input);
        if (!tool && !armour) {
            return error("The item in the first slot isn't an assembled tool or armour piece.");
        }
        ModDefinition definition = definitionOf(modInput);
        if (definition == null || (tool && !definition.tool()) || (armour && !definition.armour())) {
            return error("Input a valid modifier into the second slot.");
        }

        ItemStack output = input.copy();
        Map<String, ModState> states = new LinkedHashMap<>(states(output));
        ModState state = states.getOrDefault(definition.key(), new ModState(0, 0));
        int nextLevel = state.level() + 1;
        Integer nextRequirement = definition.requirements().get(nextLevel);
        if (nextRequirement == null) {
            return error("You have already maxed out this modifier");
        }

        TinkerProgression.Progress progress = TinkerProgression.progress(output);
        int freeSlots = progress.modSlots();
        if (state.progress() <= 0) {
            if (freeSlots == 0) {
                return error("You do not have enough free Modification slots for this");
            }
            freeSlots--;
        }

        int requiredAmount = nextRequirement - state.progress();
        int leftover;
        int newLevel = state.level();
        int newProgress;
        if (requiredAmount <= modInput.getCount()) {
            leftover = modInput.getCount() - requiredAmount;
            newLevel++;
            newProgress = 0;
        } else {
            leftover = 0;
            newProgress = state.progress() + modInput.getCount();
        }
        states.put(definition.key(), new ModState(newLevel, newProgress));
        List<Component> lines = modLines(states);
        output.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream()
                .filter(line -> line.getString().startsWith(TinkerTraitInteract.RECALL_LOCATION))
                .forEach(lines::add);
        TinkerProgression.rewriteLore(output,
                new TinkerProgression.Progress(progress.level(), progress.exp(),
                        progress.requiredExp(), freeSlots),
                lines);
        return new Result(output, leftover, null);
    }

    private static Result error(String message) {
        return new Result(ItemStack.EMPTY, 0, message);
    }

    private static List<Component> modLines(Map<String, ModState> states) {
        List<Component> lines = new ArrayList<>();
        for (ModDefinition definition : DEFINITIONS.values()) {
            ModState state = states.get(definition.key());
            if (state == null || (state.level() <= 0 && state.progress() <= 0)) {
                continue;
            }
            String suffix;
            Integer next = definition.requirements().get(state.level() + 1);
            if (next == null) {
                suffix = " - (MAX)";
            } else {
                suffix = " - (" + state.progress() + "/" + next + ")";
            }
            lines.add(Component.empty()
                    .append(Component.literal(definition.display() + " Level " + state.level())
                            .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(CLICK_INFO)).withItalic(false)))
                    .append(Component.literal(suffix)
                            .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(PASSIVE)).withItalic(false))));
        }
        return lines;
    }
}
