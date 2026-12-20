package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Piglin barter drops: any item a piglin throws has a 7% chance to be replaced
 * with STRANGE_NETHER_GOO (Slimefun4 PiglinListener.onPiglinDropItem).
 */
@Mixin(Entity.class)
public abstract class PiglinBarterMixin {

    @Inject(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void slimefun$barterDrop(ServerLevel level, ItemStack stack,
            CallbackInfoReturnable<ItemEntity> cir) {
        ItemEntity drop = cir.getReturnValue();
        Entity self = (Entity) (Object) this;
        if (drop == null || !(self instanceof Piglin)
                || ThreadLocalRandom.current().nextInt(100) >= 7) {
            return;
        }
        String id = SlimefunItems.idOf(drop.getItem());
        if (!"STRANGE_NETHER_GOO".equals(id)) {
            drop.setItem(SlimefunItems.stack("STRANGE_NETHER_GOO"));
        }
    }
}
