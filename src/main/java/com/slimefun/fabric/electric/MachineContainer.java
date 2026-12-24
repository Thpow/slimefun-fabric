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
 * SF4's getSlotsAccessedByItemTransport for standard machines. The backpack
 * loader and unloader expose their own input/output counts instead.
 */
public final class MachineContainer implements WorldlyContainer {

    private final int inputs;
    private final int[] in;
    private final int[] out;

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
        String id = st.blockMap().get(key);
        boolean backpackMachine = "BACKPACK_LOADER".equals(id) || "BACKPACK_UNLOADER".equals(id);
        this.inputs = backpackMachine ? MachineMenu.inputSlotsFor(id) : 2;
        int outputs = backpackMachine ? MachineMenu.outputSlotsFor(id) : 6;
        this.in = java.util.stream.IntStream.range(0, inputs).toArray();
        this.out = java.util.stream.IntStream.range(inputs, inputs + outputs).toArray();
    }

    // broadcastChanges queries every slot of every open menu every tick; NBT-decoding
    // per query was the menu CPU spiral (jstack-verified in gametest runs). machine
    // ticks write fresh CompoundTag instances into the list, so reference identity of
    // the backing tag is a correct invalidation key.
    private final java.util.Map<Integer, CompoundTag> slotTags = new java.util.HashMap<>();
    private final java.util.Map<Integer, ItemStack> slotStacks = new java.util.HashMap<>();

    private ItemStack at(int slot) {
        CompoundTag state = st.machineState(key);
        String list = slot < inputs ? "in" : "out";
        int i = slot < inputs ? slot : slot - inputs;
        ListTag inv = state.getListOrEmpty(list);
        if (i >= inv.size()) {
            return ItemStack.EMPTY;
        }
        CompoundTag tag = inv.getCompoundOrEmpty(i);
        if (slotTags.get(slot) == tag) {
            return slotStacks.get(slot);
        }
        ItemStack decoded = Electric.decodeStack(tag);
        slotTags.put(slot, tag);
        slotStacks.put(slot, decoded);
        return decoded;
    }

    private void put(int slot, ItemStack stack) {
        CompoundTag state = st.machineState(key);
        String list = slot < inputs ? "in" : "out";
        int i = slot < inputs ? slot : slot - inputs;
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
        return side == Direction.DOWN ? out : in;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction dir) {
        return insertable && slot < inputs;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction dir) {
        return slot >= inputs;
    }

    // ---------------- Container ----------------

    @Override
    public int getContainerSize() {
        return inputs + out.length;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) {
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
        for (int i = 0; i < getContainerSize(); i++) {
            put(i, ItemStack.EMPTY);
        }
    }
}
