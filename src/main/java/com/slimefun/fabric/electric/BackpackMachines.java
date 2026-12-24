package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.item.Backpacks;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/**
 * FluffyMachines BackpackLoader / BackpackUnloader (upstream 40c281f). Each tick
 * returns true, costing energy, only when a stack moves into or out of a backpack.
 */
final class BackpackMachines {

    private static final int LOADER_INPUTS = 14;
    private static final int UNLOADER_OUTPUTS = 14;

    private BackpackMachines() {}

    static boolean load(SlimefunStorage storage, MinecraftServer server, CompoundTag state) {
        ItemStack bag = read(state, "backpack", 0);
        if (bag.isEmpty()) {
            for (int i = 0; i < LOADER_INPUTS; i++) {
                ItemStack stack = read(state, "in", i);
                if (size(stack) == null) {
                    continue;
                }
                if (Backpacks.boundId(stack) != null) {
                    write(storage, state, "backpack", 0, stack);
                    write(storage, state, "in", i, ItemStack.EMPTY);
                } else if (read(state, "out", 0).isEmpty()) {
                    write(storage, state, "out", 0, stack);
                    write(storage, state, "in", i, ItemStack.EMPTY);
                }
                return false;
            }
        }

        for (int i = 0; i < LOADER_INPUTS; i++) {
            ItemStack stack = read(state, "in", i);
            if (stack.isEmpty() || size(stack) != null || stack.is(ItemTags.SHULKER_BOXES)) {
                continue;
            }
            Integer size = size(bag);
            UUID id = Backpacks.boundId(bag);
            if (size == null || id == null || Backpacks.isOpen(server, id)) {
                return false;
            }
            SimpleContainer contents = Backpacks.load(server, id, size);
            for (int slot = 0; slot < size; slot++) {
                if (contents.getItem(slot).isEmpty()) {
                    contents.setItem(slot, stack);
                    storage.writeBackpack(id, contents);
                    write(storage, state, "in", i, ItemStack.EMPTY);
                    return true;
                }
            }
            if (read(state, "out", 0).isEmpty()) {
                write(storage, state, "out", 0, bag);
                write(storage, state, "backpack", 0, ItemStack.EMPTY);
            }
            return false;
        }
        return false;
    }

    static boolean unload(SlimefunStorage storage, MinecraftServer server, CompoundTag state) {
        boolean room = false;
        for (int i = 0; i < UNLOADER_OUTPUTS && !room; i++) {
            room = read(state, "out", i).isEmpty();
        }
        ItemStack bag = read(state, "in", 0);
        if (!room || bag.isEmpty()) {
            return false;
        }
        Integer size = size(bag);
        UUID id = size == null ? null : Backpacks.boundId(bag);
        if (id != null) {
            if (Backpacks.isOpen(server, id)) {
                return false;
            }
            SimpleContainer contents = Backpacks.load(server, id, size);
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = contents.getItem(slot);
                if (!stack.isEmpty()) {
                    contents.setItem(slot, ItemStack.EMPTY);
                    storage.writeBackpack(id, contents);
                    push(storage, state, stack);
                    return true;
                }
            }
        }
        // empty, never-opened or not a backpack at all
        write(storage, state, "in", 0, ItemStack.EMPTY);
        push(storage, state, bag);
        return false;
    }

    private static Integer size(ItemStack stack) {
        return stack.isEmpty() ? null : Backpacks.sizeOf(SlimefunItems.idOf(stack));
    }

    private static ItemStack read(CompoundTag state, String list, int slot) {
        ListTag items = state.getListOrEmpty(list);
        return slot < items.size() ? Electric.decodeStack(items.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void write(SlimefunStorage storage, CompoundTag state, String list, int slot,
            ItemStack stack) {
        ListTag items = state.getListOrEmpty(list);
        Electric.writeSlot(items, slot, stack);
        state.put(list, items);
        storage.touchMachines();
    }

    private static void push(SlimefunStorage storage, CompoundTag state, ItemStack stack) {
        Electric.insertIntoMachineList(state, "out", stack, UNLOADER_OUTPUTS);
        storage.touchMachines();
    }
}
