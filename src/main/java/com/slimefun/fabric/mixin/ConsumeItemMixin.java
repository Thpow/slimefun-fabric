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

    @Inject(method = "finishUsingItem", at = @At("TAIL"))
    private void slimefun$consumeEffects(Level level, LivingEntity entity,
            CallbackInfoReturnable<ItemStack> cir) {
        Consumables.onFinishUsing((ItemStack) (Object) this, level, entity);
    }
}
