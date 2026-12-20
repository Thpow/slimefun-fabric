package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Hopper-facing view of a machine's state-backed inventory. Slots 0-1 map to
 * the "in" list, 2-7 to "out" (matching MachineMenu's two input / six output
 * slots). Inserts go to input slots, extracts come from output slots —
 * SF4's getSlotsAccessedByItemTransport for standard machines.
 */
public final class MachineContainer implements WorldlyContainer {

    private static final int[] IN = {0, 1};
    private static final int[] OUT = {2, 3, 4, 5, 6, 7};

    private final SlimefunStorage st;
    private final String key;
    private final boolean insertable;

    public MachineContainer(SlimefunStorage st, String key) {
        this(st, key, true);
    }

    public MachineContainer(SlimefunStorage st, String key, boolean insertable) {
        this.st = st;
        this.key = key;
        this.insertable = insertable;
    }

    private ItemStack at(int slot) {
        CompoundTag state = st.machineState(key);
        String list = slot < 2 ? "in" : "out";
        int i = slot < 2 ? slot : slot - 2;
        ListTag inv = state.getListOrEmpty(list);
        return i < inv.size()
                ? Electric.decodeStack(inv.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
    }

    private void put(int slot, ItemStack stack) {
        CompoundTag state = st.machineState(key);
        String list = slot < 2 ? "in" : "out";
        int i = slot < 2 ? slot : slot - 2;
        ListTag inv = state.getListOrEmpty(list);
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(stack));
        state.put(list, inv);
        st.touchMachines();
    }

    // ---------------- WorldlyContainer ----------------

    @Override
    public int[] getSlotsForFace(Direction side) {
        // hoppers below pull products; everything else feeds inputs
        return side == Direction.DOWN ? OUT : IN;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction dir) {
        return insertable && slot < 2;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction dir) {
        return slot >= 2;
    }

    // ---------------- Container ----------------

    @Override
    public int getContainerSize() {
        return 8;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < 8; i++) {
            if (!at(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return at(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack cur = at(slot).copy();
        ItemStack removed = cur.split(amount);
        put(slot, cur);
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack cur = at(slot);
        put(slot, ItemStack.EMPTY);
        return cur;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        put(slot, stack);
    }

    @Override
    public void setChanged() {
        st.touchMachines();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < 8; i++) {
            put(i, ItemStack.EMPTY);
        }
    }
}
