package com.slimefun.fabric.warfare;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.crafting.Machines;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;

public class WarfareMechanics implements ModInitializer, SlimefunAddon {

    @Override
    public void onInitialize() {
        Machines.registerInteract("SF_CANNON", this::fireCannon);
        Machines.registerInteract("SF_MORTAR", this::fireMortar);
    }

    private void fireCannon(Level level, BlockPos pos) {
        if (!level.isClientSide) {
            PrimedTnt tnt = new PrimedTnt(EntityType.TNT, level);
            tnt.setPos(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
            tnt.setFuse(20);
            level.addFreshEntity(tnt);
        }
    }

    private void fireMortar(Level level, BlockPos pos) {
        if (!level.isClientSide) {
            PrimedTnt tnt = new PrimedTnt(EntityType.TNT, level);
            tnt.setPos(pos.getX() + 0.5, pos.getY() + 2.0, pos.getZ() + 0.5);
            tnt.setDeltaMovement(0, 1.5, 0);
            tnt.setFuse(40);
            level.addFreshEntity(tnt);
        }
    }

    @Override
    public String getAddonName() {
        return "SlimefunWarfare";
    }
}