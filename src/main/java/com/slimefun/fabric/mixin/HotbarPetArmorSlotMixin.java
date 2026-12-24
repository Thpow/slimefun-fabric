package com.slimefun.fabric.mixin;

import com.slimefun.fabric.HotbarPetMechanics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Upstream HotbarPets GeneralListener: pet heads cannot be worn. */
@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
public abstract class HotbarPetArmorSlotMixin {

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void slimefun$rejectPets(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (HotbarPetMechanics.isPet(stack)) {
            cir.setReturnValue(false);
        }
    }
}
