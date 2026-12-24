package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Vanilla-client chest GUI matching SlimeTinker's Modification Station. */
public final class TinkerModificationMenu extends AbstractContainerMenu {

    public static final int INPUT_TOOL = 10;
    public static final int INPUT_MOD = 12;
    public static final int MOD_BUTTON = 14;
    public static final int OUTPUT_SLOT = 16;
    private static final int SIZE = 27;

    private final ModContainer container;

    private TinkerModificationMenu(int syncId, Inventory playerInv, ModContainer container) {
        super(MenuType.GENERIC_9x3, syncId);
        this.container = container;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                if (index == INPUT_TOOL) {
                    addSlot(new ValidatedSlot(container, index, x, y,
                            stack -> TinkerProgression.isTool(stack) || TinkerProgression.isArmour(stack)));
                } else if (index == INPUT_MOD) {
                    addSlot(new ValidatedSlot(container, index, x, y,
                            stack -> TinkerMods.definitionOf(stack) != null));
                } else if (index == OUTPUT_SLOT) {
                    addSlot(new OutputSlot(container, index, x, y));
                } else {
                    addSlot(new DecoSlot(container, index, x, y));
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9,
                        8 + col * 18, 86 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 144));
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (slotId == MOD_BUTTON) {
            container.craft(player);
            sendAllDataToRemote();
            return;
        }
        super.clicked(slotId, button, input, player);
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
        } else if (TinkerProgression.isTool(stack) || TinkerProgression.isArmour(stack)) {
            if (!moveItemStackTo(stack, INPUT_TOOL, INPUT_TOOL + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (TinkerMods.definitionOf(stack) != null) {
            if (!moveItemStackTo(stack, INPUT_MOD, INPUT_MOD + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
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
        ModContainer container = new ModContainer(posKey, player);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new TinkerModificationMenu(syncId, inv, container),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "industrial", 3)));
    }

    /** Upstream ModificationStation#onBreak: inputs and output drop with the block. */
    public static void dropContents(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, String posKey) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(posKey);
        for (String key : new String[] {"mod_tool", "mod_mod", "mod_output"}) {
            ItemStack stack = Electric.decodeStack(state.getCompoundOrEmpty(key));
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            }
        }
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

    private static final class ValidatedSlot extends Slot {
        private final java.util.function.Predicate<ItemStack> valid;

        ValidatedSlot(Container container, int slot, int x, int y,
                java.util.function.Predicate<ItemStack> valid) {
            super(container, slot, x, y);
            this.valid = valid;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return valid.test(stack);
        }
    }

    private static final class ModContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final ItemStack border;

        ModContainer(String key, Player player) {
            this.key = key;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.border = named(Items.STAINED_GLASS_PANE.black(), " ");
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private static String keyFor(int slot) {
            return switch (slot) {
                case INPUT_TOOL -> "mod_tool";
                case INPUT_MOD -> "mod_mod";
                case OUTPUT_SLOT -> "mod_output";
                default -> null;
            };
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal(name).setStyle(net.minecraft.network.chat.Style.EMPTY.withItalic(false)));
            return stack;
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
            String key = keyFor(slot);
            if (key != null) {
                return Electric.decodeStack(state().getCompoundOrEmpty(key));
            }
            if (slot == MOD_BUTTON) {
                return named(Items.REDSTONE, "Apply Modification");
            }
            return border.copy();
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
            String key = keyFor(slot);
            if (key == null) {
                return;
            }
            state().put(key, Electric.encodeStack(stack));
            storage.touchMachines();
        }

        void craft(Player player) {
            ItemStack tool = getItem(INPUT_TOOL);
            ItemStack mod = getItem(INPUT_MOD);
            TinkerMods.Result result = TinkerMods.apply(tool, mod);
            if (result.error() != null) {
                player.sendSystemMessage(Component.literal(result.error()));
                return;
            }
            if (!getItem(OUTPUT_SLOT).isEmpty()) {
                player.sendSystemMessage(Component.literal("Clear the output slot first"));
                return;
            }
            setItem(OUTPUT_SLOT, result.item());
            setItem(INPUT_TOOL, ItemStack.EMPTY);
            ItemStack leftover = mod.copyWithCount(result.leftover());
            setItem(INPUT_MOD, leftover);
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
