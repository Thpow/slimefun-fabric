package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Upstream ModuleListener: a Power Suit Helmet stops a stare from drawing an
 * Enderman. One already angry at the wearer (they hit it) behaves normally.
 */
@Mixin(Enderman.class)
public abstract class EndermanHelmetMixin {

    @Inject(method = "isBeingStaredBy", at = @At("HEAD"), cancellable = true)
    private void slimefun$helmetHidesStare(Player player, CallbackInfoReturnable<Boolean> cir) {
        Enderman self = (Enderman) (Object) this;
        if ("POWER_SUIT_HELMET".equals(
                SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.HEAD)))
                && self.level() instanceof ServerLevel level
                && !self.isAngryAt(player, level)) {
            cir.setReturnValue(false);
        }
    }
}
