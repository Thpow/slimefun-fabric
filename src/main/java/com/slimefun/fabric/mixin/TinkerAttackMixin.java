package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.TinkerTraitEntityDamage;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Upstream EntityDamagedListener: when a player attacks a living entity with a
 * Tinker's tool/armour, trait handlers compose a damage modifier pipeline
 * (including the quartz modification) applied after vanilla damage calculation.
 */
@Mixin(Player.class)
public abstract class TinkerAttackMixin {

    @WrapOperation(method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean slimefun$tinkerDamagePipeline(Entity instance, DamageSource source, float damage,
            Operation<Boolean> original) {
        Player player = (Player) (Object) this;
        return original.call(instance, source, TinkerTraitEntityDamage.applyDamagePipeline(player, instance, damage));
    }
}
