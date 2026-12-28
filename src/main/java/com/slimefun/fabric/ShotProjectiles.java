package com.slimefun.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Copy support for shot-carrying projectiles. Gun bullets and energy bolts are
 * vanilla entity types whose weapon behavior lives in their {@link Shot}, not
 * in NBT — an entity-type clone is a vanilla projectile that damages nothing.
 * The Still Path mirror uses this to build a rebound that keeps the weapon's
 * damage, range and fire.
 */
public final class ShotProjectiles {

    private ShotProjectiles() {}

    /** A fresh projectile carrying the original's shot behavior, or null when
     *  the original is not a shot-carrying projectile. The copy's range origin
     *  is rebased to the impact point: a rebound measured from the original
     *  muzzle would reject the return hit on a stationary shooter as too close. */
    public static Projectile copy(Projectile original, ServerLevel level) {
        if (original instanceof GunBullet bullet) {
            return new GunBullet(level, rebound(bullet.shot, original));
        }
        if (original instanceof EnergyBolt bolt) {
            return new EnergyBolt(level, rebound(bolt.shot, original));
        }
        return null;
    }

    private static Shot rebound(Shot shot, Projectile original) {
        return new Shot(original.position(), shot.minRange(), shot.range(),
                shot.damage(), shot.fire());
    }
}
