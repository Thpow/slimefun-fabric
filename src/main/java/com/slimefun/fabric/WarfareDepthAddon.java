package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;

/**
 * Addon initializer for the {@code slimefunwarfare} pack.
 *
 * <p>This class registers the pack's custom mechanics at startup.
 * Currently the pack's data-driven mechanics are defined in
 * {@code src/main/resources/slimefun/addons/slimefunwarfare.json}.
 * No additional runtime code is required, but the initializer is
 * necessary to satisfy Fabric's ModInitializer contract.</p>
 */
public class WarfareDepthAddon implements ModInitializer {

    @Override
    public void onInitialize() {
        // No explicit Java-side registration needed at this time.
        // The pack's JSON annotations are loaded by SlimefunData.
        // This placeholder ensures the addon is recognized by the mod loader.
    }
}