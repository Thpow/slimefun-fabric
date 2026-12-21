package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerMods;
import com.slimefun.fabric.TinkerProgression;
import com.slimefun.fabric.TinkerTools;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Upstream DurabilityListener: reinforced plate modification cancels damage
 *  with a 10%-per-level chance (doubled for reinforced-alloy tools), and any
 *  damage that would break a Tinker's item instead caps it at max - 1 so the
 *  item survives in its broken state. */
@Mixin(ItemStack.class)
public abstract class TinkerDurabilityMixin {

    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerDurability(int amount, ServerLevel level, ServerPlayer player,
            java.util.function.Consumer<ItemStack> onBreak, CallbackInfo ci) {
        ItemStack stack = (ItemStack) (Object) this;
        if (!TinkerProgression.isTool(stack) && !TinkerProgression.isArmour(stack)) {
            return;
        }
        int plateLevel = TinkerMods.state(stack, "MOD_PLATE").level();
        if (plateLevel > 0) {
            if (isReinforced(stack)) {
                plateLevel *= 2;
            }
            if (level.getRandom().nextInt(10) < plateLevel) {
                ci.cancel();
                return;
            }
        }
        if (stack.getDamageValue() + amount >= stack.getMaxDamage()) {
            stack.setDamageValue(stack.getMaxDamage() - 1);
            ci.cancel();
        }
    }

    /** Upstream ItemUtils#isReinforced: reinforced-alloy rod (tools) or
     *  plates (armour). */
    private static boolean isReinforced(ItemStack stack) {
        if (TinkerProgression.isTool(stack)) {
            return "REINFORCED_ALLOY".equals(TinkerTools.materialFromVisibleLore(stack, 'R'));
        }
        return "REINFORCED_ALLOY".equals(TinkerTools.materialFromVisibleLore(stack, 'P'));
    }
}
