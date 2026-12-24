package com.slimefun.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** What a fired gun projectile carries (upstream BulletListener metadata). */
record Shot(Vec3 origin, double minRange, double range, int damage, boolean fire) {

    void hit(Projectile projectile, Entity target) {
        double distance = origin.distanceTo(target.position());
        if (!(projectile.level() instanceof ServerLevel level)
                || distance < minRange || distance > range) {
            return;
        }
        target.hurtServer(level,
                level.damageSources().thrown(projectile, projectile.getOwner()), damage);
        if (fire) {
            target.setRemainingFireTicks(target.getRemainingFireTicks() + 60);
        }
    }

    /** Nothing past this point can be damaged; the margin covers large hitboxes. */
    boolean spent(Projectile projectile) {
        return projectile.position().distanceTo(origin) > range + 8;
    }
}
