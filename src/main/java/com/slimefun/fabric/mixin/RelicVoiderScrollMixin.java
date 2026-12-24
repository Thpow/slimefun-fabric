package com.slimefun.fabric.mixin;

import com.slimefun.fabric.addons.RelicsOfCthoniaMechanics;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sneak-scrolling off a relic voider adjusts its quota (upstream PlayerItemHeldEvent). */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class RelicVoiderScrollMixin {

    @Shadow public ServerPlayer player;

    @Inject(method = "handleSetCarriedItem", cancellable = true, at = @At(value = "INVOKE",
            shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
                    + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;"
                    + "Lnet/minecraft/server/level/ServerLevel;)V"))
    private void slimefun$voiderQuota(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        if (RelicsOfCthoniaMechanics.onHotbarChange(player, packet.getSlot())) {
            ci.cancel();
        }
    }
}
