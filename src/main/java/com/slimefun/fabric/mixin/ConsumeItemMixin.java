package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Consumables;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies Slimefun consume effects (juices, medicine) when a stack is eaten/drunk. */
@Mixin(ItemStack.class)
public abstract class ConsumeItemMixin {

    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void slimefun$consumeEffects(Level level, LivingEntity entity,
            CallbackInfoReturnable<ItemStack> cir) {
        // HEAD with a count-1 copy: at TAIL vanilla has already shrunk the
        // stack, so consuming the final item leaves a count-0 (empty) stack
        // whose sf id no longer resolves — effects silently never applied
        // (clay coffee night vision lost on the last sip).
        Consumables.onFinishUsing(
                ((ItemStack) (Object) this).copyWithCount(1), level, entity);
    }
}
