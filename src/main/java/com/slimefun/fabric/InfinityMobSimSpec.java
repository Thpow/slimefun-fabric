package com.slimefun.fabric;

import java.util.Map;

/** Per-card tier costs and XP values from upstream MobDataTier. */
public final class InfinityMobSimSpec {
    private InfinityMobSimSpec() {}
    public record Tier(int xp, int energy) {}
    public static final Map<String, Tier> TIERS = Map.of(
            "PASSIVE", new Tier(75, 1),
            "NEUTRAL", new Tier(150, 1),
            "HOSTILE", new Tier(300, 2),
            "ADVANCED", new Tier(600, 4),
            "MINI_BOSS", new Tier(4_500, 32),
            "BOSS", new Tier(9_000, 96));
    public static final int CHAMBER_BASE_ENERGY = 150;
    public static final int CHAMBER_BUFFER = 15_000;
    public static final int DEFAULT_INTERVAL_TICKS = 20;
}
