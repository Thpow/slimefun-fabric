package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static com.slimefun.fabric.InfinityExpansionMechanics.*;

/** Refresh from authoritative machine NBT before each click, including other viewers' edits. */
final class InfinityMenu extends AbstractContainerMenu {
    private final SimpleContainer view = new SimpleContainer(54);
    private final int[] input, output;
    private final SlimefunStorage storage;
    private final CompoundTag state;
    private final String key, id;
    private final BlockPos pos;
    private int page;
    private boolean clicking;

    static void open(Player player, BlockPos pos, String id) {
        player.openMenu(new SimpleMenuProvider((sync, inv, p) -> new InfinityMenu(sync, inv, pos, id),
                com.slimefun.fabric.ComputerGui.windowTitle(
                        SlimefunItems.get(id).name().getString(),
                        com.slimefun.fabric.ComputerGui.familyFor(id))));
    }

    InfinityMenu(int sync, Inventory inv, BlockPos pos, String id) {
        super(MenuType.GENERIC_9x6, sync);
        this.pos = pos.immutable();
        this.id = id;
        storage = SlimefunStorage.get(inv.player.level().getServer());
        key = Electric.posKey(inv.player.level().dimension().identifier().toString(), pos);
        state = storage.machineState(key);
        boolean forge = FORGE.equals(id) || "GF_ASSEMBLY_TABLE".equals(id), quarry = id.endsWith("_QUARRY");
        input = forge ? java.util.stream.IntStream.range(0, 36).map(i -> i + i / 6 * 3).toArray()
                : new int[]{quarry ? 49 : 10};
        output = quarry ? java.util.stream.IntStream.range(9, 45).toArray() : new int[]{forge ? 43 : 16};
        for (int i = 0; i < 54; i++) {
            boolean insert = java.util.Arrays.binarySearch(input, i) >= 0;
            boolean take = insert || java.util.Arrays.binarySearch(output, i) >= 0;
            if (!take) view.setItem(i, chrome(i, id));
            addSlot(new Slot(view, i, 0, 0) {
                public boolean mayPlace(ItemStack stack) { return insert; }
                public boolean mayPickup(Player p) { return take; }
            });
        }
        for (int i = 0; i < 36; i++) addSlot(new Slot(inv, (i + 9) % 36, 0, 0));
        refresh();
    }

    /** Computer-screen chrome consistent with MachineMenu/Guide (ComputerGui). */
    private static ItemStack chrome(int slot, String machineId) {
        if (slot == 4) {
            var def = SlimefunItems.get(machineId);
            return com.slimefun.fabric.ComputerGui.titleChip(
                    def != null ? def.name().getString() : machineId);
        }
        int col = slot % 9;
        boolean edge = slot < 9 || slot >= 45 || col == 0 || col == 8;
        return edge ? com.slimefun.fabric.ComputerGui.bezel()
                : com.slimefun.fabric.ComputerGui.screen();
    }

    private void refresh() {
        for (int i = 0; i < input.length; i++) view.setItem(input[i], read(state, "in", i));
        for (int i = 0; i < output.length; i++) view.setItem(output[i], read(state, "out", i));
        if (FORGE.equals(id) || "GF_ASSEMBLY_TABLE".equals(id)) {
            icon(7, new ItemStack(Items.BOOK), "Recipes (left/right to cycle)");
            icon(16, new ItemStack(Items.CRAFTING_TABLE), "Craft: " + state.getIntOr("joules", 0) + " / " + COST + " J");
        } else if (id.endsWith("_QUARRY")) {
            icon(48, new ItemStack(Items.CLOCK), "Oscillator →");
        } else {
            icon(13, new ItemStack(Items.CLOCK), state.getStringOr("material", "Insert material") + " "
                    + state.getIntOr("built", 0) + " / " + state.getIntOr("required", 0));
        }
    }

    private void icon(int i, ItemStack item, String name) {
        item.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        view.setItem(i, item);
    }

    private void recipe(Player player, int button) {
        var recipes = new ArrayList<>(InfinityExpansionMechanics.book(id).getAsJsonObject("recipes").entrySet());
        var recipe = recipes.get(page);
        page = Math.floorMod(page + (button == 1 ? -1 : 1), recipes.size());
        String shape = recipe.getValue().getAsString();
        StringBuilder text = new StringBuilder(recipe.getKey()).append('\n').append(shape.replace(' ', '\n'));
        InfinityExpansionMechanics.book(id).getAsJsonObject("key").entrySet().forEach(e -> {
            if (shape.contains(e.getKey())) text.append("\n").append(e.getKey()).append(": ").append(e.getValue().getAsString());
        });
        player.sendSystemMessage(Component.literal(text.toString()));
    }

    @Override public void clicked(int slot, int button, ContainerInput type, Player player) {
        if (!stillValid(player)) return;
        refresh();
        if ((FORGE.equals(id) || "GF_ASSEMBLY_TABLE".equals(id)) && (slot == 7 || slot == 16)) {
            if (type == ContainerInput.PICKUP) {
                if (slot == 7) recipe(player, button);
                else if (InfinityExpansionMechanics.craft(state, id)) storage.touchMachines();
            }
            refresh();
            sendAllDataToRemote();
            return;
        }
        clicking = true;
        try {
            super.clicked(slot, button, type, player);
            for (int i = 0; i < input.length; i++) write(state, "in", i, view.getItem(input[i]));
            for (int i = 0; i < output.length; i++) write(state, "out", i, view.getItem(output[i]));
            storage.touchMachines();
        } finally {
            clicking = false;
        }
    }

    @Override public void broadcastChanges() {
        if (!clicking) refresh();
        super.broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.mayPickup(player) || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        if (index < 54) moveItemStackTo(stack, 54, 90, true);
        else for (int i : input) if (moveItemStackTo(stack, i, i + 1, false)) break;
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= 64 && id.equals(SlimefunBlocks.idAt(player.level(), pos))
                && storage.machineState(key) == state && !Addons.disabled(id);
    }
}
