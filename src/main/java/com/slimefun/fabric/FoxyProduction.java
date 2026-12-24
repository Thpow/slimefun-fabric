package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;

public final class FoxyProduction {
    private record Job(ItemStack output, int ticks, int first, int second) {}
    private static final List<String> TOOLS = List.of("wooden", "stone", "iron", "golden", "diamond", "netherite");
    private static final List<String> ARMOR = List.of("leather", "chainmail", "iron", "golden", "diamond", "netherite");

    public static boolean handles(String id) {
        return switch (id) {
            case "IMPROVEMENT_FORGE", "POTION_MIXER", "FORCEFIELD_DOME" -> true;
            default -> false;
        };
    }

    public static boolean tick(SlimefunStorage storage, ServerLevel level, String key, String id) {
        var state = storage.machineState(key);
        if (id.equals("FORCEFIELD_DOME")) return FoxyField.power(level, state, key);
        var in = state.getListOrEmpty("in");
        var a = Electric.decodeStack(in.getCompoundOrEmpty(0));
        var b = Electric.decodeStack(in.getCompoundOrEmpty(1));
        Job job = switch (id) {
            case "IMPROVEMENT_FORGE" -> forge(a,b);
            case "POTION_MIXER" -> mix(a,b);
            default -> null;
        };
        // Keep inputs in their real slots until completion so breaking a stalled machine refunds them.
        if (job == null || !insert(state, job.output(), false)) {
            state.remove("foxyJob");
            state.putInt("progress", 0);
            return false;
        }
        CompoundTag output = Electric.encodeStack(job.output());
        if (output.isEmpty()) return false;
        int progress = output.equals(state.getCompoundOrEmpty("foxyJob")) ? state.getIntOr("progress", 0) : 0;
        state.put("foxyJob", output);
        state.putInt("progress_max", job.ticks());
        if (++progress >= job.ticks()) {
            insert(state, job.output(), true);
            a.shrink(job.first());
            b.shrink(job.second());
            in.set(0, Electric.encodeStack(a));
            if (in.size() > 1) in.set(1, Electric.encodeStack(b));
            state.remove("foxyJob");
            progress = 0;
        }
        state.putInt("progress", progress);
        storage.touchMachines();
        return true;
    }

    private static boolean insert(CompoundTag state, ItemStack result, boolean commit) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            var current = Electric.decodeStack(out.getCompoundOrEmpty(i));
            if (!current.isEmpty() && (!ItemStack.isSameItemSameComponents(current, result)
                    || current.getCount() >= current.getMaxStackSize())) continue;
            if (commit) {
                while (out.size() <= i) out.add(new CompoundTag());
                out.set(i, Electric.encodeStack(result.copyWithCount(current.getCount()+1)));
                state.put("out", out);
            }
            return true;
        }
        return false;
    }

    private static Job forge(ItemStack a, ItemStack b) {
        ItemStack tool = "IMPROVEMENT_CORE".equals(SlimefunItems.idOf(a)) ? b
                : "IMPROVEMENT_CORE".equals(SlimefunItems.idOf(b)) ? a : ItemStack.EMPTY;
        if (tool.isEmpty() || SlimefunItems.idOf(tool) != null) return null;
        String[] name = BuiltInRegistries.ITEM.getKey(tool.getItem()).getPath().split("_", 2);
        if (name.length != 2) return null;
        var tiers = switch (name[1]) {
            case "sword", "axe", "pickaxe", "hoe", "shovel" -> TOOLS;
            case "helmet", "chestplate", "leggings", "boots" -> ARMOR;
            default -> List.<String>of();
        };
        int index = tiers.indexOf(name[0]);
        if (index < 0 || index + 1 >= tiers.size()) return null;
        var next = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(tiers.get(index+1) + "_" + name[1]));
        return new Job(tool.transmuteCopy(next, 1), 45, 1, 1);
    }

    private static Job refine(ItemStack a, ItemStack b, int tier) {
        if (tier < 0 || tier > 10) return null;
        int first = "GOLD_DUST".equals(SlimefunItems.idOf(a)) ? Math.min(a.getCount(), tier+1) : 0;
        int second = tier + 1 - first;
        if (second > 0 && (!"GOLD_DUST".equals(SlimefunItems.idOf(b)) || b.getCount() < second)) return null;
        return new Job(refineryOption(tier), 2 * (3 + tier/2), first, second);
    }

    public static ItemStack refineryOption(int tier) {
        if (tier >= 0 && tier < 11) return SlimefunItems.stack("GOLD_" + (4 + tier * 2) + "K");
        ItemStack none = new ItemStack(Items.STAINED_GLASS_PANE.red());
        none.set(DataComponents.CUSTOM_NAME, Component.literal("None"));
        return none;
    }

    public static boolean tickRefinery(SlimefunStorage storage, CompoundTag state, boolean powered) {
        ItemStack pending = Electric.decodeStack(state.getCompoundOrEmpty("refineryOutput"));
        if (!pending.isEmpty()) {
            int progress = state.getIntOr("progress", 0);
            if (progress >= state.getIntOr("progress_max", 0)) {
                if (Electric.insertIntoMachineList(state, "out", pending, 2).isEmpty()) {
                    state.remove("refineryOutput");
                    state.putInt("progress", 0);
                    state.putInt("progress_max", 0);
                    storage.touchMachines();
                }
                return false;
            }
            if (powered) {
                state.putInt("progress", progress + 1);
                storage.touchMachines();
            }
            return powered;
        }
        ListTag in = state.getListOrEmpty("in");
        ItemStack a = Electric.decodeStack(in.getCompoundOrEmpty(0));
        ItemStack b = Electric.decodeStack(in.getCompoundOrEmpty(1));
        Job job = refine(a, b, state.getIntOr("goldTier", -1));
        if (job == null) return false;
        boolean fits = false;
        for (int i = 0; i < 2; i++) {
            ItemStack slot = Electric.decodeStack(state.getListOrEmpty("out").getCompoundOrEmpty(i));
            fits |= slot.isEmpty() || ItemStack.isSameItemSameComponents(slot, job.output())
                    && slot.getCount() < slot.getMaxStackSize();
        }
        if (!fits) return false;
        a.shrink(job.first());
        b.shrink(job.second());
        if (!in.isEmpty()) in.set(0, Electric.encodeStack(a));
        if (in.size() > 1) in.set(1, Electric.encodeStack(b));
        state.put("refineryOutput", Electric.encodeStack(job.output()));
        state.putInt("progress", 0);
        state.putInt("progress_max", job.ticks());
        storage.touchMachines();
        return false;
    }

    public static boolean refineryReady(CompoundTag state) {
        return state.contains("refineryOutput")
                && state.getIntOr("progress", 0) >= state.getIntOr("progress_max", 0);
    }

    private static Job mix(ItemStack a, ItemStack b) {
        if (!a.is(b.getItem()) || !(a.is(Items.POTION) || a.is(Items.SPLASH_POTION) || a.is(Items.LINGERING_POTION))
                || SlimefunItems.idOf(a) != null || SlimefunItems.idOf(b) != null) return null;
        var effects = new LinkedHashMap<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, MobEffectInstance>();
        for (var stack : List.of(a,b)) {
            var contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            for (var effect : contents.getAllEffects()) effects.merge(effect.getEffect(), effect,
                    (old, next) -> old.getAmplifier() >= next.getAmplifier() ? old : next);
        }
        var result = a.copyWithCount(1);
        result.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0x00ffff),
                List.copyOf(effects.values()), Optional.empty()));
        String kind = a.is(Items.POTION) ? "" : a.is(Items.SPLASH_POTION) ? "Splash " : "Lingering ";
        result.set(DataComponents.CUSTOM_NAME, Component.literal("Combined " + kind + "Potion"));
        result.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Not usable in Brewing Stand"))));
        return new Job(result, 12*(1+effects.size()), 1, 1);
    }
}
