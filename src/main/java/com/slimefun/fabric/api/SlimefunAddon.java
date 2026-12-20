package com.slimefun.fabric.api;

/**
 * Entry point for code-based Slimefun addons. Declare it in the addon mod's
 * {@code fabric.mod.json}:
 *
 * <pre>{@code
 * "entrypoints": {
 *   "slimefun:addon": [ "com.example.mymod.MySlimefunAddon" ]
 * }
 * }</pre>
 *
 * Invoked while the Slimefun data tables are still mutable — before items,
 * recipes, and researches are indexed — so registrations behave exactly
 * like built-in content. Pure-data addons don't need this class at all:
 * a {@code slimefun-addon.json} resource inside any mod jar (or a
 * {@code .json} file in {@code config/slimefun-addons/}) is loaded
 * automatically.
 */
@FunctionalInterface
public interface SlimefunAddon {

    void onSlimefunRegister(SlimefunAddonRegistry registry);
}
