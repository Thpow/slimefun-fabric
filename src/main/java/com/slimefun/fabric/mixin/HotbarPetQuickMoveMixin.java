package com.slimefun.fabric.mixin;

import com.slimefun.fabric.HotbarPetMechanics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Shift-clicked pet heads skip the helmet slot that would refuse them. */
@Mixin(InventoryMenu.class)
public abstract class HotbarPetQuickMoveMixin {

    @Redirect(method = "quickMoveStack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;"))
    private EquipmentSlot slimefun$petsAreNotArmor(Player player, ItemStack stack) {
        return HotbarPetMechanics.isPet(stack)
                ? EquipmentSlot.MAINHAND : player.getEquipmentSlotForItem(stack);
    }
}
