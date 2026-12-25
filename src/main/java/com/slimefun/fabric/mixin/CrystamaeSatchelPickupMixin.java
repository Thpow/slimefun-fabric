package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.CrystamaeSatchel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntity.class)
public abstract class CrystamaeSatchelPickupMixin {
    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean slimefun$collectCrystamaeCrystals(Inventory inventory, ItemStack stack,
            Operation<Boolean> original) {
        if (!CrystamaeSatchel.collect(inventory, stack, (ItemEntity) (Object) this)) {
            return original.call(inventory, stack);
        }
        stack.setCount(0);
        return true;
    }
}
