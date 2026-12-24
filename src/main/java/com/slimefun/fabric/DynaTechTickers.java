package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class DynaTechTickers implements ModInitializer {

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                DynaTechMechanics.tickMachines(server);
            }
        });
    }
}
