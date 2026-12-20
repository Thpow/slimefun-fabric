package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Talismans;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Talisman of the Wise: positive xp gains are doubled (20% chance per pickup).
 */
@Mixin(Player.class)
public abstract class TalismanXpMixin {

    @Inject(method = "giveExperiencePoints", at = @At("HEAD"))
    private void slimefun$wiseTalisman(int points, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (points <= 0 || !(self instanceof ServerPlayer player)
                || Talismans.XP_IN_PROGRESS.get()
                || !Talismans.trigger(player, "WISE_TALISMAN")) {
            return;
        }
        Talismans.XP_IN_PROGRESS.set(true);
        try {
            player.giveExperiencePoints(points);
        } finally {
            Talismans.XP_IN_PROGRESS.set(false);
        }
    }
}
