package com.slimefun.fabric;

import com.slimefun.fabric.crafting.SlimefunRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** AbstractCrafter's two grids. Only the private input/output containers hold player items. */
final class AlchimiaMenu extends AbstractContainerMenu {
    private final SimpleContainer inputs = new SimpleContainer(9);
    private final SimpleContainer outputs = new SimpleContainer(9);
    private final BlockPos pos;
    private final String station;

    AlchimiaMenu(int id, Player player, BlockPos pos, String station) {
        super(MenuType.GENERIC_9x3, id);
        this.pos = pos.immutable();
        this.station = station;
        SimpleContainer controls = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) {
            int col = i % 9, row = i / 9, x = 8 + col * 18, y = 18 + row * 18;
            if (col < 3) {
                addSlot(new Slot(inputs, row * 3 + col, x, y));
            } else if (col >= 6) {
                addSlot(new Slot(outputs, row * 3 + col - 6, x, y) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
            } else {
                ItemStack pane = new ItemStack(col == 4 ? Items.STAINED_GLASS_PANE.lime()
                        : col == 3 ? Items.STAINED_GLASS_PANE.orange() : Items.STAINED_GLASS_PANE.cyan());
                pane.set(DataComponents.CUSTOM_NAME, Component.literal(col == 4 ? "Craft" : " "));
                controls.setItem(i, pane);
                addSlot(new Slot(controls, i, x, y) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                    @Override public boolean mayPickup(Player p) { return false; }
                });
            }
        }
        addStandardInventorySlots(player.getInventory(), 8, 85);
    }

    @Override public boolean stillValid(Player p) {
        return p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 64
                && station.equals(SlimefunBlocks.idAt(p.level(), pos)) && Researches.isUnlocked(p, station);
    }

    @Override public void removed(Player p) {
        super.removed(p);
        clearContainer(p, inputs);
        clearContainer(p, outputs);
    }

    @Override public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = getSlot(index);
        if (!slot.mayPickup(p) || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < 27) moveItemStackTo(stack, 27, slots.size(), true);
        else for (int row = 0; row < 3 && !stack.isEmpty(); row++) {
            moveItemStackTo(stack, row * 9, row * 9 + 3, false);
        }
        if (copy.getCount() == stack.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override public void clicked(int index, int button, ContainerInput action, Player p) {
        if (index >= 0 && index < 27 && index % 9 >= 3 && index % 9 <= 5) {
            if (index % 9 == 4 && action == ContainerInput.PICKUP && stillValid(p)) {
                craft(p);
                broadcastChanges();
            }
            return;
        }
        super.clicked(index, button, action, p);
    }

    /** Upstream MobDataInfuser: INFUSER_ENERGY (20000) — the craft needs a full
     *  buffer and a successful craft drains it to zero. */
    static final int INFUSER_ENERGY = 20000;

    private String chargeKey(Player p) {
        return com.slimefun.fabric.electric.Electric.posKey(
                p.level().dimension().identifier().toString(), pos);
    }

    private void craft(Player p) {
        boolean infusion = station.equals("AV_ALTAR_OF_INFUSION");
        boolean infuser = station.equals("DATA_INFUSER");
        net.minecraft.server.MinecraftServer server = p.level().getServer();
        com.slimefun.fabric.SlimefunStorage storage = server == null ? null : com.slimefun.fabric.SlimefunStorage.get(server);
        String key = infuser && storage != null ? chargeKey(p) : null;
        if (infuser && storage != null && storage.charge(key) < INFUSER_ENERGY) {
            // upstream MobDataInfuser.craft: checked before any recipe matching
            p.sendSystemMessage(Component.literal("Not enough energy!"));
            return;
        }
        recipes: for (var recipe : SlimefunRecipes.gridRecipes(station)) {
            for (int i = 0; i < 9; i++) {
                if (infusion && i == 4) continue;
                var ingredient = recipe.grid()[i];
                ItemStack stack = inputs.getItem(i);
                if (ingredient == null ? !stack.isEmpty() : !ingredient.matches(stack)) continue recipes;
            }
            String id = recipe.out().sfId();
            if (!Researches.isUnlocked(p, id)) {
                p.sendSystemMessage(Component.literal("Research this recipe first."));
                return;
            }
            ItemStack result = infusion ? AlchimiaInfusion.apply(id, inputs.getItem(4)) : recipe.out().stack();
            // upstream StorageUnit.transferToStack: upgrading a unit that carries
            // contents moves them onto the crafted higher tier
            if ("STORAGE_FORGE".equals(station) && com.slimefun.fabric.InfinityStorageMechanics.isStorageUnit(id)) {
                var contents = com.slimefun.fabric.InfinityStorageMechanics.contentsOf(inputs.getItem(4));
                if (contents != null && !result.isEmpty()) {
                    var existing2 = result.get(DataComponents.CUSTOM_DATA);
                    var tag = existing2 != null ? existing2.copyTag() : new net.minecraft.nbt.CompoundTag();
                    tag.putString("stored_item", contents.getString("stored_item").orElse(""));
                    tag.putInt("stored_count", contents.getIntOr("stored_count", 0));
                    tag.putInt("stored_item_is_sf", contents.getIntOr("stored_item_is_sf", 0));
                    result.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
                    com.slimefun.fabric.InfinityStorageMechanics.writeContentsLore(result,
                            contents.getString("stored_item").orElse(""), contents.getIntOr("stored_count", 0));
                }
            }
            if (result.isEmpty()) {
                p.sendSystemMessage(Component.literal("Use compatible gear without an existing infusion."));
                return;
            }
            if (infuser && storage != null) {
                // upstream MobDataInfuser.onSuccessfulCraft: setCharge(loc, 0)
                storage.setCharge(key, 0);
            }
            for (int i = 0; i < 9; i++) {
                if (recipe.grid()[i] != null) inputs.removeItem(i, recipe.grid()[i].count());
            }
            ItemStack rest = outputs.addItem(result);
            if (!rest.isEmpty()) net.minecraft.world.level.block.Block.popResource(p.level(), pos.above(), rest);
            return;
        }
        p.sendSystemMessage(Component.literal("Invalid recipe."));
    }
}
