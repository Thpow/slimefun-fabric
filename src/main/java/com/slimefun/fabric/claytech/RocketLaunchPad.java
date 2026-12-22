package com.slimefun.fabric.claytech;

import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.machines.Machine;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class RocketLaunchpad extends Machine implements SlimefunAddon {

    public RocketLaunchpad() {
        super("ROCKET_LAUNCHPAD", Items.IRON_BLOCK, "Rocket Launchpad");
    }

    @Override
    public void onTick(net.minecraft.core.BlockPos pos, net.minecraft.server.level.ServerLevel level) {
        // Logic for rocket fueling and launch sequence
        // Uses machineState for fuel levels
        super.onTick(pos, level);
    }

    @Override
    public String getAddonName() {
        return "claytech-rockets";
    }
}