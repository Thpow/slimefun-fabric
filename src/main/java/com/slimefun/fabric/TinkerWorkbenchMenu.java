package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import com.slimefun.fabric.electric.Electric;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class TinkerWorkbenchMenu extends AbstractContainerMenu {

    static final String BLOCK_ID = "TINKERS_WORKBENCH";
    static final String RECIPE_TYPE = "TINKERS_WORKBENCH";
    static final List<Integer> INPUT_SLOTS = List.of(10, 11, 12, 19, 20, 21, 28, 29, 30);
    static final int CRAFT_BUTTON = 23;
    static final int OUTPUT_SLOT = 25;
    private static final int SIZE = 45;
    private static final String ITEMS_KEY = "tinker_workbench_items";
    private final WorkbenchContainer container;

    private TinkerWorkbenchMenu(int syncId, Inventory inventory, WorkbenchContainer container) {
        super(MenuType.GENERIC_9x5, syncId);
        this.container = container;
        for (int i = 0; i < SIZE; i++) {
            final int index = i;
            addSlot(new Slot(container, i, 8 + i % 9 * 18, 18 + i / 9 * 18) {
                @Override
                public void setChanged() {
                    if (isStoredSlot(index)) {
                        container.setItem(index, getItem());
                    }
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return INPUT_SLOTS.contains(index);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return isStoredSlot(index);
                }
            });
        }
        addStandardInventorySlots(inventory, 8, 121);
    }

    static void open(Player player, ServerLevel level, BlockPos pos) {
        var container = new WorkbenchContainer(level, pos);
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new TinkerWorkbenchMenu(id, inventory, container),
                Component.literal("Tinker's Workbench")));
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (slotId == CRAFT_BUTTON) {
            craft(player);
            return;
        }
        if (slotId < 0 || slotId >= SIZE || isStoredSlot(slotId)) {
            super.clicked(slotId, button, input, player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < SIZE) {
            moveItemStackTo(stack, SIZE, slots.size(), true);
        } else {
            for (int target : INPUT_SLOTS) {
                if (getSlot(target).hasItem() && !stack.isEmpty()) {
                    moveItemStackTo(stack, target, target + 1, false);
                }
            }
            for (int target : INPUT_SLOTS) {
                if (!stack.isEmpty()) {
                    moveItemStackTo(stack, target, target + 1, false);
                }
            }
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return original;
    }

    private void craft(Player player) {
        if (!stillValid(player)) {
            return;
        }
        var inputs = INPUT_SLOTS.stream().map(container::getItem).toList();
        var recipe = findRecipe(inputs);
        if (recipe == null) {
            player.sendSystemMessage(Component.literal("Invalid recipe!"));
            return;
        }
        if (!Researches.isUnlocked(player, recipe.out().sfId())) {
            player.sendSystemMessage(Component.literal("Unlock this item in the Horizons Field Guide first."));
            return;
        }
        ItemStack result = recipe.out().stack();
        ItemStack output = container.getItem(OUTPUT_SLOT);
        if ((!output.isEmpty() && !ItemStack.isSameItemSameComponents(output, result))
                || output.getCount() + result.getCount() > result.getMaxStackSize()) {
            player.sendSystemMessage(Component.literal("Not enough room!"));
            return;
        }
        for (int i = 0; i < inputs.size(); i++) {
            if (recipe.grid()[i] != null) {
                container.removeItem(INPUT_SLOTS.get(i), recipe.grid()[i].count());
            }
        }
        container.setItem(OUTPUT_SLOT, result.copyWithCount(output.getCount() + result.getCount()));
    }

    private SlimefunRecipes.GridRecipe findRecipe(List<ItemStack> inputs) {
        SlimefunRecipes.GridRecipe vanillaFallback = null;
        for (String type : List.of("ENHANCED_CRAFTING_TABLE", RECIPE_TYPE)) {
            for (var recipe : SlimefunRecipes.gridRecipes(type)) {
                String id = recipe.out().sfId();
                if ((id != null && (SlimefunItems.get(id) == null || id.contains("BACKPACK")
                        || SlimefunItems.disabledFor(container.level.getServer(), id)))
                        || !matches(recipe.grid(), inputs)) {
                    continue;
                }
                if (id != null) {
                    return recipe;
                }
                if (vanillaFallback == null) {
                    vanillaFallback = recipe;
                }
            }
        }
        return vanillaFallback;
    }

    private static boolean matches(Ingredient[] grid, List<ItemStack> inputs) {
        boolean hasInput = false;
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] == null) {
                if (!inputs.get(i).isEmpty()) {
                    return false;
                }
            } else if (!grid[i].matches(inputs.get(i))) {
                return false;
            } else {
                hasInput = true;
            }
        }
        return hasInput;
    }

    private static boolean isStoredSlot(int slot) {
        return slot == OUTPUT_SLOT || INPUT_SLOTS.contains(slot);
    }

    private static final class WorkbenchContainer implements Container {
        private final ServerLevel level;
        private final BlockPos pos;
        private final SlimefunStorage storage;
        private final String key;
        private final CompoundTag[] cachedTags = new CompoundTag[SIZE];
        private final ItemStack[] cachedStacks = new ItemStack[SIZE];
        private final ItemStack border = new ItemStack(Items.STAINED_GLASS_PANE.gray());
        private final ItemStack button = new ItemStack(Items.STAINED_GLASS_PANE.lime());

        WorkbenchContainer(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos.immutable();
            storage = SlimefunStorage.get(level.getServer());
            key = Electric.posKey(level.dimension().identifier().toString(), pos);
            border.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
            button.set(DataComponents.CUSTOM_NAME, Component.literal("Click to Craft!"));
        }

        @Override
        public int getContainerSize() {
            return SIZE;
        }

        @Override
        public boolean isEmpty() {
            return getItem(OUTPUT_SLOT).isEmpty() && INPUT_SLOTS.stream().allMatch(i -> getItem(i).isEmpty());
        }

        @Override
        public ItemStack getItem(int slot) {
            if (!isStoredSlot(slot)) {
                return (slot == CRAFT_BUTTON ? button : border).copy();
            }
            CompoundTag state = storage.machineStateOrNull(key);
            CompoundTag tag = state == null ? null : state.getListOrEmpty(ITEMS_KEY)
                    .getCompound(slot).orElse(null);
            if (tag == null) {
                cachedTags[slot] = null;
                cachedStacks[slot] = null;
                return ItemStack.EMPTY;
            }
            if (cachedTags[slot] != tag) {
                cachedTags[slot] = tag;
                cachedStacks[slot] = Electric.decodeStack(tag);
            }
            return cachedStacks[slot];
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (!isStoredSlot(slot)) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = getItem(slot);
            ItemStack removed = stack.split(amount);
            setItem(slot, stack);
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, Integer.MAX_VALUE);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (!isStoredSlot(slot)) {
                return;
            }
            CompoundTag state = storage.machineState(key);
            ListTag items = state.getListOrEmpty(ITEMS_KEY);
            Electric.writeSlot(items, slot, stack);
            state.put(ITEMS_KEY, items);
            cachedTags[slot] = items.getCompoundOrEmpty(slot);
            cachedStacks[slot] = stack;
            setChanged();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(Player player) {
            return player.level() == level && MenuDistance.stillValid(key, player)
                    && BLOCK_ID.equals(SlimefunBlocks.idAt(level, pos));
        }

        @Override
        public void clearContent() {
            CompoundTag state = storage.machineStateOrNull(key);
            if (state != null) {
                state.remove(ITEMS_KEY);
                setChanged();
            }
        }
    }
}
