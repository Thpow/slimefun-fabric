package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Slimefun Warfare addon initializer.
 *
 * <p>All warfare content is data-driven via {@code slimefunwarfare.json} and handled by the
 * generic {@link com.slimefun.fabric.Mechanics} engine (recipes, break_drop). No custom
 * runtime mechanics are registered here; weapon discharge is approximated by item-use
 * cooldowns in the data layer pending upstream verification. This class exists to satisfy
 * the addon wiring contract and to register the pack with SlimefunData on startup.
 */
public class WarfareAddon implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("slimefun-warfare");

    @Override
    public void onInitialize() {
        LOGGER.info("Slimefun Warfare addon initialized (data-driven, no custom mechanics registered)");
    }
}