package com.slimefun.fabric.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Research-unlock fireworks explode visually but never damage entities (SF4
 * FireworksListener cancels damage from "Slimefun Research" rockets).
 */
@Mixin(FireworkRocketEntity.class)
public abstract class FireworkGuardMixin {

    // matches Researches.launchResearchFirework's entity tag
    private static final String RESEARCH_TAG = "slimefun_research";

    @Inject(method = "dealExplosionDamage", at = @At("HEAD"), cancellable = true)
    private void slimefun$harmlessResearchFirework(ServerLevel level, CallbackInfo ci) {
        if (((FireworkRocketEntity) (Object) this).entityTags().contains(RESEARCH_TAG)) {
            ci.cancel();
        }
    }
}
