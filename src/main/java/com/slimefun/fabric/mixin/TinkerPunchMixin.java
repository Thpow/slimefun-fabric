package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerModifierEffects;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TinkerPunchMixin {

    @Shadow public ServerPlayer player;

    @Inject(method = "handlePunch", at = @At("TAIL"))
    private void slimefun$tinkerPunch(ServerboundPunchPacket packet, CallbackInfo ci) {
        if (((ServerGamePacketListenerImpl) (Object) this).hasClientLoaded()) {
            TinkerModifierEffects.onPunch(player);
        }
    }
}
