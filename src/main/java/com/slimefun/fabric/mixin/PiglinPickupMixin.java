package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Piglins never pick up slimefun items (SF4 PiglinListener.onPickup) — keeps
 * sf items on gold-adjacent bases out of bartering.
 */
@Mixin(PiglinAi.class)
public abstract class PiglinPickupMixin {

    @Inject(method = "pickUpItem", at = @At("HEAD"), cancellable = true)
    private static void slimefun$noSlimefunPickup(ServerLevel level, Piglin piglin,
            ItemEntity itemEntity, CallbackInfo ci) {
        if (SlimefunItems.idOf(itemEntity.getItem()) != null) {
            ci.cancel();
        }
    }
}
