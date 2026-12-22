package com.slimefun.fabric.electric;

import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The chest-style machine GUI vanilla clients see when right-clicking a
 * Slimefun machine: border glass panes, two input slots (19/20), a progress
 * indicator (22), six output slots (24/25/33/34/42/43) and a coolant slot
 * (30, reactors). Backed by {@link SlimefunStorage} machine state.
 */
public final class MachineMenu extends AbstractContainerMenu {

    private static final int[] INPUT_SLOTS = {19, 20};
    private static final int[] OUTPUT_SLOTS = {24, 25, 33, 34, 42, 43};
    private static final Layout DEFAULT_LAYOUT = new Layout(INPUT_SLOTS, OUTPUT_SLOTS);
    private static final Layout DISSOLVER_LAYOUT = new Layout(
            new int[] {2, 3, 4, 5, 6},
            new int[] {38, 39, 40, 41, 42, 47, 48, 49, 50, 51});
    private static final Layout COMBINER_LAYOUT = new Layout(
            new int[] {10, 11, 12, 19, 20, 21}, new int[] {25});
    private static final Layout CYCLOTRON_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {24, 25});
    private static final Layout RTG_LAYOUT = new Layout(
            new int[] {19, 20}, new int[] {15, 16, 17, 24, 25, 26, 33, 34, 35});
    private static final int PROGRESS_SLOT = 22;

    private record Layout(int[] inputs, int[] outputs) {}

    private static Layout layoutFor(String id) {
        if ("CHEMICAL_DISSOLVER".equals(id)) return DISSOLVER_LAYOUT;
        if ("CHEMICAL_COMBINER".equals(id)) return COMBINER_LAYOUT;
        if ("CYCLOTRON".equals(id)) return CYCLOTRON_LAYOUT;
        if ("RTG_1".equals(id) || "RTG_2".equals(id)) return RTG_LAYOUT;
        return DEFAULT_LAYOUT;
    }
    private static final int COOLANT_SLOT = 30;

    /** Optional click handler for decorative "button" slots (android UI). */
    public interface ButtonHandler {
        boolean onButton(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                net.minecraft.server.level.ServerPlayer player, String posKey);
    }

    private final ButtonHandler buttons;
    private final String posKey;
    private final Layout layout;

    private MachineMenu(int syncId, Inventory playerInv, Container machineInv) {
        this(syncId, playerInv, machineInv, null, null);
    }

    private MachineMenu(int syncId, Inventory playerInv, Container machineInv,
            String posKey, ButtonHandler buttons) {
        super(MenuType.GENERIC_9x6, syncId);
        this.posKey = posKey;
        this.buttons = buttons;
        this.layout = machineInv instanceof MachineContainer machine ? machine.layout : DEFAULT_LAYOUT;
        for (int i = 0; i < 54; i++) {
            if (isBorder(i, this.layout) || i == PROGRESS_SLOT) {
                addSlot(new DecoSlot(machineInv, i, 0, 0));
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

    private static boolean isBorder(int slot, Layout layout) {
        int col = slot % 9;
        for (int i : layout.inputs()) if (i == slot) return false;
        for (int i : layout.outputs()) if (i == slot) return false;
        if (slot == COOLANT_SLOT) return false;
        return slot < 9 || slot >= 45 || col == 0 || col == 8;
    }

    /** A slot the player cannot interact with (borders and progress display). */
    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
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

    @Override
    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
            Player player) {
        if (buttons != null && slotId >= 0 && slotId < 54
                && player instanceof net.minecraft.server.level.ServerPlayer sp
                && buttons.onButton(slotId, button, type, sp, posKey)) {
            // Handled button: swallow + resync so no ghost item stays carried.
            this.sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, type, player);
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
            boolean moved = false;
            for (int input : layout.inputs()) {
                if (moveItemStackTo(stack, input, input + 1, false)) {
                    moved = true;
                    break;
                }
            }
            if (!moved) {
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

    /** Open the machine UI for a tracked block position. */
    public static void open(Player player, String posKey, String title) {
        open(player, posKey, title, null, null);
    }

    /**
     * Open the machine UI with extra decorative icons and a click handler for
     * them (used by the programmable android UI).
     */
    public static void open(Player player, String posKey, String title,
            java.util.Map<Integer, ItemStack> icons, ButtonHandler buttons) {
        MachineContainer container = new MachineContainer(posKey, player);
        if (icons != null) {
            for (var e : icons.entrySet()) {
                container.setItem(e.getKey(), e.getValue());
            }
        }
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new MachineMenu(syncId, inv, container, posKey, buttons),
                Component.literal(title)));
    }

    // ----------------------------------------------------------------

    /** Container view over the stored machine state. */
    private static final class MachineContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final Player player;
        private final Layout layout;
        private final SimpleContainer border = new SimpleContainer(1);

        MachineContainer(String key, Player player) {
            this.key = key;
            this.player = player;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.layout = layoutFor(this.storage.blockMap().get(key));
            border.setItem(0, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private String section(int slot) {
            for (int i = 0; i < layout.inputs().length; i++) if (layout.inputs()[i] == slot) return "in:" + i;
            for (int i = 0; i < layout.outputs().length; i++) if (layout.outputs()[i] == slot) return "out:" + i;
            if (slot == COOLANT_SLOT) return "cool:0";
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
            if (slot == PROGRESS_SLOT) {
                int progress = state().getIntOr("progress", 0);
                if (progress <= 0) {
                    return new ItemStack(Items.STAINED_GLASS_PANE.black());
                }
                // Fill animation: pane color warms as progress accumulates,
                // capped at lime while working.
                int max = state().getIntOr("progress_max", 0);
                if (max <= 0) {
                    ItemStack clock = new ItemStack(Items.CLOCK);
                    clock.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                            Component.literal("Working... " + progress));
                    return clock;
                }
                int pct = Math.min(100, progress * 100 / max);
                net.minecraft.world.item.Item icon =
                        pct < 25 ? Items.STAINED_GLASS_PANE.lightGray()
                      : pct < 50 ? Items.STAINED_GLASS_PANE.yellow()
                      : pct < 75 ? Items.STAINED_GLASS_PANE.orange()
                                 : Items.STAINED_GLASS_PANE.lime();
                ItemStack arrow = new ItemStack(icon);
                arrow.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal("Working... " + pct + "%"));
                return arrow;
            }
            String section = section(slot);
            if (section == null) {
                return border.getItem(0);
            }
            int idx = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            return idx < inv.size() ? Electric.decodeStack(inv.getCompoundOrEmpty(idx)) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack cur = getItem(slot);
            if (cur.isEmpty() || section(slot) == null) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = cur.split(amount);
            setItem(slot, cur);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack cur = getItem(slot);
            if (section(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return cur;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String section = section(slot);
            if (section == null) {
                return;
            }
            int idx = Integer.parseInt(section.substring(section.indexOf(':') + 1));
            ListTag inv = list(section);
            while (inv.size() <= idx) {
                inv.add(new CompoundTag());
            }
            inv.set(idx, Electric.encodeStack(stack));
            String sectionKey = section.substring(0, section.indexOf(':'));
            state().put(sectionKey, inv);
            storage.touchMachines();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }

        @Override
        public void clearContent() {}
    }
}
