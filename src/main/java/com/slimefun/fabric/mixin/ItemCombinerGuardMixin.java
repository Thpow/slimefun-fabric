package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anvils and smithing tables produce no result from slimefun items. */
@Mixin({net.minecraft.world.inventory.AnvilMenu.class,
        net.minecraft.world.inventory.SmithingMenu.class})
public abstract class ItemCombinerGuardMixin {

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void slimefun$blockSlimefunInputs(CallbackInfo ci) {
        var menu = (ItemCombinerMenu) (Object) this;
        if (VanillaCraftingGuard.anyBlocked(
                ((ItemCombinerMenuAccessor) menu).slimefun$inputSlots())) {
            for (var slot : menu.slots) {
                if (slot.container instanceof net.minecraft.world.inventory.ResultContainer) {
                    slot.set(ItemStack.EMPTY);
                }
            }
            ci.cancel();
        }
    }
}
