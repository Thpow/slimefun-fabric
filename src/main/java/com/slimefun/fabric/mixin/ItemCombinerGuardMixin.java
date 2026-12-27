package com.slimefun.fabric.mixin;

import com.slimefun.fabric.VanillaCraftingGuard;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({net.minecraft.world.inventory.AnvilMenu.class,
        SmithingMenu.class})
public abstract class ItemCombinerGuardMixin {

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void slimefun$guardInputs(CallbackInfo ci) {
        var menu = (ItemCombinerMenu) (Object) this;
        var inputs = ((ItemCombinerMenuAccessor) menu).slimefun$inputSlots();
        boolean blocked = menu instanceof SmithingMenu
                ? VanillaCraftingGuard.blockedInSmithing(inputs.getItem(SmithingMenu.TEMPLATE_SLOT),
                        inputs.getItem(SmithingMenu.ADDITIONAL_SLOT))
                : VanillaCraftingGuard.anyBlocked(inputs);
        if (blocked) {
            for (var slot : menu.slots) {
                if (slot.container instanceof net.minecraft.world.inventory.ResultContainer) {
                    slot.set(ItemStack.EMPTY);
                }
            }
            ci.cancel();
        }
    }
}
