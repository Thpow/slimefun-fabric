package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Warfare;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fire-block combustion of dropped Pyro Powder. */
@Mixin(BaseFireBlock.class)
public abstract class PyroFireMixin {

    @Inject(method = "fireIgnite", at = @At("HEAD"))
    private static void slimefun$pyroCombust(Entity entity, CallbackInfo ci) {
        Warfare.onCombustByBlock(entity);
    }
}
