package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.slimefun.fabric.FoxyGhostBlocks;
import com.slimefun.fabric.FoxyTransport;
import com.slimefun.fabric.addons.ClayTechFood;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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

    @ModifyExpressionValue(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
    private ObjectArrayList<ItemStack> slimefun$replaceCatch(ObjectArrayList<ItemStack> caught) {
        FishingHook hook = (FishingHook) (Object) this;
        if (!(hook.getPlayerOwner() instanceof ServerPlayer owner) || caught.isEmpty()) {
            return caught;
        }
        boolean blessing = false;
        for (int i = 0; i < caught.size(); i++) {
            ItemStack original = caught.get(i);
            ItemStack replacement = FoxyTransport.catchItem(owner, original, hook.getRandom());
            caught.set(i, replacement);
            blessing |= replacement != original;
        }
        if (!blessing && ClayTechFood.fish(owner, hook.getRandom())) {
            caught.clear();
        }
        return caught;
    }
}
