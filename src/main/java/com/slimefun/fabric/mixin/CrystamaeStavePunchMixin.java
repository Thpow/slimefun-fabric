package com.slimefun.fabric.mixin;

import com.slimefun.fabric.CrystamaeHistoriaMagic;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CrystamaeStavePunchMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handlePunch", at = @At("TAIL"))
    private void slimefun$castStaveOnPunch(ServerboundPunchPacket packet, CallbackInfo ci) {
        CrystamaeHistoriaMagic.castLeftClick(player);
    }
}
