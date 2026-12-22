package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.slimefun.fabric.items.SlimefunItem;
import com.slimefun.fabric.items.SlimefunItems;

public class WarfareMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        SlimefunItems.SNIPER_RIFLE.setUseAction((player, stack) -> fireWeapon(player, stack, SlimefunItems.BULLET));
        SlimefunItems.ROCKET_LAUNCHER.setUseAction((player, stack) -> fireWeapon(player, stack, SlimefunItems.ROCKET));
    }

    private void fireWeapon(Player player, ItemStack weapon, SlimefunItem ammoType) {
        if (player.getInventory().contains(ammoType.getItemStack())) {
            player.getInventory().removeItem(ammoType.getItemStack());
            // Logic for projectile spawning would go here, using standard MC projectile entities
        }
    }
}