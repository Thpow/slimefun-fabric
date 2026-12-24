package com.slimefun.fabric;

import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** A gun's llama spit; vanilla clients see an ordinary one. */
final class GunBullet extends LlamaSpit {

    private final Shot shot;

    GunBullet(Level level, Shot shot) {
        super(EntityTypes.LLAMA_SPIT, level);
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
    protected void onHitEntity(EntityHitResult result) {
        shot.hit(this, result.getEntity());
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (result.getType() != HitResult.Type.MISS) {
            discard();
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
