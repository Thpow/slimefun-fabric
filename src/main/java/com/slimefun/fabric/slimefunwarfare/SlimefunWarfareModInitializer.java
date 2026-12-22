package com.slimefun.fabric.slimefunwarfare;

import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.data.SlimefunData;
import com.slimefun.fabric.items.SlimefunItems;
import com.slimefun.fabric.blocks.SlimefunBlocks;
import com.slimefun.fabric.Mechanics;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SlimefunWarfareModInitializer implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("slimefun-warfare");

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing Slimefun Warfare pack");
    }
}