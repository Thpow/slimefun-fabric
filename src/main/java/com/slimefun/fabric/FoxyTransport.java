package com.slimefun.fabric;

import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;

public final class FoxyTransport {
    private static final Set<String> BOOSTED = Set.of(
            "BOOSTED_RAIL", "BOOSTED_ACTIVATOR_RAIL", "BOOSTED_DETECTOR_RAIL", "BOOSTED_POWERED_RAIL");

    private FoxyTransport() {}

    public static ItemStack catchItem(ServerPlayer owner, ItemStack caught, RandomSource random) {
        return "POSEIDONS_FISHING_ROD".equals(SlimefunItems.idOf(owner.getMainHandItem()))
                && FoxyMachinesMechanics.enabled(owner, "POSEIDONS_FISHING_ROD")
                && random.nextInt(100) < 8 ? SlimefunItems.stack("POSEIDONS_BLESSING") : caught;
    }

    public static double railSpeed(ServerLevel level, AbstractMinecart cart, double vanilla) {
        if (!Addons.isEnabled("foxymachines")) return vanilla;
        var pos = cart.getCurrentBlockPosOrRailBelow();
        if (!level.getBlockState(pos).is(BlockTags.RAILS)) return vanilla;
        String id = SlimefunBlocks.idAt(level, pos);
        return id != null && BOOSTED.contains(id) ? 1.0 : vanilla;
    }
}
