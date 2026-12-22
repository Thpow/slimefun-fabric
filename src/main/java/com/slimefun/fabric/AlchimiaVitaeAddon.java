package com.slimefun.fabric;

import com.slimefun4.api.Slimefun;
import com.slimefun4.api.addons.AddonBase;

public class AlchimiaVitaeAddon extends AddonBase {
    public AlchimiaVitaeAddon() {
        super("AlchimiaVitae");
    }

    @Override
    public void onEnable() {
        Slimefun.getLogger().info("AlchimiaVitae addon enabled");
    }
}