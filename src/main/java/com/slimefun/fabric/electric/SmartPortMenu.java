package com.slimefun.fabric.electric;

import net.minecraft.core.component.DataComponents;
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

import com.slimefun.fabric.SlimefunStorage;

/**
 * CrafterSmartPort GUI: the SF4 layout of 36 input slots (left columns),
 * a count indicator at slot 6, a divider column and 12 read-only output
 * slots (right columns). Items are backed by machineState via PortContainer.
 */
public final class SmartPortMenu extends AbstractContainerMenu {

    public static final int[] INPUT_SLOTS = {
            0, 1, 2, 3, 4, 5, 9, 10, 11, 12, 13, 14, 18, 19, 20, 21, 22, 23,
            27, 28, 29, 30, 31, 32, 36, 37, 38, 39, 40, 41, 45, 46, 47, 48, 49, 50};
    public static final int[] OUTPUT_SLOTS = {
            7, 8, 16, 17, 25, 26, 34, 35, 43, 44, 52, 53};
    private static final int COUNT_SLOT = 6;

    private SmartPortMenu(int syncId, Inventory inv, Container view) {
        super(MenuType.GENERIC_9x6, syncId);
        for (int i = 0; i < 54; i++) {
            if (outputIndex(i) >= 0) {
                addSlot(new OutSlot(view, i, 0, 0));
            } else if (inputIndex(i) >= 0) {
                addSlot(new LimitedSlot((PortView) view, i, 0, 0));
            } else {
                addSlot(new DecoSlot(view, i, 0, 0));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 0, 0));
        }
    }

    private static int inputIndex(int menuSlot) {
        for (int i = 0; i < INPUT_SLOTS.length; i++) {
            if (INPUT_SLOTS[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    private static int outputIndex(int menuSlot) {
        for (int i = 0; i < OUTPUT_SLOTS.length; i++) {
            if (OUTPUT_SLOTS[i] == menuSlot) {
                return i;
            }
        }
        return -1;
    }

    public static void open(Player player, String posKey) {
        var st = SlimefunStorage.get(player.level().getServer());
        AutoCrafters.PortContainer port = new AutoCrafters.PortContainer(st, posKey);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new SmartPortMenu(syncId, inv, new PortView(st, posKey, port)),
                com.slimefun.fabric.ComputerGui.windowTitle("Crafter Smart Port", "crafter")));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 54) {
            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!moveItemStackTo(stack, 0, INPUT_SLOTS.length, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    /**
     * 54-slot view over the PortContainer: input slots map to port 0-35,
     * output slots to port 36-47, everything else is display-only.
     */
    private static final class PortView implements Container {
        private final SlimefunStorage st;
        private final String key;
        private final AutoCrafters.PortContainer port;
        private final SimpleContainer deco = new SimpleContainer(54);

        PortView(SlimefunStorage st, String key, AutoCrafters.PortContainer port) {
            this.st = st;
            this.key = key;
            this.port = port;
            ItemStack clock = new ItemStack(Items.CLOCK);
            clock.set(DataComponents.CUSTOM_NAME, Component.literal("Ingredient count"));
            clock.setCount(Math.max(1, st.machineState(key).getIntOr("ingredient_count", 1)));
            deco.setItem(COUNT_SLOT, clock);
            for (int i = 0; i < 54; i++) {
                if (inputIndex(i) < 0 && outputIndex(i) < 0 && i != COUNT_SLOT) {
                    deco.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
                }
            }
        }

        @Override
        public ItemStack getItem(int slot) {
            int in = inputIndex(slot);
            if (in >= 0) {
                return port.getItem(in);
            }
            int out = outputIndex(slot);
            if (out >= 0) {
                return port.getItem(36 + out);
            }
            return deco.getItem(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            int in = inputIndex(slot);
            if (in >= 0) {
                port.setItem(in, stack);
                return;
            }
            int out = outputIndex(slot);
            if (out >= 0) {
                port.setItem(36 + out, stack);
            }
        }

        @Override
        public int getContainerSize() {
            return 54;
        }

        @Override
        public boolean isEmpty() {
            return port.isEmpty();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack cur = getItem(slot).copy();
            ItemStack removed = cur.split(amount);
            setItem(slot, cur);
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack cur = getItem(slot);
            setItem(slot, ItemStack.EMPTY);
            return cur;
        }

        @Override
        public void setChanged() {
            port.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < 48; i++) {
                port.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    /**
     * Input slot enforcing SF4's per-item amount limit: each distinct item may
     * occupy at most INPUT_SLOTS.length/ingredientCount stacks (in items).
     */
    private static final class LimitedSlot extends Slot {
        private final PortView view;

        LimitedSlot(PortView view, int slot, int x, int y) {
            super(view, slot, x, y);
            this.view = view;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            int count = Math.max(1,
                    view.st.machineState(view.key).getIntOr("ingredient_count", 1));
            int limit = INPUT_SLOTS.length / count * stack.getMaxStackSize();
            int total = stack.getCount();
            for (int i = 0; i < 36; i++) {
                ItemStack cur = view.port.getItem(i);
                if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, stack)) {
                    total += cur.getCount();
                }
            }
            return total <= limit;
        }
    }

    private static final class OutSlot extends Slot {
        OutSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) { return false; }

        @Override
        public boolean mayPlace(ItemStack stack) { return false; }
    }
}
