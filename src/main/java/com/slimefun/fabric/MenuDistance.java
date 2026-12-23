package com.slimefun.fabric;

import net.minecraft.world.entity.player.Player;

/**
 * Vanilla container rule: menus close when the player moves more than 8 blocks
 * from the interacted block. posKey format is "dim;x;y;z". Menus backed by a
 * placed machine must delegate their {@code stillValid} here — an always-valid
 * menu stays open across teleports and later clicks land in the far-away block.
 */
public final class MenuDistance {

    private MenuDistance() { }

    public static boolean stillValid(String posKey, Player player) {
        if (posKey == null) {
            return true;
        }
        try {
            String[] parts = posKey.substring(posKey.indexOf(';') + 1).split(";");
            double dx = Integer.parseInt(parts[0]) + 0.5 - player.getX();
            double dy = Integer.parseInt(parts[1]) + 0.5 - player.getY();
            double dz = Integer.parseInt(parts[2]) + 0.5 - player.getZ();
            return dx * dx + dy * dy + dz * dz <= 64.0;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
