package com.slimefun.fabric.mixin;

import com.slimefun.fabric.addons.RelicsOfCthoniaMechanics;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Relic voiders intercept the pickup itself (upstream EntityPickupItemEvent). */
@Mixin(ItemEntity.class)
public abstract class RelicVoiderPickupMixin {

    @Shadow private int pickupDelay;
    @Shadow private UUID target;

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void slimefun$voidRelic(Player player, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (player instanceof ServerPlayer serverPlayer && self.isAlive() && pickupDelay == 0
                && (target == null || target.equals(player.getUUID()))
                && RelicsOfCthoniaMechanics.voidOnPickup(serverPlayer, self)) {
            ci.cancel();
        }
    }
}
