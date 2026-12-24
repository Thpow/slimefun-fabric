package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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

/** Vanilla-client chest GUI matching SlimeTinker's upstream Tool Table. */
public final class TinkerTableMenu extends AbstractContainerMenu {

    public static final int INPUT_ROD = 11;
    public static final int INPUT_BINDING = 13;
    public static final int INPUT_HEAD = 15;
    public static final int PREVIEW_SLOT = 38;
    public static final int CRAFT_BUTTON = 40;
    public static final int OUTPUT_SLOT = 42;

    public static final int INPUT_PLATES = INPUT_ROD;
    public static final int INPUT_GAMBESON = INPUT_BINDING;
    public static final int INPUT_MAIL_LINK = INPUT_HEAD;

    public enum Kind {
        TOOL,
        ARMOUR
    }

    private final TinkerContainer container;
    private final Kind kind;

    private TinkerTableMenu(int syncId, Inventory playerInv, TinkerContainer container, Kind kind) {
        super(MenuType.GENERIC_9x6, syncId);
        this.container = container;
        this.kind = kind;
        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                if (index == INPUT_ROD) {
                    addSlot(new PartSlot(container, index, x, y,
                            stack -> kind == Kind.TOOL
                                    ? TinkerTools.rodMaterial(stack) != null
                                    : TinkerTools.platePart(stack) != null));
                } else if (index == INPUT_BINDING) {
                    addSlot(new PartSlot(container, index, x, y,
                            stack -> kind == Kind.TOOL
                                    ? TinkerTools.bindingMaterial(stack) != null
                                    : TinkerTools.gambesonMaterial(stack) != null));
                } else if (index == INPUT_HEAD) {
                    addSlot(new PartSlot(container, index, x, y,
                            stack -> kind == Kind.TOOL
                                    ? TinkerTools.headPart(stack) != null
                                    : TinkerTools.linksMaterial(stack) != null));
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
                        8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 198));
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (slotId == CRAFT_BUTTON) {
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
        if (index < 54) {
            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if ((kind == Kind.TOOL ? TinkerTools.headPart(stack) != null
                : TinkerTools.linksMaterial(stack) != null)) {
            if (!moveItemStackTo(stack, INPUT_HEAD, INPUT_HEAD + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if ((kind == Kind.TOOL ? TinkerTools.bindingMaterial(stack) != null
                : TinkerTools.gambesonMaterial(stack) != null)) {
            if (!moveItemStackTo(stack, INPUT_BINDING, INPUT_BINDING + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if ((kind == Kind.TOOL ? TinkerTools.rodMaterial(stack) != null
                : TinkerTools.platePart(stack) != null)) {
            if (!moveItemStackTo(stack, INPUT_ROD, INPUT_ROD + 1, false)) {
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

    public static void open(Player player, String posKey, String title, Kind kind) {
        TinkerContainer container = new TinkerContainer(posKey, player, kind);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new TinkerTableMenu(syncId, inv, container, kind),
                com.slimefun.fabric.ComputerGui.windowTitle(title, "industrial", 6)));
    }

    public static void openTool(Player player, String posKey, String title) {
        open(player, posKey, title, Kind.TOOL);
    }

    public static void openArmour(Player player, String posKey, String title) {
        open(player, posKey, title, Kind.ARMOUR);
    }

    /** Upstream ToolTable#onBreak: stored inputs and outputs drop with the block. */
    public static void dropContents(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, String posKey) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(posKey);
        ListTag inputs = state.getListOrEmpty("tinker_inputs");
        for (int i = 0; i < inputs.size(); i++) {
            ItemStack stack = Electric.decodeStack(inputs.getCompoundOrEmpty(i));
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            }
        }
        ListTag outputs = state.getListOrEmpty("tinker_outputs");
        for (int i = 0; i < outputs.size(); i++) {
            ItemStack stack = Electric.decodeStack(outputs.getCompoundOrEmpty(i));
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

    private static final class PartSlot extends Slot {
        private final Predicate<ItemStack> valid;

        PartSlot(Container container, int slot, int x, int y, Predicate<ItemStack> valid) {
            super(container, slot, x, y);
            this.valid = valid;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return valid.test(stack);
        }
    }

    /** Persistent storage-backed view of the upstream table's three inputs and output. */
    private static final class TinkerContainer implements Container {
        private final String key;
        private final SlimefunStorage storage;
        private final ItemStack border;
        private final Kind kind;
        // broadcastChanges queries every slot every player tick; decoding NBT or
        // rebuilding previews per query pegs the server thread (fresh instances
        // also make every slot look permanently changed). cache per slot and
        // invalidate on mutation.
        private final ItemStack[] cache = new ItemStack[54];
        private final boolean[] cached = new boolean[54];

        private void invalidate() {
            java.util.Arrays.fill(cached, false);
        }

        TinkerContainer(String key, Player player, Kind kind) {
            this.key = key;
            this.storage = SlimefunStorage.get(player.level().getServer());
            this.kind = kind;
            this.border = named(Items.STAINED_GLASS_PANE.black(), " ");
        }

        private CompoundTag state() {
            return storage.machineState(key);
        }

        private static int inputIndex(int slot) {
            return switch (slot) {
                case INPUT_ROD -> 0;
                case INPUT_BINDING -> 1;
                case INPUT_HEAD -> 2;
                default -> -1;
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
            return 54;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public ItemStack getItem(int slot) {
            if (slot >= 0 && slot < 54 && cached[slot]) {
                return cache[slot];
            }
            ItemStack result = computeItem(slot);
            if (slot >= 0 && slot < 54) {
                cache[slot] = result;
                cached[slot] = true;
            }
            return result;
        }

        private ItemStack computeItem(int slot) {
            int inputIndex = inputIndex(slot);
            if (inputIndex >= 0) {
                ListTag inputs = state().getListOrEmpty("tinker_inputs");
                return inputIndex < inputs.size()
                        ? Electric.decodeStack(inputs.getCompoundOrEmpty(inputIndex)) : ItemStack.EMPTY;
            }
            if (slot == OUTPUT_SLOT) {
                ListTag outputs = state().getListOrEmpty("tinker_outputs");
                return !outputs.isEmpty()
                        ? Electric.decodeStack(outputs.getCompoundOrEmpty(0)) : ItemStack.EMPTY;
            }
            if (slot == PREVIEW_SLOT) {
                ItemStack preview = kind == Kind.TOOL
                        ? TinkerTools.buildTool(
                                getItem(INPUT_HEAD), getItem(INPUT_BINDING), getItem(INPUT_ROD))
                        : TinkerTools.buildArmour(
                                getItem(INPUT_PLATES), getItem(INPUT_GAMBESON), getItem(INPUT_MAIL_LINK));
                return preview.isEmpty() ? named(Items.BARRIER, "Preview") : preview;
            }
            if (slot == CRAFT_BUTTON) {
                return named(Items.ANVIL, kind == Kind.TOOL ? "Craft Tool" : "Craft Armour");
            }
            if (slot == 2) {
                return named(Items.STICK, kind == Kind.TOOL ? "Rod" : "Plates");
            }
            if (slot == 4) {
                return named(Items.STRING, kind == Kind.TOOL ? "Binding" : "Gambeson");
            }
            if (slot == 6) {
                return named(Items.STONE_PICKAXE, kind == Kind.TOOL ? "Head" : "Mail Links");
            }
            return border.copy();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || (inputIndex(slot) < 0 && slot != OUTPUT_SLOT)) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(amount);
            setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (inputIndex(slot) >= 0 || slot == OUTPUT_SLOT) {
                setItem(slot, ItemStack.EMPTY);
            }
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            invalidate();
            int inputIndex = inputIndex(slot);
            if (inputIndex >= 0) {
                ListTag inputs = state().getListOrEmpty("tinker_inputs").copy();
                while (inputs.size() < 3) {
                    inputs.add(new CompoundTag());
                }
                inputs.set(inputIndex, Electric.encodeStack(stack));
                state().put("tinker_inputs", inputs);
                storage.touchMachines();
                return;
            }
            if (slot == OUTPUT_SLOT) {
                ListTag outputs = new ListTag();
                outputs.add(Electric.encodeStack(stack));
                state().put("tinker_outputs", outputs);
                storage.touchMachines();
            }
        }

        void craft(Player player) {
            ItemStack output = kind == Kind.TOOL
                    ? TinkerTools.buildTool(
                            getItem(INPUT_HEAD), getItem(INPUT_BINDING), getItem(INPUT_ROD))
                    : TinkerTools.buildArmour(
                            getItem(INPUT_PLATES), getItem(INPUT_GAMBESON), getItem(INPUT_MAIL_LINK));
            if (output.isEmpty()) {
                player.sendSystemMessage(Component.literal(
                        "One or more items are either not Tinker's parts or in the wrong slot"));
                return;
            }
            if (!getItem(OUTPUT_SLOT).isEmpty()) {
                player.sendSystemMessage(Component.literal(kind == Kind.TOOL
                        ? "Take the finished tool first" : "Take the finished armour first"));
                return;
            }
            setItem(OUTPUT_SLOT, output);
            consume(INPUT_HEAD);
            consume(INPUT_BINDING);
            consume(INPUT_ROD);
        }

        private void consume(int slot) {
            ItemStack stack = getItem(slot);
            stack.shrink(1);
            setItem(slot, stack);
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
