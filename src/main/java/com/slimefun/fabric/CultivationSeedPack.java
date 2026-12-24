package com.slimefun.fabric;

import java.util.List;
import java.util.ArrayList;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

public final class CultivationSeedPack {
    private static final String ID = "CLT_SEED_PACK";
    private static final String DATA = "cultivation_seed_pack";
    private static final String SPECIES = "species";
    private static final String COUNTS = "counts";

    private CultivationSeedPack() {}

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        ItemStack pack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer) || !ID.equals(SlimefunItems.idOf(pack))
                || SlimefunItems.disabledFor(serverPlayer.level().getServer(), ID)) {
            return InteractionResult.PASS;
        }
        if (pack.getCount() != 1) {
            player.sendSystemMessage(Component.literal("You must unstack your packs first."));
            return InteractionResult.CONSUME;
        }
        player.openMenu(new SimpleMenuProvider((sync, inv, p) ->
                new PackMenu(sync, inv, new SimpleContainer(PackMenu.SIZE), hand, pack),
                Component.literal("Seed Pack")));
        return InteractionResult.CONSUME;
    }

    public static boolean collect(Inventory inventory, ItemStack seed) {
        String species = SlimefunItems.idOf(seed);
        if (!CultivationMechanics.isSeed(species)
                || !(inventory.player instanceof ServerPlayer player)
                || SlimefunItems.disabledFor(player.level().getServer(), ID)) {
            return false;
        }
        CultivationProfile profile = CultivationProfile.explicitFromSeed(seed);
        if (profile == null) {
            return false;
        }
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack pack = inventory.getItem(i);
            if (pack.getCount() != 1 || !ID.equals(SlimefunItems.idOf(pack))) {
                continue;
            }
            CompoundTag state = state(pack);
            if (!species.equals(state.getStringOr(SPECIES, ""))) {
                continue;
            }
            CompoundTag counts = state.getCompoundOrEmpty(COUNTS);
            String key = key(profile);
            int count = counts.getIntOr(key, 0);
            if (count > Integer.MAX_VALUE - seed.getCount()) {
                continue;
            }
            counts.putInt(key, count + seed.getCount());
            state.put(COUNTS, counts);
            save(pack, state, inventory);
            if (player.containerMenu instanceof PackMenu menu && menu.pack == pack) {
                menu.refresh();
            }
            return true;
        }
        return false;
    }

    private static CompoundTag state(ItemStack pack) {
        var data = pack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag().getCompoundOrEmpty(DATA);
    }

    private static String key(CultivationProfile profile) {
        return profile.level() + "_" + profile.speed() + "_" + profile.strength();
    }

    private static void save(ItemStack pack, CompoundTag state, Inventory inventory) {
        SlimefunItems.mergeData(pack, tag -> tag.put(DATA, state));
        pack.set(DataComponents.MAX_STACK_SIZE, 1);
        CompoundTag counts = state.getCompoundOrEmpty(COUNTS);
        long total = 0;
        for (String key : counts.keySet()) {
            total += counts.getIntOr(key, 0);
        }
        Component species = SlimefunItems.get(state.getStringOr(SPECIES, "")).name();
        pack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Right click to open this pack.").withStyle(ChatFormatting.GRAY),
                Component.empty(),
                Component.literal("Set to: ").withStyle(ChatFormatting.GRAY).append(species),
                Component.literal("Stored seeds: " + total).withStyle(ChatFormatting.GRAY))));
        inventory.setChanged();
    }

    private static final class PackMenu extends ChestMenu {
        private static final int ROWS = 5;
        private static final int SIZE = ROWS * 9;
        private static final int BIND = 19;
        private static final int LEVEL = 21;
        private static final int SPEED = 22;
        private static final int STRENGTH = 23;
        private static final int WITHDRAW = 25;

        private final Inventory inventory;
        private final SimpleContainer controls;
        private final InteractionHand hand;
        private final ItemStack pack;
        private int level = 1;
        private int speed = 1;
        private int strength = 1;

        PackMenu(int sync, Inventory inventory, SimpleContainer controls, InteractionHand hand, ItemStack pack) {
            super(MenuType.GENERIC_9x5, sync, inventory, controls, ROWS);
            this.inventory = inventory;
            this.controls = controls;
            this.hand = hand;
            this.pack = pack;
            for (int i = 0; i < SIZE; i++) {
                controls.setItem(i, named(Items.STAINED_GLASS_PANE.gray(), " "));
            }
            refresh();
        }

        private void refresh() {
            CompoundTag state = state(pack);
            String species = state.getStringOr(SPECIES, "");
            var def = SlimefunItems.get(species);
            controls.setItem(BIND, def == null ? named(Items.PAPER, "Click here with a Cultivation seed")
                    : SlimefunItems.stack(species));
            controls.setItem(LEVEL, selector("Level", level));
            controls.setItem(SPEED, selector("Speed", speed));
            controls.setItem(STRENGTH, selector("Strength", strength));
            CultivationProfile profile = new CultivationProfile(level, speed, strength, true);
            int count = state.getCompoundOrEmpty(COUNTS).getIntOr(key(profile), 0);
            ItemStack output = count <= 0 ? named(Items.BARRIER, "No seeds of this profile") : profile.seed(species);
            var lore = new ArrayList<>(output.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            lore.add(Component.literal("Stored: " + count));
            if (count > 0) {
                lore.add(Component.literal("Click to withdraw one seed."));
            }
            output.set(DataComponents.LORE, new ItemLore(lore));
            controls.setItem(WITHDRAW, output);
        }

        @Override
        public boolean stillValid(Player player) {
            return player.getItemInHand(hand) == pack && pack.getCount() == 1
                    && !SlimefunItems.disabledFor(player.level().getServer(), ID);
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            if (!stillValid(player)) {
                return;
            }
            if (slot < 0 || slot >= SIZE) {
                super.clicked(slot, button, input, player);
                return;
            }
            if (input != ContainerInput.PICKUP || (button != 0 && button != 1)) {
                return;
            }
            int step = button == 0 ? 1 : -1;
            switch (slot) {
                case BIND -> bind(player);
                case LEVEL -> level = Math.clamp(level + step, 0, 10);
                case SPEED -> speed = Math.clamp(speed + step, 0, 10);
                case STRENGTH -> strength = Math.clamp(strength + step, 0, 10);
                case WITHDRAW -> withdraw(player);
                default -> { return; }
            }
            refresh();
        }

        private void bind(Player player) {
            String species = SlimefunItems.idOf(getCarried());
            if (!CultivationMechanics.isSeed(species)) {
                return;
            }
            CompoundTag state = state(pack);
            if (!state.getCompoundOrEmpty(COUNTS).isEmpty()) {
                player.sendSystemMessage(Component.literal("You must empty the pack before changing its seed type."));
                return;
            }
            state.putString(SPECIES, species);
            save(pack, state, inventory);
        }

        private void withdraw(Player player) {
            CompoundTag state = state(pack);
            CompoundTag counts = state.getCompoundOrEmpty(COUNTS);
            CultivationProfile profile = new CultivationProfile(level, speed, strength, true);
            String key = key(profile);
            int count = counts.getIntOr(key, 0);
            if (count < 1) {
                return;
            }
            ItemStack seed = profile.seed(state.getStringOr(SPECIES, ""));
            if ((inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(seed) < 0)
                    || !inventory.add(seed)) {
                player.sendSystemMessage(Component.literal("Your inventory is full."));
                return;
            }
            if (count == 1) {
                counts.remove(key);
            } else {
                counts.putInt(key, count - 1);
            }
            state.put(COUNTS, counts);
            save(pack, state, inventory);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canDragTo(Slot slot) {
            return slot.container != controls;
        }

        @Override
        public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
            return slot.container != controls;
        }

        private static ItemStack selector(String stat, int value) {
            ItemStack item = named(Items.PAPER, stat + ": " + value);
            item.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Left click: +1   Right click: -1"))));
            return item;
        }

        private static ItemStack named(Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            return stack;
        }
    }
}
