package com.slimefun.fabric.electric;

import net.minecraft.world.item.ItemStack;

/** Test-visible accessor for the zot charge lore parse (same-package visibility). */
public final class MachineSpecialsZotAccess {
    private MachineSpecialsZotAccess() {}

    public static int charge(ItemStack zot) {
        return MachineSpecials.zotCharge(zot);
    }
}
