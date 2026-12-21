package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerMods;
import com.slimefun.fabric.TinkerProgression;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Upstream EntityDamagedListener#modCheckQuartz: +20% damage per quartz
 *  modification level, applied after vanilla/enchant damage calculation. */
@Mixin(Player.class)
public abstract class TinkerAttackMixin {

    @ModifyArg(method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 1)
    private float slimefun$quartzDamage(float damage) {
        Player player = (Player) (Object) this;
        ItemStack held = player.getMainHandItem();
        if (!TinkerProgression.isTool(held)) {
            return damage;
        }
        int level = TinkerMods.state(held, "QUARTZ").level();
        if (level <= 0) {
            return damage;
        }
        return (float) (damage * (1 + level * 0.2));
    }
}
