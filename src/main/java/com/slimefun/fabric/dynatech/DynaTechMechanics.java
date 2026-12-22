package com.slimefun.fabric.dynatech;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.Mechanics;
import net.fabricmc.api.ModInitializer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class DynaTechMechanics implements ModInitializer {
    @Override
    public void onInitialize() {
        Mechanics.registerTickable(SlimefunItems.idOf("ITEM_BAND"), (player) -> {
            if (player instanceof ServerPlayer sp) {
                AABB box = sp.getBoundingBox().inflate(5.0);
                List<ItemEntity> items = sp.level().getEntitiesOfClass(ItemEntity.class, box);
                for (ItemEntity item : items) {
                    if (sp.getInventory().add(item.getItem())) {
                        item.discard();
                    }
                }
            }
        });
    }
}