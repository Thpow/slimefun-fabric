package com.slimefun.fabric.mixin;

import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gametest-only: mock players are created and culled by the hundreds, and every
 *  discard normally triggers compressed playerdata + advancement JSON disk writes
 *  which jstack showed saturating the server thread (UnixFileDispatcherImpl.write0
 *  in 2/3 samples). The test world is ephemeral — player saves are pure waste. */
@Mixin(PlayerDataStorage.class)
public abstract class GametestNoPlayerSaveMixin {

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void slimefun$skipPlayerSaveInGametest(net.minecraft.world.entity.player.Player player,
            CallbackInfo ci) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            ci.cancel();
        }
    }
}
