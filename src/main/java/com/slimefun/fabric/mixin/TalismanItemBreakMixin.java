package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Talismans;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Talisman of the Anvil: when a held tool/armor piece would break, the talisman
 * restores it to full durability instead (Slimefun4 PlayerItemBreakEvent path).
 */
@Mixin(ItemStack.class)
public abstract class TalismanItemBreakMixin {

    @Inject(method = "hurtAndBreak", at = @At("HEAD"), cancellable = true)
    private void slimefun$anvilTalisman(int amount, ServerLevel level, ServerPlayer player,
            Consumer<ItemStack> onBroken, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isDamageableItem()
                && self.getDamageValue() + amount >= self.getMaxDamage()
                && Talismans.trigger(player, "ANVIL_TALISMAN")) {
            self.setDamageValue(0);
            ci.cancel();
        }
    }
}
