package com.slimefun.fabric.guide;

import java.util.Map;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** Read-only chest screen for the Horizons Field Guide; slots can carry actions. */
public final class GuideMenu extends ChestMenu {

    private final Map<Integer, Runnable> actions;

    public GuideMenu(int syncId, Inventory playerInventory, Container container,
            Map<Integer, Runnable> actions) {
        super(MenuType.GENERIC_9x6, syncId, playerInventory, container, 6);
        this.actions = actions;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        // Player-inventory slots (below the menu grid) behave normally.
        if (slot >= getContainer().getContainerSize()) {
            super.clicked(slot, button, input, player);
            return;
        }
        Runnable action = actions.get(slot);
        if (input == ContainerInput.PICKUP && action != null) {
            action.run();
        }
        // The client predicts the pickup before the server replies; every
        // swallowed click needs a full resync or a ghost item sticks to the
        // cursor.
        this.sendAllDataToRemote();
    }
}
