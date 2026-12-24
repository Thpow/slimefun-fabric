package com.slimefun.fabric.item;

import java.util.UUID;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** A real chest menu backed by a persisted Slimefun backpack. */
public final class BackpackMenu extends ChestMenu {

    private final UUID backpackId;
    private final Runnable onClose;

    public BackpackMenu(
            MenuType<?> type, int syncId, Inventory playerInventory, Container container, int rows,
            UUID backpackId, Runnable onClose) {
        super(type, syncId, playerInventory, container, rows);
        this.backpackId = backpackId;
        this.onClose = onClose;
    }

    UUID backpackId() {
        return backpackId;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        // Block putting a backpack inside a backpack (nesting/dupe guard).
        if (slot >= 0 && slot < getContainer().getContainerSize()) {
            if (Backpacks.sizeOf(Backpacks.idOf(getCarried())) != null) {
                return;
            }
            // ContainerInput.SWAP: the swapped-in stack comes from the hotbar
            // (button is the hotbar index), not the carried stack.
            if (input == ContainerInput.SWAP
                    && Backpacks.sizeOf(Backpacks.idOf(
                            player.getInventory().getItem(button))) != null) {
                return;
            }
        }
        super.clicked(slot, button, input, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        if (slot >= getContainer().getContainerSize() && slot < slots.size()
                && Backpacks.sizeOf(Backpacks.idOf(slots.get(slot).getItem())) != null) {
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, slot);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        onClose.run();
    }
}
