package com.slimefun.fabric;

import com.slimefun.fabric.item.Gadgets;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

final class FluffyMachinesPortableCharger {
    private static final int MENU_SIZE = 27;
    private static final int POWER_SLOT = 11;
    private static final int DEVICE_SLOT = 15;
    private static final int[] BORDER = {5, 6, 7, 14, 16, 23, 24, 25};
    private static final Map<String, Integer> RATES = Map.of(
            "SMALL_PORTABLE_CHARGER", 8,
            "MEDIUM_PORTABLE_CHARGER", 32,
            "BIG_PORTABLE_CHARGER", 64,
            "LARGE_PORTABLE_CHARGER", 512,
            "CARBONADO_PORTABLE_CHARGER", 4096);

    private FluffyMachinesPortableCharger() {}

    private static boolean isCharger(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && RATES.containsKey(id);
    }

    static boolean open(ServerPlayer player, InteractionHand hand) {
        ItemStack charger = player.getItemInHand(hand);
        if (!isCharger(charger) || charger.getCount() != 1 || !Addons.isEnabled("fluffymachines")) {
            return false;
        }
        String id = SlimefunItems.idOf(charger);
        if (SlimefunItems.disabledFor(player.level().getServer(), id) || !Researches.isUnlocked(player, id)) {
            return false;
        }
        player.openMenu(new SimpleMenuProvider(
                (sync, inv, user) -> new ChargerMenu(sync, inv, charger, hand),
                Component.literal("Portable Charger")));
        return true;
    }

    static void tick(ServerPlayer player) {
        if (player.containerMenu instanceof ChargerMenu menu) {
            if (menu.stillValid(player)) {
                menu.charge(player);
            } else {
                player.closeContainer();
            }
        }
    }

    static final class ChargerMenu extends AbstractContainerMenu {
        private final SimpleContainer inventory = new SimpleContainer(MENU_SIZE);
        private final ItemStack charger;
        private final InteractionHand hand;
        private final int rate;

        ChargerMenu(int sync, Inventory playerInventory, ItemStack charger, InteractionHand hand) {
            super(MenuType.GENERIC_9x3, sync);
            this.charger = charger;
            this.hand = hand;
            rate = RATES.get(SlimefunItems.idOf(charger));
            ItemStack gray = named(Items.STAINED_GLASS_PANE.gray(), " ");
            ItemStack yellow = named(Items.STAINED_GLASS_PANE.yellow(), " ");
            for (int i = 0; i < MENU_SIZE; i++) {
                inventory.setItem(i, gray.copy());
            }
            for (int slot : BORDER) {
                inventory.setItem(slot, yellow.copy());
            }
            inventory.setItem(DEVICE_SLOT, ItemStack.EMPTY);
            updatePower();
            for (int i = 0; i < MENU_SIZE; i++) {
                if (i == DEVICE_SLOT) {
                    addSlot(new Slot(inventory, i, 0, 0) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return !isCharger(stack) && Gadgets.capacity(stack) > 0;
                        }

                        @Override
                        public int getMaxStackSize() {
                            return 1;
                        }
                    });
                } else {
                    addSlot(new Slot(inventory, i, 0, 0) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public boolean mayPickup(Player player) {
                            return false;
                        }
                    });
                }
            }
            for (int i = 9; i < 36; i++) {
                addSlot(new Slot(playerInventory, i, 0, 0));
            }
            for (int i = 0; i < 9; i++) {
                addSlot(new Slot(playerInventory, i, 0, 0));
            }
        }

        private static ItemStack named(Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            return stack;
        }

        private void updatePower() {
            ItemStack power = named(Items.GLOWSTONE, "Power Remaining");
            power.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(Gadgets.charge(charger) + " J"))));
            inventory.setItem(POWER_SLOT, power);
        }

        private void charge(ServerPlayer player) {
            ItemStack device = inventory.getItem(DEVICE_SLOT);
            if (isCharger(device)) {
                player.closeContainer();
                player.sendSystemMessage(Component.literal("You cannot charge a portable charger."));
                return;
            }
            float max = Gadgets.capacity(device);
            if (max <= 0) {
                return;
            }
            float current = Gadgets.charge(device);
            float needed = max - current;
            float available = Gadgets.charge(charger);
            if (needed <= 0) {
                player.sendSystemMessage(Component.literal("This item is already full!"));
            } else if (player.gameMode().isCreative()) {
                Gadgets.setCharge(device, max, max);
            } else if (available > 0) {
                float transfer = Math.min(rate, Math.min(needed, available));
                Gadgets.setCharge(charger, available - transfer, Gadgets.capacity(charger));
                Gadgets.setCharge(device, current + transfer, max);
                updatePower();
            } else {
                player.sendSystemMessage(Component.literal("Your charger does not have enough power!"));
            }
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            if (!stillValid(player) || isCharger(getCarried())
                    || (slot >= 0 && slot < slots.size() && isCharger(getSlot(slot).getItem()))
                    || (input == ContainerInput.SWAP && isCharger(button == 40
                            ? player.getOffhandItem() : player.getInventory().getItem(button)))) {
                return;
            }
            super.clicked(slot, button, input, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (!stillValid(player) || index < 0 || index >= slots.size()) {
                return ItemStack.EMPTY;
            }
            Slot slot = getSlot(index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || isCharger(stack) || (index < MENU_SIZE && index != DEVICE_SLOT)) {
                return ItemStack.EMPTY;
            }
            ItemStack copy = stack.copy();
            if (index == DEVICE_SLOT) {
                if (!moveItemStackTo(stack, MENU_SIZE, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (Gadgets.capacity(stack) <= 0 || getSlot(DEVICE_SLOT).hasItem()
                    || !moveItemStackTo(stack, DEVICE_SLOT, DEVICE_SLOT + 1, false)) {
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
            return player.isAlive() && charger.getCount() == 1 && player.getItemInHand(hand) == charger;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            ItemStack forgotten = inventory.removeItemNoUpdate(DEVICE_SLOT);
            if (!forgotten.isEmpty() && player instanceof ServerPlayer serverPlayer) {
                clearContainer(serverPlayer, new SimpleContainer(forgotten));
                serverPlayer.sendSystemMessage(Component.literal("Hey! You left something in the charger!"));
            }
        }
    }
}
