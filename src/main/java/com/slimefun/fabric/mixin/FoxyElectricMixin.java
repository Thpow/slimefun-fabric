package com.slimefun.fabric.mixin;

import com.slimefun.fabric.FoxyProduction;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Electric.class)
abstract class FoxyElectricMixin {
    @Inject(method = "tickMachine", at = @At("HEAD"), cancellable = true)
    private static void foxyTick(SlimefunStorage storage, ServerLevel level, String key, String id,
            Electric.MachineCfg config, CallbackInfoReturnable<Boolean> result) {
        if (FoxyProduction.handles(id)) result.setReturnValue(FoxyProduction.tick(storage, level, key, id));
    }
}
