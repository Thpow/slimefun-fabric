package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Vanilla-client chest menus matching Supreme's MobTech machine layouts.
 *
 */
public final class SupremeMobTechMenu extends AbstractContainerMenu {

    public enum Kind {
        MOB_COLLECTOR,
        TECH_ROBOTIC,
        TECH_GENERATOR
    }

    // Upstream InventoryRecipe.INVERT_LARGE_*: MobTechCollector has one
    // capsule input and thirty-six output positions, not the non-inverted
    // large-input layout used by other Supreme machines.
    private static final int[] COLLECTOR_INPUT = {10};
    private static final int LEGACY_INPUT = 11;
    private static final int[] COLLECTOR_OUTPUT = {
            3, 4, 5, 6, 7, 8,
            12, 13, 14, 15, 16, 17,
            21, 22, 23, 24, 25, 26,
            30, 31, 32, 33, 34, 35,
            39, 40, 41, 42, 43, 44,
            48, 49, 50, 51, 52, 53};
    private static final int COLLECTOR_PROGRESS = 37;
    private static final int[] COLLECTOR_BLUE_BORDER = {0, 1, 2, 9, 11, 18, 19, 20};
    private static final int[] COLLECTOR_GRAY_BORDER = {27, 28, 29, 36, 38, 45, 46, 47};

    // Upstream InventoryRecipe.TECH_ROBOTIC_*.
    private static final int[] ROBOTIC_INPUT = {10};
    private static final int[] ROBOTIC_OUTPUT = {43};
    private static final int[] ROBOTIC_PROGRESS = {22, 31, 40};
    private static final int[] ROBOTIC_BLUE_BORDER = {0, 1, 2, 9, 11, 18, 19, 20};
    private static final int[] ROBOTIC_ORANGE_BORDER = {33, 34, 35, 42, 44, 51, 52, 53};

    // Upstream InventoryRecipe.TECH_GENERATOR_*.
    private static final int[] GENERATOR_INPUT = {10, 13, 14, 15, 16};
    private static final int[] GENERATOR_OUTPUT = {40, 41, 42, 43, 44, 49, 50, 51, 52, 53};
    private static final int GENERATOR_PROGRESS = 37;
    private static final int[] GENERATOR_BLUE_BORDER = {
            0, 1, 2, 3, 4, 5, 6, 7, 8,
            9, 11, 12, 17,
            18, 19, 20, 21, 22, 23, 24, 25, 26};
    private static final int[] GENERATOR_ORANGE_BORDER = {30, 31, 32, 33, 34, 35, 39, 48};

    private final Kind kind;
    private final Container machineInv;

    private SupremeMobTechMenu(int syncId, Inventory playerInv, StateContainer machineInv, Kind kind) {
        super(MenuType.GENERIC_9x6, syncId);
        this.kind = kind;
        this.machineInv = machineInv;
        for (int i = 0; i < 54; i++) {
            // Vanilla ChestMenu geometry. These coordinates are part of the
            // client-visible layout; leaving them at zero collapses every slot
            // into the GUI corner even though the backing slot indices are right.
            int x = 8 + (i % 9) * 18;
            int y = 18 + (i / 9) * 18;
            if (isLegacyInput(kind, i)) {
                addSlot(new OutputSlot(machineInv, i, x, y) {
                    @Override
                    public boolean mayPickup(Player player) {
                        return !machineInv.legacyInput().isEmpty();
                    }
                });
            } else if (isDecorative(kind, i)) {
                addSlot(new DecoSlot(machineInv, i, x, y));
            } else if (isOutput(kind, i)) {
                addSlot(new OutputSlot(machineInv, i, x, y));
            } else {
                addSlot(new Slot(machineInv, i, x, y));
            }
        }
        // ChestMenu: player rows begin 13 px below the six machine rows.
        addStandardInventorySlots(playerInv, 8, 139);
    }

    private static boolean contains(int[] slots, int slot) {
        for (int candidate : slots) {
            if (candidate == slot) {
                return true;
            }
        }
        return false;
    }

    private static int[] inputSlots(Kind kind) {
        return switch (kind) {
            case MOB_COLLECTOR -> COLLECTOR_INPUT;
            case TECH_ROBOTIC -> ROBOTIC_INPUT;
            case TECH_GENERATOR -> GENERATOR_INPUT;
        };
    }

    private static int[] outputSlots(Kind kind) {
        return switch (kind) {
            case MOB_COLLECTOR -> COLLECTOR_OUTPUT;
            case TECH_ROBOTIC -> ROBOTIC_OUTPUT;
            case TECH_GENERATOR -> GENERATOR_OUTPUT;
        };
    }

    public static int inputCount(Kind kind) {
        return inputSlots(kind).length;
    }

    public static int outputCount(Kind kind) {
        return outputSlots(kind).length;
    }

    private static boolean isOutput(Kind kind, int slot) {
        return contains(outputSlots(kind), slot);
    }

    private static boolean isProgress(Kind kind, int slot) {
        return switch (kind) {
            case MOB_COLLECTOR -> slot == COLLECTOR_PROGRESS;
            case TECH_ROBOTIC -> contains(ROBOTIC_PROGRESS, slot);
            case TECH_GENERATOR -> slot == GENERATOR_PROGRESS;
        };
    }

    private static boolean isDecorative(Kind kind, int slot) {
        return !contains(inputSlots(kind), slot) && !isOutput(kind, slot);
    }

    private static boolean isLegacyInput(Kind kind, int slot) {
        return kind != Kind.TECH_GENERATOR && slot == LEGACY_INPUT;
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    private static class OutputSlot extends Slot {
        OutputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 54) {
            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            var container = (StateContainer) machineInv;
            ItemStack remainder = insertInput(container.state(), kind, stack);
            if (remainder.getCount() == stack.getCount()) {
                return ItemStack.EMPTY;
            }
            container.setChanged();
            slot.setByPlayer(remainder);
            return copy;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return copy;
    }

    public static ItemStack insertInput(CompoundTag state, Kind kind, ItemStack stack) {
        if (kind != Kind.TECH_GENERATOR) {
            return Electric.insertIntoMachine(state, stack, inputCount(kind));
        }
        boolean catalyst = isCard(stack);
        int start = catalyst ? 0 : 1;
        int end = catalyst ? 1 : inputCount(kind);
        ItemStack remaining = stack.copy();
        for (int i = start; i < end && !remaining.isEmpty(); i++) {
            ItemStack current = SupremeMobTechCards.input(state, i);
            if (current.isEmpty()) {
                int count = Math.min(remaining.getMaxStackSize(), remaining.getCount());
                SupremeMobTechCards.input(state, i, remaining.split(count));
            } else if (ItemStack.isSameItemSameComponents(current, remaining)) {
                int count = Math.min(current.getMaxStackSize() - current.getCount(), remaining.getCount());
                if (count > 0) {
                    current.grow(count);
                    remaining.shrink(count);
                    SupremeMobTechCards.input(state, i, current);
                }
            }
        }
        return remaining;
    }

    private static boolean isCard(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && !SupremeMobTechCards.outputForCard(id, 1).isEmpty();
    }

    @Override
    public boolean stillValid(Player player) {
        return machineInv.stillValid(player);
    }

    /** Opens the correct Supreme layout for a tracked machine position. */
    public static void open(Player player, String posKey, String title, Kind kind) {
        StateContainer container = new StateContainer(posKey, player, kind);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new SupremeMobTechMenu(syncId, inv, container, kind),
                Component.literal(title)));
    }


    /** Integration convenience: open the correct layout for a machine id, or false if not Supreme MobTech. */
    public static boolean openForMachine(Player player, String posKey, String machineId, String title) {
        Kind kind = kindOf(machineId);
        if (kind == null) {
            return false;
        }
        open(player, posKey, title, kind);
        return true;
    }

    /** Convenience integration helper selecting the layout from a Supreme machine id. */
    public static Kind kindOf(String machineId) {
        if (SupremeMobTechCards.TECH_GENERATOR.equals(machineId)) {
            return Kind.TECH_GENERATOR;
        }
        if (SupremeMobTechCards.TECH_ROBOTIC_I.equals(machineId)
                || SupremeMobTechCards.TECH_ROBOTIC_II.equals(machineId)
                || SupremeMobTechCards.TECH_ROBOTIC_III.equals(machineId)) {
            return Kind.TECH_ROBOTIC;
        }
        if (SupremeMobTechCards.COLLECTOR_I.equals(machineId)
                || SupremeMobTechCards.COLLECTOR_II.equals(machineId)
                || SupremeMobTechCards.COLLECTOR_III.equals(machineId)) {
            return Kind.MOB_COLLECTOR;
        }
        return null;
    }

    /** Container view mapping exact GUI positions to logical machine-state slots. */
    private static final class StateContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final Kind kind;

        StateContainer(String key, Player player, Kind kind) {
            this.key = key;
            this.kind = kind;
            this.storage = SlimefunStorage.get(player.level().getServer());
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private String section(int slot) {
            if (isLegacyInput(kind, slot)) {
                return "in:1";
            }
            int[] inputs = inputSlots(kind);
            for (int i = 0; i < inputs.length; i++) {
                if (inputs[i] == slot) {
                    return "in:" + i;
                }
            }
            int[] outputs = outputSlots(kind);
            for (int i = 0; i < outputs.length; i++) {
                if (outputs[i] == slot) {
                    return "out:" + i;
                }
            }
            return null;
        }

        private ListTag list(String section) {
            return state().getListOrEmpty(section.substring(0, section.indexOf(':')));
        }

        @Override
        public int getContainerSize() {
            return 54;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int slot) {
            if (isLegacyInput(kind, slot)) {
                ItemStack legacy = legacyInput();
                return legacy.isEmpty() ? borderItem(slot) : legacy;
            }
            if (isProgress(kind, slot)) {
                return progressIcon(state());
            }
            String section = section(slot);
            if (section == null) {
                return borderItem(slot);
            }
            int index = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            return index < inv.size() ? Electric.decodeStack(inv.getCompoundOrEmpty(index)) : ItemStack.EMPTY;
        }

        private ItemStack legacyInput() {
            return SupremeMobTechCards.input(state(), 1);
        }

        private ItemStack borderItem(int slot) {
            Item pane;
            if (kind == Kind.TECH_GENERATOR) {
                pane = contains(GENERATOR_BLUE_BORDER, slot) ? Items.STAINED_GLASS_PANE.blue()
                        : contains(GENERATOR_ORANGE_BORDER, slot) ? Items.STAINED_GLASS_PANE.orange()
                        : Items.STAINED_GLASS_PANE.gray();
            } else if (kind == Kind.TECH_ROBOTIC) {
                pane = contains(ROBOTIC_BLUE_BORDER, slot) ? Items.STAINED_GLASS_PANE.blue()
                        : contains(ROBOTIC_ORANGE_BORDER, slot) ? Items.STAINED_GLASS_PANE.orange()
                        : Items.STAINED_GLASS_PANE.gray();
            } else {
                pane = contains(COLLECTOR_BLUE_BORDER, slot) ? Items.STAINED_GLASS_PANE.blue()
                        : contains(COLLECTOR_GRAY_BORDER, slot) ? Items.STAINED_GLASS_PANE.gray()
                        : Items.STAINED_GLASS_PANE.orange();
            }
            return new ItemStack(pane);
        }

        private static ItemStack progressIcon(CompoundTag state) {
            int progress = state.getIntOr("progress", 0);
            if (progress <= 0) {
                return new ItemStack(Items.STAINED_GLASS_PANE.black());
            }
            int max = state.getIntOr("progress_max", 0);
            int pct = max <= 0 ? 0 : Math.min(100, progress * 100 / max);
            Item icon = pct < 25 ? Items.STAINED_GLASS_PANE.lightGray()
                    : pct < 50 ? Items.STAINED_GLASS_PANE.yellow()
                    : pct < 75 ? Items.STAINED_GLASS_PANE.orange()
                    : Items.STAINED_GLASS_PANE.lime();
            ItemStack stack = new ItemStack(icon);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal(max <= 0 ? "Working..." : "Working... " + pct + "%"));
            return stack;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = isLegacyInput(kind, slot) ? legacyInput() : getItem(slot);
            if (current.isEmpty() || section(slot) == null) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = isLegacyInput(kind, slot) ? legacyInput() : getItem(slot);
            if (section(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String section = section(slot);
            if (section == null) {
                return;
            }
            int index = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            while (inv.size() <= index) {
                inv.add(new CompoundTag());
            }
            inv.set(index, Electric.encodeStack(stack));
            String sectionKey = section.substring(0, section.indexOf(':'));
            state().put(sectionKey, inv);
            storage.touchMachines();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player player) {
            BlockPos pos = Electric.blockPos(key);
            return key.startsWith(player.level().dimension().identifier() + ";")
                    && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64
                    && kindOf(SlimefunBlocks.idAt(player.level(), pos)) == kind;
        }

        @Override
        public void clearContent() {}
    }
}
