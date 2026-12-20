package com.slimefun.fabric.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface AbstractArrowAccessor {

    @Accessor("baseDamage")
    double slimefun$getBaseDamage();

    @Accessor("baseDamage")
    void slimefun$setBaseDamage(double damage);

    @Invoker("setPierceLevel")
    void slimefun$setPierceLevel(byte level);

    @Invoker("isInGround")
    boolean slimefun$isInGround();
}
