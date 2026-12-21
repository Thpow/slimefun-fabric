package com.slimefun.fabric;

import java.util.Map;

/** Exact item capacities defined by upstream Storage.setup. */
public final class InfinityStorageSpec {
    private InfinityStorageSpec() {}
    public static final Map<String, Integer> CAPACITY = Map.of(
            "BASIC_STORAGE", 6_400,
            "ADVANCED_STORAGE", 25_600,
            "REINFORCED_STORAGE", 102_400,
            "VOID_STORAGE", 409_600,
            "INFINITY_STORAGE", 1_600_000_000);
}
