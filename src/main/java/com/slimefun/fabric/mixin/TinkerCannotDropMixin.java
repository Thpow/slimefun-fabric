package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerTools;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Upstream DropItemListener: a tool whose rod is solder or unpatentablum, or
 * armour whose links are solder, cannot be dropped ("This cannot be dropped.").
 */
@Mixin(ServerPlayer.class)
public abstract class TinkerCannotDropMixin {

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$blockTinkerDrop(ItemStack stack, boolean throwRandomly, net.minecraft.util.Prediction prediction,
            CallbackInfoReturnable<net.minecraft.world.entity.item.ItemEntity> ci) {
        if (slimefun$cannotDrop(stack)) {
            ((ServerPlayer) (Object) this).sendSystemMessage(Component.literal("This cannot be dropped."));
            ci.setReturnValue(null);
        }
    }

    private static boolean slimefun$cannotDrop(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        String rod = TinkerTools.materialFromVisibleLore(stack, 'R');
        if (rod != null) {
            return rod.equals("SOLDER") || rod.equals("UNPATENTABLIUM");
        }
        String links = TinkerTools.materialFromVisibleLore(stack, 'L');
        return links != null && links.equals("SOLDER");
    }
}
