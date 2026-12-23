package com.slimefun.fabric.cargo;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Cargo node GUI (AbstractFilterNode port): a 54-slot chest with a 3x3 item
 * filter grid (19-21/28-30/37-39), whitelist/blacklist wool (15), filter-lore
 * toggle (25), channel selector (41/42/43) and, for input nodes, round-robin
 * and smart-fill toggles (23/24). Configuration persists in machine state.
 */
public final class CargoNodeMenu extends AbstractContainerMenu {

    private static final int[] FILTER_SLOTS = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final int FILTER_TYPE_SLOT = 15;
    private static final int FILTER_LORE_SLOT = 25;
    private static final int ROUND_ROBIN_SLOT = 23;
    private static final int SMART_FILL_SLOT = 24;
    private static final int CHANNEL_DOWN = 41;
    private static final int CHANNEL_DISPLAY = 42;
    private static final int CHANNEL_UP = 43;

    private final NodeContainer nc;

    private CargoNodeMenu(int syncId, Inventory playerInv, NodeContainer nc) {
        super(MenuType.GENERIC_9x6, syncId);
        this.nc = nc;
        for (int i = 0; i < 54; i++) {
            boolean filter = false;
            for (int f : FILTER_SLOTS) {
                if (f == i) filter = true;
            }
            addSlot(filter ? new Slot(nc, i, 0, 0) : new DecoSlot(nc, i, 0, 0));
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

    /** Control-slot clicks toggle node config; filter slots behave normally. */
    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        CompoundTag state = nc.state();
        switch (slotId) {
            case FILTER_TYPE_SLOT -> {
                String cur = state.getStringOr("filter_type", "whitelist");
                state.putString("filter_type", "whitelist".equals(cur) ? "blacklist" : "whitelist");
                nc.dirty();
                refresh(player);
                return;
            }
            case FILTER_LORE_SLOT -> {
                state.putBoolean("filter_lore", !state.getBooleanOr("filter_lore", true));
                nc.dirty();
                refresh(player);
                return;
            }
            case ROUND_ROBIN_SLOT -> {
                if (nc.isInput) {
                    state.putBoolean("round_robin", !state.getBooleanOr("round_robin", false));
                    nc.dirty();
                    refresh(player);
                }
                return;
            }
            case SMART_FILL_SLOT -> {
                if (nc.isInput) {
                    state.putBoolean("smart_fill", !state.getBooleanOr("smart_fill", false));
                    nc.dirty();
                    refresh(player);
                }
                return;
            }
            case CHANNEL_DOWN -> {
                int ch = (state.getIntOr("channel", 0) + 15) % 16;
                state.putInt("channel", ch);
                nc.dirty();
                refresh(player);
                return;
            }
            case CHANNEL_UP -> {
                int ch = (state.getIntOr("channel", 0) + 1) % 16;
                state.putInt("channel", ch);
                nc.dirty();
                refresh(player);
                return;
            }
            default -> {
            }
        }
        if (slotId >= 0 && slotId < 54) {
            for (int f : FILTER_SLOTS) {
                if (f == slotId) {
                    super.clicked(slotId, button, type, player);
                    return;
                }
            }
            // Decorative slot: swallow the click and resync so the client's
            // predicted pickup doesn't leave a ghost item on the cursor.
            this.sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    private void refresh(Player player) {
        nc.rebuildDisplays();
        this.broadcastChanges();
        this.sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // shift-click does nothing on a config screen
    }

    @Override
    public boolean stillValid(Player player) {
        return com.slimefun.fabric.MenuDistance.stillValid(nc.key, player);
    }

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

    public static void open(Player player, String nodeKey, String sfId) {
        String title = switch (sfId) {
            case "CARGO_NODE_INPUT" -> "Cargo Node - Input";
            case "CARGO_NODE_OUTPUT_ADVANCED" -> "Cargo Node - Output (Advanced)";
            default -> "Cargo Node - Output";
        };
        boolean isInput = "CARGO_NODE_INPUT".equals(sfId);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new CargoNodeMenu(syncId, inv,
                        new NodeContainer(nodeKey, player, isInput)),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "industrial")));
    }

    // ----------------------------------------------------------------

    private static final class NodeContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final boolean isInput;
        private final SimpleContainer displays = new SimpleContainer(54);

        NodeContainer(String key, Player player, boolean isInput) {
            this.key = key;
            this.isInput = isInput;
            this.storage = SlimefunStorage.get(player.level().getServer());
            rebuildDisplays();
        }

        CompoundTag state() {
            return storage.machineState("cargo:" + key);
        }

        void dirty() {
            storage.touchMachines();
        }

        private static ItemStack named(ItemStack s, String name, String... lore) {
            s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
            if (lore.length > 0) {
                java.util.List<Component> lines = new java.util.ArrayList<>();
                for (String l : lore) {
                    lines.add(Component.literal(l));
                }
                s.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(lines));
            }
            return s;
        }

        void rebuildDisplays() {
            CompoundTag st = state();
            if (!st.contains("filter_type")) {
                st.putString("filter_type", "whitelist");
                dirty();
            }
            for (int i = 0; i < 54; i++) {
                displays.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
            }
            displays.setItem(2, named(new ItemStack(Items.CHEST), "Filter", "Place up to 9 items to filter"));
            boolean whitelist = "whitelist".equals(st.getStringOr("filter_type", "whitelist"));
            displays.setItem(FILTER_TYPE_SLOT, named(
                    new ItemStack(whitelist ? Items.WOOL.white() : Items.WOOL.black()),
                    whitelist ? "Mode: Whitelist" : "Mode: Blacklist", "> Click to toggle"));
            boolean lore = st.getBooleanOr("filter_lore", true);
            displays.setItem(FILTER_LORE_SLOT, named(
                    new ItemStack(lore ? Items.MAP : Items.PAPER),
                    "Include Lore: " + (lore ? "On" : "Off"), "> Click to toggle"));
            if (isInput) {
                boolean rr = st.getBooleanOr("round_robin", false);
                displays.setItem(ROUND_ROBIN_SLOT, named(
                        new ItemStack(rr ? Items.DYE.lime() : Items.DYE.gray()),
                        "Round-Robin: " + (rr ? "On" : "Off"), "> Click to toggle"));
                boolean sf = st.getBooleanOr("smart_fill", false);
                displays.setItem(SMART_FILL_SLOT, named(
                        new ItemStack(sf ? Items.DYE.lime() : Items.DYE.gray()),
                        "Smart-Fill: " + (sf ? "On" : "Off"), "> Click to toggle"));
            }
            int ch = st.getIntOr("channel", 0);
            displays.setItem(CHANNEL_DOWN, named(new ItemStack(Items.ARROW), "< Previous channel"));
            ItemStack disp = new ItemStack(Items.PAPER);
            disp.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal("Channel: " + ch));
            displays.setItem(CHANNEL_DISPLAY, disp);
            displays.setItem(CHANNEL_UP, named(new ItemStack(Items.ARROW), "> Next channel"));
            for (int f : FILTER_SLOTS) {
                displays.setItem(f, ItemStack.EMPTY);
            }
        }

        private int filterIndex(int slot) {
            for (int i = 0; i < FILTER_SLOTS.length; i++) {
                if (FILTER_SLOTS[i] == slot) return i;
            }
            return -1;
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
            int idx = filterIndex(slot);
            if (idx < 0) {
                return displays.getItem(slot);
            }
            ListTag filter = state().getListOrEmpty("filter");
            return idx < filter.size()
                    ? Electric.decodeStack(filter.getCompoundOrEmpty(idx))
                    : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            int idx = filterIndex(slot);
            if (idx < 0) {
                return ItemStack.EMPTY;
            }
            ListTag filter = state().getListOrEmpty("filter");
            if (idx >= filter.size()) {
                return ItemStack.EMPTY;
            }
            ItemStack cur = Electric.decodeStack(filter.getCompoundOrEmpty(idx));
            ItemStack taken = cur.split(amount);
            filter.set(idx, Electric.encodeStack(cur.isEmpty() ? ItemStack.EMPTY : cur));
            dirty();
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            int idx = filterIndex(slot);
            if (idx < 0) {
                return ItemStack.EMPTY;
            }
            ListTag filter = state().getListOrEmpty("filter");
            if (idx >= filter.size()) {
                return ItemStack.EMPTY;
            }
            ItemStack cur = Electric.decodeStack(filter.getCompoundOrEmpty(idx));
            filter.set(idx, Electric.encodeStack(ItemStack.EMPTY));
            dirty();
            return cur;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            int idx = filterIndex(slot);
            if (idx < 0) {
                return;
            }
            ListTag filter = state().getListOrEmpty("filter");
            while (filter.size() <= idx) {
                filter.add(Electric.encodeStack(ItemStack.EMPTY));
            }
            // filter stores a single reference copy (count 1)
            ItemStack ref = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            filter.set(idx, Electric.encodeStack(ref));
            state().put("filter", filter);
            dirty();
        }

        @Override
        public void setChanged() {
            dirty();
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }

        @Override
        public void clearContent() {}
    }
}
