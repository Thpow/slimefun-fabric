package com.slimefun.fabric;

import java.util.List;
import net.minecraft.world.item.Items;

/** Upstream InfinityExpansion quarry tier values and weighted base resource table. */
public final class InfinityQuarrySpec {
    private InfinityQuarrySpec() {}

    public record Tier(String id, int speed, int chanceDenominator, int energyPerTick, boolean netherResources) {}
    public static final List<Tier> TIERS = List.of(
            new Tier("BASIC_QUARRY", 1, 6, 300, false),
            new Tier("ADVANCED_QUARRY", 2, 4, 900, true),
            new Tier("VOID_QUARRY", 6, 2, 3600, true),
            new Tier("INFINITY_QUARRY", 64, 1, 36000, true));

    // Entries intentionally repeat: Quarry chooses one list entry uniformly.
    public static final List<net.minecraft.world.item.Item> BASE_WEIGHTS = List.of(
            Items.COAL, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT,
            Items.COPPER_INGOT, Items.COPPER_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI,
            Items.EMERALD, Items.DIAMOND);

    public static int producedAmount(Tier tier) { return tier.speed(); }
    public static boolean producesCobblestone(int randomBound, Tier tier) {
        return randomBound < 0 || randomBound >= tier.chanceDenominator();
    }
}
