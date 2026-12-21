package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerMods;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SlimeTinker diamond modification: chance (level out of 10) to reflect the
 * incoming damage onto the living attacker and cancel it, matching upstream
 * PlayerDamagedListener#modCheckDiamond.
 */
@Mixin(LivingEntity.class)
public abstract class TinkerReflectMixin {

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void slimefun$diamondReflect(ServerLevel level, DamageSource source, float amount,
            CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ServerPlayer player)) {
            return;
        }
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        int modLevel = TinkerMods.state(player.getMainHandItem(), "DIAMOND").level();
        if (modLevel > 0 && player.getRandom().nextInt(10) < modLevel) {
            attacker.hurtServer(level, player.damageSources().playerAttack(player), amount);
            cir.setReturnValue(false);
        }
    }
}
