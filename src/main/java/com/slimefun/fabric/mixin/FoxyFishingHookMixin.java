package com.slimefun.fabric.mixin;

import com.slimefun.fabric.FoxyGhostBlocks;
import com.slimefun.fabric.FoxyTransport;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHook.class)
abstract class FoxyFishingHookMixin {
    @Inject(method = "retrieve", at = @At("HEAD"), cancellable = true)
    private void slimefun$onRetrieve(ItemStack rod, CallbackInfoReturnable<Integer> cir) {
        FishingHook hook = (FishingHook) (Object) this;
        if (!(hook.getPlayerOwner() instanceof ServerPlayer owner)) return;
        if (FoxyGhostBlocks.isGhost(hook.getHookedIn())) {
            cir.setReturnValue(0);
        } else if (hook.getHookedIn() instanceof ItemEntity caught) {
            caught.setItem(FoxyTransport.catchItem(owner, caught.getItem(), hook.getRandom()));
        }
    }

    @ModifyArg(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;<init>(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V"),
            index = 4)
    private ItemStack slimefun$replaceCatch(ItemStack caught) {
        FishingHook hook = (FishingHook) (Object) this;
        return hook.getPlayerOwner() instanceof ServerPlayer owner
                ? FoxyTransport.catchItem(owner, caught, hook.getRandom()) : caught;
    }
}
