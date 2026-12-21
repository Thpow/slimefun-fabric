package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/** Supreme armor, weapons, and tools implement Slimefun's Soulbound attribute. */
public final class SupremeGear {
    private SupremeGear() {}

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damage) -> {
            if (entity instanceof ServerPlayer player) stashOnDeath(player);
            return true;
        });
    }

    static boolean isSoulbound(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || !id.startsWith("SUPREME_")) return false;
        var def = SlimefunItems.get(id);
        if (def != null && "SlimefunArmorPiece".equals(def.itemClass())) return true;
        return id.matches("SUPREME_(BOW|SHIELD|SWORD|AXE|PICKAXE|SHOVEL)_(THORNIUM|MAGIC|RARE|EPIC|LEGENDARY|SUPREME)")
                || id.matches("SUPREME_(ADAMANTIUM|AURUM|TITANIUM)_(SWORD|AXE|PICKAXE|SHOVEL)");
    }

    /** Called before Player.die drops inventory; kept stacks are restored by SoulboundKeep. */
    static void stashOnDeath(ServerPlayer player) {
        if (player.level().getGameRules().get(GameRules.KEEP_INVENTORY)) return;
        Inventory inventory = player.getInventory();
        List<ItemStack> kept = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (isSoulbound(stack)) {
                kept.add(stack.copy());
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        if (!kept.isEmpty()) SoulboundKeep.stash(player.getUUID(), kept);
    }
}
