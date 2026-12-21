package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.TinkerMods;
import com.slimefun.fabric.TinkerTraitPlayerDamaged;
import com.slimefun.fabric.TinkerTraits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tinker's incoming-damage pipeline, upstream PlayerDamagedListener plus the
 * diamond modification (PlayerDamagedListener#modCheckDiamond):
 * - diamond mod: chance (level out of 10) to reflect full damage onto the
 *   living attacker and cancel the hit entirely;
 * - material traits compose damageMod / cancellation for incoming damage,
 *   applied to the post-reduction amount inside actuallyHurt. Knockback and
 *   hurt effects outside actuallyHurt still apply when a trait cancels —
 *   a small documented deviation from upstream's full event cancellation.
 */
@Mixin(LivingEntity.class)
public abstract class TinkerReflectMixin {

    /** Pre-reduction incoming damage per player: upstream EventFriend.initialDamage
     *  is the Bukkit event damage (pre-reduction), so traits that read it
     *  (e.g. plateSingInfinity) must see the amount before armor reduction even
     *  though mods are applied post-reduction inside actuallyHurt. Single-threaded
     *  server: overwritten by nested damage of the same entity, which only the
     *  diamond-reflect recursion can cause (documented). */
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void slimefun$diamondReflect(ServerLevel level, DamageSource source, float amount,
            CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ServerPlayer player)) {
            return;
        }
        TinkerTraits.PRE_REDUCTION.put(player.getUUID(), amount);
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        int modLevel = TinkerMods.state(player.getMainHandItem(), "DIAMOND").level();
        if (modLevel > 0 && player.getRandom().nextInt(10) < modLevel) {
            attacker.hurtServer(level, player.damageSources().playerAttack(player), amount);
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "hurtServer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void slimefun$tinkerIncomingPipeline(LivingEntity self, ServerLevel level, DamageSource source,
            float amount, Operation<Void> original) {
        if (!(self instanceof ServerPlayer player)) {
            original.call(self, level, source, amount);
            return;
        }
        TinkerTraits.Friend friend = TinkerTraitPlayerDamaged.runPipeline(player, source, amount);
        if (friend == null) {
            original.call(self, level, source, amount);
            return;
        }
        if (friend.cancelEvent || friend.damageMod == 0) {
            return;
        }
        double result = friend.damageOverride != null ? friend.damageOverride : friend.initialDamage * friend.damageMod;
        if (result > 0) {
            original.call(self, level, source, (float) result);
        }
    }
}
