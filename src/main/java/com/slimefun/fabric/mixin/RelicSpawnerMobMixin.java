package com.slimefun.fabric.mixin;

import com.slimefun.fabric.addons.RelicDrops;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BaseSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Tags spawner-spawned mobs (Relics of Cthonia anti-farm, upstream SpawnReason.SPAWNER). */
@Mixin(BaseSpawner.class)
public abstract class RelicSpawnerMobMixin {

    @ModifyArg(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;"
                    + "tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z"))
    private Entity slimefun$markSpawnerMob(Entity entity) {
        RelicDrops.markSpawnerMob(entity);
        return entity;
    }
}
