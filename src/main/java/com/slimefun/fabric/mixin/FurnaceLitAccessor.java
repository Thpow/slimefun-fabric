package com.slimefun.fabric.mixin;

import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceLitAccessor {

    @Accessor("cookingTotalTime")
    int slimefun$getCookingTotalTime();

    @Accessor("litTimeRemaining")
    int slimefun$getLitTimeRemaining();

    @Accessor("litTimeRemaining")
    void slimefun$setLitTimeRemaining(int ticks);
}
