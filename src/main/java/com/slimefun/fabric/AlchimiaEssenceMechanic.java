package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import com.slimefun.fabric.mechanics.Mechanics;
import java.util.Map;

/**
 * Registers the Alchimia plant and essence acquisition loop.
 *
 * <p>This mechanic adds a simple plant that drops an Alchimia Essence when broken.
 * The plant is represented by the item {@code ALCHIMIA_PLANT} (base: {@code WHEAT_SEEDS})
 * and the essence by {@code ALCHIMIA_ESSENCE} (base: {@code GLOWSTONE_DUST}).
 *
 * <p>The mechanic is data‑driven via {@link Mechanics#registerMechanic(String, Map)}.
 * It mirrors the upstream implementation: planting the seed creates a custom block
 * that, when broken, yields the essence. The block does not drop the seed itself,
 * matching the vanilla‑client rule (no hidden state is stored on the client).
 */
public class AlchimiaEssenceMechanic implements ModInitializer {

    private static final String MECHANIC_ID = "alchimia_essence_plant";

    @Override
    public void onInitialize() {
        // Register the plant mechanic.
        // The map keys follow the data‑driven schema used by other mechanics:
        //   type   – the mechanic type (plant)
        //   seed   – the item ID used to plant
        //   block  – the internal block ID representing the grown plant
        //   drop   – the item ID dropped when the plant is broken
        //   growth – number of ticks required to grow (optional, defaults to 200)
        Mechanics.registerMechanic(MECHANIC_ID, Map.of(
                "type", "plant",
                "seed", "ALCHIMIA_PLANT",
                "block", "ALCHIMIA_PLANT_BLOCK",
                "drop", "ALCHIMIA_ESSENCE",
                "growth", 200
        ));
    }
}