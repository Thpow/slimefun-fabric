package com.slimefun.fabric;

import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** The Energy Rifle's shulker bullet: no homing target and no levitation. */
final class EnergyBolt extends ShulkerBullet {

    private final Shot shot;

    EnergyBolt(Level level, Shot shot) {
        super(EntityTypes.SHULKER_BULLET, level);
        this.shot = shot;
    }

    @Override
    public void tick() {
        super.tick();
        if (shot.spent(this)) {
            discard();
        }
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        shot.hit(this, result.getEntity());
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
