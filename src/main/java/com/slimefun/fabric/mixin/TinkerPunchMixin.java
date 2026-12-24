package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.TinkerModifierEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TinkerPunchMixin {

    @Shadow public ServerPlayer player;

    @Unique private BlockPos slimefun$brokenPunchTarget;
    @Unique private int slimefun$brokenPunchTick;

    @WrapOperation(method = "handlePlayerAction",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayerGameMode;handleBlockBreakAction(Lnet/minecraft/core/BlockPos;Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;Lnet/minecraft/core/Direction;II)V"))
    private void slimefun$rememberBrokenPunchTarget(ServerPlayerGameMode gameMode, BlockPos pos,
            ServerboundPlayerActionPacket.Action action, Direction direction, int maxY, int sequence,
            Operation<Void> original) {
        var level = player.level();
        boolean hitBlock = action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                && player.isWithinBlockInteractionRange(pos, 1.0)
                && level.isLoaded(pos)
                && !level.getBlockState(pos).isAir();
        original.call(gameMode, pos, action, direction, maxY, sequence);
        if (hitBlock && level.getBlockState(pos).isAir()) {
            slimefun$brokenPunchTarget = pos;
            slimefun$brokenPunchTick = level.getServer().getTickCount();
        }
    }

    @Inject(method = "handlePunch", at = @At("TAIL"))
    private void slimefun$tinkerPunch(ServerboundPunchPacket packet, CallbackInfo ci) {
        BlockPos brokenTarget = slimefun$brokenPunchTick == player.level().getServer().getTickCount()
                ? slimefun$brokenPunchTarget : null;
        slimefun$brokenPunchTarget = null;
        if (((ServerGamePacketListenerImpl) (Object) this).hasClientLoaded()) {
            TinkerModifierEffects.onPunch(player, brokenTarget);
        }
    }
}
