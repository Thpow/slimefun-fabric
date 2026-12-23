package com.slimefun.fabric;

import com.slimefun.fabric.item.Gadgets;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * FluffyMachines Portable Chargers. Upstream opens a 27-slot chest UI with a
 * single device slot and transfers the tier's charge speed once per second:
 * small/medium/big/large/carbonado = 8/32/64/512/4096 J into capacities
 * 128/512/1024/8192/65526 J. Creative mode fills devices without draining the
 * charger. Portable chargers cannot themselves be inserted or moved while the
 * UI is open; a forgotten device is returned when the UI closes.
 */
final class FluffyMachinesPortableCharger {

    private static final int POWER_SLOT = 11;
    private static final int CHARGE_SLOT = 15;
    private static final Map<String, Integer> SPEEDS = Map.of(
            "SMALL_PORTABLE_CHARGER", 8,
            "MEDIUM_PORTABLE_CHARGER", 32,
            "BIG_PORTABLE_CHARGER", 64,
            "LARGE_PORTABLE_CHARGER", 512,
            "CARBONADO_PORTABLE_CHARGER", 4096);

    private FluffyMachinesPortableCharger() {}

    static boolean isCharger(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && SPEEDS.containsKey(id);
    }

    /** Right-click use; returns whether the click was consumed. */
    static boolean open(ServerPlayer player, ItemStack charger) {
        return open(player, charger, net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    static boolean open(ServerPlayer player, ItemStack charger, net.minecraft.world.InteractionHand hand) {
        String id = SlimefunItems.idOf(charger);
        if (id == null || !SPEEDS.containsKey(id) || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(player.level().getServer(), id)
                || !Researches.isUnlocked(player, id)) {
            return false;
        }
        player.openMenu(new SimpleMenuProvider(
                (sync, inv, user) -> new ChargerMenu(sync, inv, charger, hand),
                Component.literal("Portable Charger")));
        return true;
    }

    /** One-second charging task for every open charger UI. */
    static void tick(ServerPlayer player) {
        if (player.containerMenu instanceof ChargerMenu menu) {
            menu.tick(player);
        }
    }

    /** Maximum charge from the merged electric.json gadgets section. */
    static float capacity(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || SlimefunData.electric == null || !SlimefunData.electric.has("gadgets")) {
            return 0;
        }
        var gadget = SlimefunData.electric.getAsJsonObject("gadgets").getAsJsonObject(id);
        return gadget != null && gadget.has("capacity") ? gadget.get("capacity").getAsFloat() : 0;
    }

    static final class ChargerMenu extends AbstractContainerMenu {
        private final SimpleContainer inventory = new SimpleContainer(27);
        private final ItemStack charger;
        private final net.minecraft.world.InteractionHand hand;
        private final String chargerId;

        ChargerMenu(int sync, Inventory playerInventory, ItemStack charger,
                net.minecraft.world.InteractionHand hand) {
            super(MenuType.GENERIC_9x3, sync);
            this.charger = charger;
            this.hand = hand;
            this.chargerId = SlimefunItems.idOf(charger);
            ItemStack gray = deco(Items.STAINED_GLASS_PANE.gray(), " ");
            ItemStack yellow = deco(Items.STAINED_GLASS_PANE.yellow(), " ");
            for (int i = 0; i < 27; i++) {
                inventory.setItem(i, gray);
            }
            for (int i : new int[]{5, 6, 7, 14, 16, 23, 24, 25}) {
                inventory.setItem(i, yellow);
            }
            inventory.setItem(CHARGE_SLOT, ItemStack.EMPTY);
            updatePowerIcon();
            for (int i = 0; i < 27; i++) {
                if (i == CHARGE_SLOT) {
                    addSlot(new DeviceSlot(inventory, i, 0, 0));
                } else {
                    addSlot(new DecoSlot(inventory, i, 0, 0));
                }
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(playerInventory, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col, 0, 0));
            }
        }

        private static ItemStack deco(net.minecraft.world.item.Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            return stack;
        }

        private void updatePowerIcon() {
            updatePowerIcon(charger);
        }

        private void updatePowerIcon(ItemStack chargeSource) {
            ItemStack power = new ItemStack(Items.GLOWSTONE);
            power.set(DataComponents.CUSTOM_NAME, Component.literal("Power Remaining"));
            // Constructor-time icon; tick refreshes it with the live held stack.
            power.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal(Gadgets.charge(chargeSource) + "J"))));
            inventory.setItem(POWER_SLOT, power);
        }

        private ItemStack liveCharger(ServerPlayer player) {
            ItemStack held = player.getItemInHand(hand);
            return chargerId != null && chargerId.equals(SlimefunItems.idOf(held)) ? held : charger;
        }

        void tick(ServerPlayer player) {
            ItemStack liveCharger = liveCharger(player);
            ItemStack device = inventory.getItem(CHARGE_SLOT);
            if (device.isEmpty()) {
                updatePowerIcon(liveCharger);
                return;
            }
            if (isCharger(device)) {
                inventory.setItem(CHARGE_SLOT, ItemStack.EMPTY);
                giveBack(player, device);
                player.closeContainer();
                player.sendSystemMessage(Component.literal("You can not charge a portable charger"));
                return;
            }
            float max = capacity(device);
            if (max <= 0) {
                updatePowerIcon(liveCharger);
                return;
            }
            float needed = max - Gadgets.charge(device);
            float available = Gadgets.charge(liveCharger);
            if (needed > 0) {
                if (player.gameMode().isCreative()) {
                    Gadgets.setCharge(device, max, max);
                } else if (available > 0) {
                    float amount = Math.min(Math.min(needed, available), SPEEDS.getOrDefault(chargerId, 0));
                    if (amount > 0) {
                        Gadgets.setCharge(liveCharger, available - amount, capacity(liveCharger));
                        Gadgets.setCharge(device, Gadgets.charge(device) + amount, max);
                    }
                }
            }
            updatePowerIcon(liveCharger);
        }

        @Override
        public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                Player player) {
            // Upstream cancels clicks involving any portable charger in this UI.
            if (isCharger(getCarried()) || (slotId >= 0 && slotId < slots.size()
                    && isCharger(slots.get(slotId).getItem()))) {
                return;
            }
            super.clicked(slotId, button, type, player);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size()) {
                return ItemStack.EMPTY;
            }
            Slot slot = slots.get(index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || isCharger(stack)) {
                return ItemStack.EMPTY;
            }
            ItemStack copy = stack.copy();
            if (index < 27) {
                if (!moveItemStackTo(stack, 27, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (capacity(stack) <= 0
                    || !moveItemStackTo(stack, CHARGE_SLOT, CHARGE_SLOT + 1, false)) {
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
            return player.isAlive();
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            ItemStack forgotten = inventory.getItem(CHARGE_SLOT);
            if (!forgotten.isEmpty() && player instanceof ServerPlayer serverPlayer) {
                inventory.setItem(CHARGE_SLOT, ItemStack.EMPTY);
                giveBack(serverPlayer, forgotten);
                serverPlayer.sendSystemMessage(Component.literal(
                        "Hey! You left something in the charger! Dropping it now..."));
            }
        }

        private static void giveBack(ServerPlayer player, ItemStack stack) {
            if (!player.getInventory().add(stack.copy())) {
                player.drop(stack.copy(), false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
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

    private static final class DeviceSlot extends Slot {
        DeviceSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !isCharger(stack) && capacity(stack) > 0;
        }
    }
}
