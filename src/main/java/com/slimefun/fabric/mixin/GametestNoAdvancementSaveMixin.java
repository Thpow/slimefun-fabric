package com.slimefun.fabric.mixin;

import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gametest-only: advancement JSON writes per culled mock player — same disk-write
 *  saturation class as the playerdata save suppression. */
@Mixin(PlayerAdvancements.class)
public abstract class GametestNoAdvancementSaveMixin {

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void slimefun$skipAdvancementSaveInGametest(CallbackInfo ci) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            ci.cancel();
        }
    }
}
