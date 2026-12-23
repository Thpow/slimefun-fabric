package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.item.Backpacks;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * FluffyMachines Backpack Loader/Unloader operation logic. Both are 16 J per
 * operation with a 48 J buffer upstream. The loader binds no new backpacks:
 * an unbound backpack is rejected to output, a valid one is filled with whole
 * non-backpack/non-shulker stacks, and a full backpack is ejected. The
 * unloader rejects non-backpacks, unbound backpacks and empty backpacks;
 * otherwise it moves one whole stored stack out per operation.
 *
 * <p>Port deviation: upstream has bespoke 54-slot layouts with a separate
 * backpack slot. The shared vanilla-client machine GUI provides two input and
 * six output slots, so this port scans those generic input slots instead; the
 * item-transfer rules and energy cost are unchanged. Energy is withdrawn from
 * the adjacent regulated capacitor network only when an operation occurs.
 */
final class FluffyMachinesBackpackMachines {

    private static final int ENERGY = 16;
    private static final int INPUT_SLOTS = 2;
    private static final int OUTPUT_SLOTS = 6;

    private FluffyMachinesBackpackMachines() {}

    static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            String id = entry.getValue();
            boolean loader = "BACKPACK_LOADER".equals(id);
            boolean unloader = "BACKPACK_UNLOADER".equals(id);
            if ((!loader && !unloader) || !Addons.isEnabled("fluffymachines")
                    || SlimefunItems.disabledFor(server, id)
                    || com.slimefun.fabric.SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null || !level.isLoaded(Electric.blockPos(entry.getKey()))) {
                continue;
            }
            List<String> capacitors = FluffyMachinesMechanics.networkCapacitors(blocks, entry.getKey());
            int pool = 0;
            for (String cap : capacitors) {
                pool += storage.charge(cap);
            }
            if (pool < ENERGY) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            boolean worked = loader ? tickLoader(storage, state) : tickUnloader(storage, state);
            if (worked) {
                drain(storage, capacitors, ENERGY);
                storage.touchMachines();
            }
        }
    }

    private static boolean tickLoader(SlimefunStorage storage, CompoundTag state) {
        ListTag in = state.getListOrEmpty("in");
        int backpackSlot = -1;
        int itemSlot = -1;
        int invalidBackpackSlot = -1;
        for (int i = 0; i < INPUT_SLOTS; i++) {
            ItemStack stack = input(in, i);
            if (stack.isEmpty()) {
                continue;
            }
            Integer size = Backpacks.sizeOf(SlimefunItems.idOf(stack));
            if (size != null) {
                if (backpackUuid(stack) == null) {
                    invalidBackpackSlot = i;
                } else {
                    backpackSlot = i;
                }
            } else if (!isShulker(stack) && itemSlot < 0) {
                itemSlot = i;
            }
        }
        if (backpackSlot < 0) {
            if (invalidBackpackSlot >= 0) {
                return moveInputToOutput(state, invalidBackpackSlot);
            }
            return false;
        }

        ItemStack backpack = input(in, backpackSlot);
        Integer size = Backpacks.sizeOf(SlimefunItems.idOf(backpack));
        UUID uuid = backpackUuid(backpack);
        if (size == null || uuid == null) {
            return moveInputToOutput(state, backpackSlot);
        }
        SimpleContainer contents = new SimpleContainer(size);
        ItemStack[] arr = new ItemStack[size];
        storage.readBackpack(uuid, arr, size);
        for (int i = 0; i < size; i++) {
            if (arr[i] != null) {
                contents.setItem(i, arr[i]);
            }
        }
        int empty = firstEmpty(contents);
        if (empty < 0) {
            return moveInputToOutput(state, backpackSlot);
        }
        if (itemSlot < 0) {
            return false;
        }
        ItemStack moving = input(in, itemSlot).copy();
        contents.setItem(empty, moving);
        writeInput(state, itemSlot, ItemStack.EMPTY);
        storage.writeBackpack(uuid, contents);
        return true;
    }

    private static boolean tickUnloader(SlimefunStorage storage, CompoundTag state) {
        ListTag in = state.getListOrEmpty("in");
        int inputSlot = -1;
        ItemStack input = ItemStack.EMPTY;
        for (int i = 0; i < INPUT_SLOTS; i++) {
            input = input(in, i);
            if (!input.isEmpty()) {
                inputSlot = i;
                break;
            }
        }
        if (inputSlot < 0) {
            return false;
        }
        Integer size = Backpacks.sizeOf(SlimefunItems.idOf(input));
        UUID uuid = backpackUuid(input);
        if (size == null || uuid == null) {
            return moveInputToOutput(state, inputSlot);
        }

        SimpleContainer contents = new SimpleContainer(size);
        ItemStack[] arr = new ItemStack[size];
        storage.readBackpack(uuid, arr, size);
        boolean any = false;
        for (int i = 0; i < size; i++) {
            if (arr[i] != null && !arr[i].isEmpty()) {
                contents.setItem(i, arr[i]);
                any = true;
            }
        }
        if (!any) {
            return moveInputToOutput(state, inputSlot);
        }
        for (int i = 0; i < size; i++) {
            ItemStack stack = contents.getItem(i);
            if (!stack.isEmpty()) {
                if (!pushOutput(state, stack.copy())) {
                    return false;
                }
                contents.setItem(i, ItemStack.EMPTY);
                storage.writeBackpack(uuid, contents);
                return true;
            }
        }
        return false;
    }

    private static boolean moveInputToOutput(CompoundTag state, int slot) {
        ItemStack stack = input(state.getListOrEmpty("in"), slot);
        if (stack.isEmpty() || !pushOutput(state, stack.copy())) {
            return false;
        }
        writeInput(state, slot, ItemStack.EMPTY);
        return true;
    }

    private static void drain(SlimefunStorage storage, List<String> capacitors, int amount) {
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                return;
            }
        }
    }

    private static UUID backpackUuid(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        String uuid = data.copyTag().getStringOr("backpack_uuid", "");
        if (uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static boolean isShulker(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(net.minecraft.world.level.block.Block.byItem(stack.getItem()))
                .getPath().endsWith("shulker_box");
    }

    private static int firstEmpty(SimpleContainer container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (container.getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private static ItemStack input(ListTag in, int slot) {
        return slot < in.size() ? Electric.decodeStack(in.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void writeInput(CompoundTag state, int slot, ItemStack stack) {
        ListTag in = state.getListOrEmpty("in");
        while (in.size() <= slot) {
            in.add(Electric.encodeStack(ItemStack.EMPTY));
        }
        in.set(slot, Electric.encodeStack(stack));
        state.put("in", in);
    }

    /** Push a complete stack into the six shared machine output slots. */
    private static boolean pushOutput(CompoundTag state, ItemStack stack) {
        ListTag outTag = state.getListOrEmpty("out");
        ItemStack[] slots = new ItemStack[OUTPUT_SLOTS];
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            slots[i] = i < outTag.size()
                    ? Electric.decodeStack(outTag.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        for (int i = 0; i < OUTPUT_SLOTS && !remaining.isEmpty(); i++) {
            if (!slots[i].isEmpty() && ItemStack.isSameItemSameComponents(slots[i], remaining)
                    && slots[i].getCount() < slots[i].getMaxStackSize()) {
                int move = Math.min(remaining.getCount(), slots[i].getMaxStackSize() - slots[i].getCount());
                slots[i].grow(move);
                remaining.shrink(move);
            }
        }
        for (int i = 0; i < OUTPUT_SLOTS && !remaining.isEmpty(); i++) {
            if (slots[i].isEmpty()) {
                int move = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                slots[i] = remaining.copyWithCount(move);
                remaining.shrink(move);
            }
        }
        if (!remaining.isEmpty()) {
            return false;
        }
        ListTag written = new ListTag();
        for (ItemStack slot : slots) {
            written.add(Electric.encodeStack(slot));
        }
        state.put("out", written);
        return true;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }
}
