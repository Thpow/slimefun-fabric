package com.slimefun.fabric;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Vanilla-client chest interfaces for the two TranscEndence machines whose
 * layouts differ from AContainer. Layouts and functional slots match upstream:
 * Oscillator polarizer 19 + outputs 24/25; Overloader inputs 19-22 + zot 25.
 */
public final class TranscendenceMachinesMenu extends AbstractContainerMenu {
    private static final int SIZE = 45;
    private final boolean overloader;

    private TranscendenceMachinesMenu(int syncId, Inventory playerInv, Container machineInv,
            boolean overloader) {
        super(MenuType.GENERIC_9x5, syncId);
        this.overloader = overloader;
        for (int i = 0; i < SIZE; i++) {
            if (isDecoration(i, overloader)) {
                addSlot(new DecoSlot(machineInv, i, 0, 0));
            } else if (!overloader && (i == 24 || i == 25)) {
                addSlot(new OutputSlot(machineInv, i, 0, 0));
            } else {
                addSlot(new Slot(machineInv, i, 0, 0));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 0, 0));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 0, 0));
        }
    }

    public static void open(Player player, String posKey, String machineId, String title) {
        boolean overloader = "ZOT_OVERLOADER".equals(machineId);
        MachineView view = new MachineView(player, posKey, overloader);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new TranscendenceMachinesMenu(syncId, inv, view, overloader),
                Component.literal(title)));
    }

    static boolean isDecoration(int slot, boolean overloader) {
        if (overloader) {
            return !(slot >= 19 && slot <= 22 || slot == 25);
        }
        return !(slot == 19 || slot == 24 || slot == 25);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved;
        if (index < SIZE) {
            moved = moveItemStackTo(stack, SIZE, slots.size(), true);
        } else {
            int[] targets = overloader ? new int[] {19, 20, 21, 22, 25} : new int[] {19};
            moved = moveIntoTargets(stack, targets);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    private boolean moveIntoTargets(ItemStack stack, int[] targets) {
        boolean moved = false;
        for (int target : targets) {
            if (stack.isEmpty()) {
                break;
            }
            Slot slot = slots.get(target);
            if (!slot.mayPlace(stack)) {
                continue;
            }
            ItemStack current = slot.getItem();
            if (current.isEmpty()) {
                int amount = Math.min(stack.getCount(), stack.getMaxStackSize());
                slot.setByPlayer(stack.split(amount));
                moved = true;
            } else if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() < current.getMaxStackSize()) {
                int amount = Math.min(stack.getCount(), current.getMaxStackSize() - current.getCount());
                current.grow(amount);
                stack.shrink(amount);
                slot.setChanged();
                moved = true;
            }
        }
        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
    }

    private static final class OutputSlot extends Slot {
        OutputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
    }

    /** Container view backed by the persistent machine-state item lists. */
    private static final class MachineView implements Container {
        private final SlimefunStorage storage;
        private final String key;
        private final boolean overloader;
        private final SimpleContainer decoration = new SimpleContainer(SIZE);

        MachineView(Player player, String key, boolean overloader) {
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.key = key;
            this.overloader = overloader;
            for (int i = 0; i < SIZE; i++) {
                if (isDecoration(i, overloader)) {
                    decoration.setItem(i, decorationItem(i, overloader));
                }
            }
        }

        private static ItemStack decorationItem(int slot, boolean overloader) {
            net.minecraft.world.item.Item item;
            if (overloader) {
                boolean cyan = slot >= 9 && slot <= 14 || slot == 18 || slot == 23
                        || slot >= 27 && slot <= 32;
                boolean red = slot >= 15 && slot <= 17 || slot == 24 || slot == 26
                        || slot >= 33 && slot <= 35;
                item = cyan ? Items.STAINED_GLASS_PANE.cyan()
                        : red ? Items.STAINED_GLASS_PANE.red() : Items.STAINED_GLASS_PANE.gray();
            } else {
                boolean orange = slot >= 14 && slot <= 17 || slot == 23 || slot == 26
                        || slot >= 32 && slot <= 35;
                boolean purple = slot >= 9 && slot <= 11 || slot == 18 || slot == 20
                        || slot >= 27 && slot <= 29;
                item = orange ? Items.STAINED_GLASS_PANE.orange()
                        : purple ? Items.STAINED_GLASS_PANE.purple() : Items.STAINED_GLASS_PANE.gray();
            }
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
            return stack;
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private String section(int slot) {
            if (overloader) {
                if (slot >= 19 && slot <= 22) {
                    return "in:" + (slot - 19);
                }
                if (slot == 25) {
                    return "zot:0";
                }
            } else {
                if (slot == 19) {
                    return "polarizer:0";
                }
                if (slot == 24) {
                    return "out:0";
                }
                if (slot == 25) {
                    return "out:1";
                }
            }
            return null;
        }

        @Override public int getContainerSize() { return SIZE; }
        @Override public boolean isEmpty() { return false; }

        @Override
        public ItemStack getItem(int slot) {
            String section = section(slot);
            if (section == null) {
                return decoration.getItem(slot);
            }
            int colon = section.indexOf(':');
            return TranscendenceMachines.slot(state(), section.substring(0, colon),
                    Integer.parseInt(section.substring(colon + 1)));
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String section = section(slot);
            if (section == null) {
                return;
            }
            int colon = section.indexOf(':');
            TranscendenceMachines.writeSlot(state(), section.substring(0, colon),
                    Integer.parseInt(section.substring(colon + 1)), stack);
            storage.touchMachines();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (section(slot) == null || current.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = current.split(amount);
            setItem(slot, current);
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (section(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override public void setChanged() { storage.touchMachines(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() {}
    }
}
