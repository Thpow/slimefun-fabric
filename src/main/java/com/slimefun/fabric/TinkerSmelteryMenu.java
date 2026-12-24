package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** Vanilla-client 54-slot chest GUI matching upstream TinkersSmeltery. */
public final class TinkerSmelteryMenu extends AbstractContainerMenu {

    public static final int INPUT_SLOT = 10;
    public static final int CAST_SLOT = 13;
    public static final int OUTPUT_SLOT = 16;
    public static final int LAVA_INFO = 28;
    public static final int METAL_INFO = 30;
    public static final int PURGE_BUTTON = 32;
    public static final int ALLOY_BUTTON = 33;
    public static final int POUR_BUTTON = 34;
    public static final int CAST_STORE_START = 36;
    public static final int CAST_STORE_END = 53;
    private static final int SIZE = 54;

    private final SmelteryContainer container;

    private TinkerSmelteryMenu(int syncId, Inventory playerInv, SmelteryContainer container) {
        super(MenuType.GENERIC_9x6, syncId);
        this.container = container;
        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                if (index == INPUT_SLOT || index == CAST_SLOT
                        || (index >= CAST_STORE_START && index <= CAST_STORE_END)) {
                    addSlot(new InputSlot(container, index, x, y));
                } else if (index == OUTPUT_SLOT) {
                    addSlot(new OutputSlot(container, index, x, y));
                } else {
                    addSlot(new DecoSlot(container, index, x, y));
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 198));
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        switch (slotId) {
            case PURGE_BUTTON -> {
                // Upstream: right click clears the whole tank, left removes the first metal.
                container.purge(button == 1);
                sendAllDataToRemote();
                return;
            }
            case ALLOY_BUTTON -> {
                container.alloy();
                sendAllDataToRemote();
                return;
            }
            case POUR_BUTTON -> {
                container.pour(player);
                sendAllDataToRemote();
                return;
            }
            case METAL_INFO -> {
                container.cycle();
                sendAllDataToRemote();
                return;
            }
            case LAVA_INFO -> {
                return;
            }
            default -> super.clicked(slotId, button, input, player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < SIZE) {
            if (!moveItemStackTo(stack, SIZE, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)
                && !moveItemStackTo(stack, CAST_STORE_START, CAST_STORE_END + 1, false)) {
            return ItemStack.EMPTY;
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
        return com.slimefun.fabric.MenuDistance.stillValid(container.key, player);
    }

    public static void open(Player player, String posKey, String title) {
        SmelteryContainer container = new SmelteryContainer(posKey, player);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new TinkerSmelteryMenu(syncId, inv, container),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "furnace")));
    }

    /** Upstream onBreak: input/output/cast/cast-store drop; tank contents are lost. */
    public static void dropContents(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, String posKey) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(posKey);
        for (String key : slotKeys()) {
            ItemStack stack = Electric.decodeStack(state.getCompoundOrEmpty(key));
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            }
        }
    }

    private static List<String> slotKeys() {
        List<String> keys = new ArrayList<>(List.of("smeltery_input", "smeltery_cast", "smeltery_output"));
        for (int i = CAST_STORE_START; i <= CAST_STORE_END; i++) {
            keys.add("smeltery_store_" + i);
        }
        return keys;
    }

    private static String keyFor(int slot) {
        if (slot == INPUT_SLOT) {
            return "smeltery_input";
        }
        if (slot == CAST_SLOT) {
            return "smeltery_cast";
        }
        if (slot == OUTPUT_SLOT) {
            return "smeltery_output";
        }
        if (slot >= CAST_STORE_START && slot <= CAST_STORE_END) {
            return "smeltery_store_" + slot;
        }
        return null;
    }

    private static class DecoSlot extends Slot {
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

    private static final class OutputSlot extends DecoSlot {
        OutputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return true;
        }
    }

    private static final class InputSlot extends Slot {
        InputSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return true;
        }
    }

    private static final class SmelteryContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final ItemStack border;

        private static ItemStack chromeDeco(int slot) {
            if (slot == 4) {
                return com.slimefun.fabric.ComputerGui.titleChip("Tinker Smeltery");
            }
            int col = slot % 9;
            boolean edge = slot < 9 || slot >= 45 || col == 0 || col == 8;
            return edge ? com.slimefun.fabric.ComputerGui.bezel()
                    : com.slimefun.fabric.ComputerGui.screen();
        }

        SmelteryContainer(String key, Player player) {
            this.key = key;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.border = named(Items.STAINED_GLASS_PANE.black(), " ");
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        // broadcastChanges queries every slot every tick per open menu; rebuilding the
        // info stacks each time was the dominant menu CPU cost (jstack-verified).
        private int infoFingerprint = Integer.MIN_VALUE;
        private ItemStack cachedLava = ItemStack.EMPTY;
        private ItemStack cachedMetal = ItemStack.EMPTY;
        private ItemStack cachedPurge = ItemStack.EMPTY;

        private int fingerprint() {
            CompoundTag state = state();
            int lava = TinkerSmeltery.lava(state);
            Map<String, Integer> metals = TinkerSmeltery.metals(state);
            int h = lava * 31 + TinkerSmeltery.metalTotal(metals);
            for (var e : metals.entrySet()) {
                h = h * 31 + e.getKey().hashCode() + e.getValue();
            }
            return h;
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.literal(name).setStyle(Style.EMPTY.withItalic(false)));
            return stack;
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name, List<Component> lore) {
            ItemStack stack = named(item, name);
            stack.set(DataComponents.LORE, new ItemLore(lore));
            return stack;
        }

        private static Component text(String text, int rgb) {
            return Component.literal(text).setStyle(
                    Style.EMPTY.withColor(TextColor.fromRgb(rgb)).withItalic(false));
        }

        @Override
        public int getContainerSize() {
            return SIZE;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int slot) {
            String slotKey = keyFor(slot);
            if (slotKey != null) {
                return Electric.decodeStack(state().getCompoundOrEmpty(slotKey));
            }
            if (slot == LAVA_INFO || slot == METAL_INFO || slot == PURGE_BUTTON) {
                int fp = fingerprint();
                if (fp != infoFingerprint) {
                    infoFingerprint = fp;
                    cachedLava = lavaInfo();
                    cachedMetal = metalInfo();
                    cachedPurge = named(Items.LAVA_BUCKET, "Purge Tank",
                            List.of(text("Left click: remove the first metal", 0xaaaaaa),
                                    text("Right click: clear all metals", 0xaaaaaa)));
                }
                return switch (slot) {
                    case LAVA_INFO -> cachedLava;
                    case METAL_INFO -> cachedMetal;
                    default -> cachedPurge;
                };
            }
            return switch (slot) {
                case ALLOY_BUTTON -> named(Items.BLAST_FURNACE, "Mix Alloys");
                case POUR_BUTTON -> named(Items.BUCKET, "Pour Metal");
                default -> chromeDeco(slot);
            };
        }

        private ItemStack lavaInfo() {
            int lava = TinkerSmeltery.lava(state());
            int percent = (int) Math.ceil(lava * 100.0 / TinkerSmeltery.LAVA_MAX);
            return named(Items.LAVA_BUCKET, "Lava Tank: " + percent + "%",
                    List.of(text(lava + " / " + TinkerSmeltery.LAVA_MAX + " mB", 0xaaaaaa)));
        }

        private ItemStack metalInfo() {
            Map<String, Integer> metals = TinkerSmeltery.metals(state());
            int total = TinkerSmeltery.metalTotal(metals);
            int percent = (int) Math.ceil(total * 100.0 / TinkerSmeltery.METALS_MAX);
            List<Component> lore = new ArrayList<>();
            lore.add(text(total + " / " + TinkerSmeltery.METALS_MAX + " mB", 0xaaaaaa));
            for (var entry : metals.entrySet()) {
                lore.add(text(TinkerTools.titleCase(entry.getKey()) + ": " + entry.getValue() + " mB",
                        TinkerMaterials.color(entry.getKey())));
            }
            return named(Items.IRON_INGOT, "Molten Metals: " + percent + "%", lore);
        }

        void purge(boolean rightClick) {
            TinkerSmeltery.purge(storage, key, rightClick);
        }

        void alloy() {
            TinkerSmeltery.alloy(storage, key);
        }

        void cycle() {
            TinkerSmeltery.cycleMetals(storage, key);
        }

        void pour(Player player) {
            String error = TinkerSmeltery.pour(storage, key);
            if (error != null) {
                player.sendSystemMessage(Component.literal(error));
            }
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || keyFor(slot) == null) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (keyFor(slot) != null) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            String slotKey = keyFor(slot);
            if (slotKey == null) {
                return;
            }
            state().put(slotKey, Electric.encodeStack(stack));
            storage.touchMachines();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {}
    }
}
