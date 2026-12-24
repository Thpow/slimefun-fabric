package com.slimefun.fabric.electric;

import com.slimefun.fabric.FluffyMachinesMechanics;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.SupremeMobTechCards;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Hopper-facing view of a machine's state-backed inventory. Slots 0-1 map to
 * the "in" list, 2-7 to "out" by default.
 * Inserts go to input slots, extracts come from output slots —
 * SF4's getSlotsAccessedByItemTransport for standard machines.
 */
public final class MachineContainer implements WorldlyContainer {

    private static final int[] IN = {0, 1};
    private static final int[] OUT = {2, 3, 4, 5, 6, 7};
    private static final int[] BARREL_OUT = {2, 3};
    private static final int[] TECH_GENERATOR_IN = {0, 1, 2, 3, 4};
    private static final int[] TECH_GENERATOR_OUT = {5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
    private static final int[] TECH_ROBOTIC_IN = {0};
    private static final int[] TECH_ROBOTIC_OUT = {1};
    private static final int[] ELECTRIC_CRAFTER_IN = {0, 1, 2, 3, 4, 5};
    private static final int[] ELECTRIC_CRAFTER_OUT = {6, 7, 8, 9, 10, 11};

    private final SlimefunStorage st;
    private final String key;
    private final boolean insertable;
    private final boolean techGenerator;
    private final int[] inputs;
    private final int[] outputs;
    private boolean deferRemovals;

    public MachineContainer(SlimefunStorage st, String key) {
        this(st, key, true);
    }

    public MachineContainer(SlimefunStorage st, String key, boolean insertable) {
        this.st = st;
        this.key = key;
        this.insertable = insertable;
        String id = st.blockMap().get(key);
        String cls = Electric.classOf(id);
        techGenerator = "TechGenerator".equals(cls);
        if (FluffyMachinesMechanics.isBarrel(id)) {
            inputs = IN;
            outputs = BARREL_OUT;
            return;
        }
        if ("BACKPACK_LOADER".equals(id) || "BACKPACK_UNLOADER".equals(id)
                || FluffyElectric.owns(id) || "ADVANCED_CHARGING_BENCH".equals(id)) {
            int inputCount = MachineMenu.inputSlotsFor(id);
            inputs = java.util.stream.IntStream.range(0, inputCount).toArray();
            outputs = java.util.stream.IntStream.range(inputCount,
                    inputCount + MachineMenu.outputSlotsFor(id)).toArray();
            return;
        }
        inputs = switch (cls) {
            case "TechGenerator" -> TECH_GENERATOR_IN;
            case "TechRobotic" -> TECH_ROBOTIC_IN;
            case "SupremeElectricCrafter" -> ELECTRIC_CRAFTER_IN;
            default -> IN;
        };
        outputs = switch (cls) {
            case "TechGenerator" -> TECH_GENERATOR_OUT;
            case "TechRobotic" -> TECH_ROBOTIC_OUT;
            case "SupremeElectricCrafter" -> ELECTRIC_CRAFTER_OUT;
            default -> OUT;
        };
    }

    // broadcastChanges queries every slot of every open menu every tick; NBT-decoding
    // per query was the menu CPU spiral (jstack-verified in gametest runs). machine
    // ticks write fresh CompoundTag instances into the list, so reference identity of
    // the backing tag is a correct invalidation key.
    private final java.util.Map<Integer, CompoundTag> slotTags = new java.util.HashMap<>();
    private final java.util.Map<Integer, ItemStack> slotStacks = new java.util.HashMap<>();

    private ItemStack at(int slot) {
        CompoundTag state = st.machineState(key);
        String list = slot < inputs.length ? "in" : "out";
        int i = slot < inputs.length ? slot : slot - inputs.length;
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
        String list = slot < inputs.length ? "in" : "out";
        int i = slot < inputs.length ? slot : slot - inputs.length;
        ListTag inv = state.getListOrEmpty(list);
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(stack));
        state.put(list, inv);
        st.touchMachines();
    }

    /**
     * View for a hopper pulling from the machine: a removal is saved by setChanged, because a
     * hopper that cannot take the item restores the count on the stack it got from getItem.
     */
    public static MachineContainer forHopperSource(SlimefunStorage st, String key) {
        MachineContainer container = new MachineContainer(st, key, false);
        container.deferRemovals = true;
        return container;
    }

    // ---------------- WorldlyContainer ----------------

    @Override
    public int[] getSlotsForFace(Direction side) {
        // hoppers below pull products; everything else feeds inputs
        return side == Direction.DOWN ? outputs : inputs;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction dir) {
        if (!insertable || slot >= inputs.length) {
            return false;
        }
        String id = st.blockMap().get(key);
        int[] route = FluffyElectric.inputRoute(id, st.machineState(key), stack);
        return (route == null || java.util.Arrays.stream(route).anyMatch(i -> i == slot))
                && (!techGenerator || SupremeMobTechCards.canInsertGeneratorInput(slot, stack));
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction dir) {
        return slot >= inputs.length;
    }

    // ---------------- Container ----------------

    @Override
    public int getContainerSize() {
        return inputs.length + outputs.length;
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
        if (deferRemovals) {
            return at(slot).split(amount);
        }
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
        // hoppers merge into the stack returned by getItem and only then call setChanged
        for (var cached : slotTags.entrySet()) {
            int slot = cached.getKey();
            ItemStack stack = slotStacks.get(slot);
            String list = slot < inputs.length ? "in" : "out";
            int i = slot < inputs.length ? slot : slot - inputs.length;
            if (st.machineState(key).getListOrEmpty(list).getCompoundOrEmpty(i) == cached.getValue()
                    && !ItemStack.matches(Electric.decodeStack(cached.getValue()), stack)) {
                put(slot, stack);
            }
        }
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
