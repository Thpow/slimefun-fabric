package com.slimefun.fabric;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public record CultivationProfile(int level, int speed, int strength, boolean analyzed) {
    private static final String KEY = "cultivation_profile";
    public static final CultivationProfile DEFAULT = new CultivationProfile(1, 1, 1, false);

    public static CultivationProfile fromSeed(ItemStack seed) {
        CultivationProfile profile = explicitFromSeed(seed);
        return profile == null ? DEFAULT : profile;
    }

    static CultivationProfile explicitFromSeed(ItemStack seed) {
        var data = seed.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.getCompound(KEY).isPresent() ? fromState(tag) : null;
    }

    public static CultivationProfile fromState(CompoundTag state) {
        if (state == null || !state.contains(KEY)) {
            return DEFAULT;
        }
        CompoundTag tag = state.getCompoundOrEmpty(KEY);
        return new CultivationProfile(tag.getIntOr("level", 1), tag.getIntOr("speed", 1),
                tag.getIntOr("strength", 1), tag.getBooleanOr("analyzed", false));
    }

    void save(CompoundTag state) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("level", level);
        tag.putInt("speed", speed);
        tag.putInt("strength", strength);
        tag.putBoolean("analyzed", analyzed);
        state.put(KEY, tag);
    }

    public ItemStack seed(String id) {
        ItemStack stack = SlimefunItems.stack(id);
        if (!stack.isEmpty()) {
            SlimefunItems.mergeData(stack, this::save);
            if (analyzed) {
                var lore = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
                lore.add(Component.empty());
                lore.addAll(stats());
                stack.set(DataComponents.LORE, new ItemLore(lore));
            }
        }
        return stack;
    }

    List<Component> stats() {
        return List.of(Component.literal("Drop Level: " + level),
                Component.literal("Growth Speed: " + speed),
                Component.literal("Breed Strength: " + strength));
    }

    CultivationProfile analyze() {
        return new CultivationProfile(level, speed, strength, true);
    }

    double growthRate(double base) {
        return base * level;
    }

    int yield(int base) {
        return base * (1 + level / 5);
    }

    CultivationProfile mutate(CultivationProfile mate, RandomSource random) {
        int averageStrength = (strength + mate.strength + 1) / 2;
        double chance = 0.1 + averageStrength / 10.0;
        return new CultivationProfile(
                mutateStat((level + mate.level + 1) / 2, chance, random),
                mutateStat((speed + mate.speed + 1) / 2, chance, random),
                mutateStat(averageStrength, chance, random), false);
    }

    private static int mutateStat(int average, double chance, RandomSource random) {
        return Math.min(10, average + (random.nextDouble() <= chance ? 1 : 0));
    }
}
