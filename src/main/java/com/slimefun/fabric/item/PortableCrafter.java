package com.slimefun.fabric.item;

import com.slimefun.fabric.SlimefunItems;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Portable Crafter: right-click while holding it to open a
 * crafting UI without placing a Crafting Table.
 */
public final class PortableCrafter {

    private static final Component TITLE = Component.literal("Crafting");

    public static void register() {
        UseItemCallback.EVENT.register(PortableCrafter::onUse);
    }

    private static InteractionResult onUse(Player player, Level level, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!"PORTABLE_CRAFTER".equals(SlimefunItems.idOf(stack))) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.CONSUME;
        }
        openMenu(player);
        return InteractionResult.CONSUME;
    }

    /** Opens the portable crafting UI (also used by MultiTools and the Workbench pet). */
    public static void openMenu(Player player) {
        player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, p) -> new CraftingMenu(syncId, inventory,
                        // NULL access would skip result updates and discard the grid on close
                        ContainerLevelAccess.create(p.level(), p.blockPosition())) {
                    @Override
                    public boolean stillValid(Player viewer) {
                        return true;
                    }
                },
                TITLE));
    }
}
