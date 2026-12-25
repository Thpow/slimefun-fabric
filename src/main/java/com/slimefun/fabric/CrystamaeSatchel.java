package com.slimefun.fabric;

import com.slimefun.fabric.item.Backpacks;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

public final class CrystamaeSatchel {
    private static final String DATA = "crystamae_satchel";
    private static final String STACKED = "You have stacked Crystamae Satchels. They will not work until unstacked.";
    private static final String[] ROWS = {"UNIQUE", "COMMON", "UNCOMMON", "RARE", "EPIC", "MYTHICAL"};
    private static final int[] DUST_COLORS = {
        0xba0000, 0xba5d00, 0xe5e81a, 0x24e81a, 0x201ae8, 0x701ae8, 0xffffff, 0x222222, 0x4d4aa8
    };

    private CrystamaeSatchel() {}

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
    }

    private static int tier(String id) {
        if (id == null || !id.startsWith("CRY_SATCHEL_") || id.length() != "CRY_SATCHEL_1".length()) {
            return 0;
        }
        int tier = id.charAt(id.length() - 1) - '0';
        return tier >= 1 && tier <= ROWS.length ? tier : 0;
    }

    private static int tier(Player player, ItemStack satchel) {
        String id = SlimefunItems.idOf(satchel);
        int tier = tier(id);
        return tier != 0 && !SlimefunItems.disabledFor(player.level().getServer(), id) ? tier : 0;
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator()
                || !Addons.isEnabled("crystamaehistoria")) {
            return InteractionResult.PASS;
        }
        ItemStack satchel = player.getItemInHand(hand);
        int tier = tier(player, satchel);
        if (tier == 0) {
            return InteractionResult.PASS;
        }
        if (satchel.getCount() != 1) {
            player.sendSystemMessage(Component.literal(STACKED));
            return InteractionResult.CONSUME;
        }
        if (contents(satchel) == null) {
            recoverLegacyContents(serverPlayer, satchel, tier);
            player.sendSystemMessage(Component.literal("Satchel is new, setting up"));
            save(satchel, new CompoundTag());
            player.getInventory().setChanged();
        }
        player.openMenu(new SimpleMenuProvider((sync, inv, p) ->
                new SatchelMenu(sync, inv, new SimpleContainer(54), hand, satchel, tier),
                Component.literal("Crystamage Satchel - Tier " + tier)));
        return InteractionResult.CONSUME;
    }

    private static void recoverLegacyContents(ServerPlayer player, ItemStack satchel, int tier) {
        UUID id = Backpacks.boundId(satchel);
        if (id == null) {
            return;
        }
        var server = player.level().getServer();
        SimpleContainer legacy = Backpacks.load(server, id, tier * 9);
        for (int slot = 0; slot < legacy.getContainerSize(); slot++) {
            ItemStack stack = legacy.getItem(slot);
            if (!stack.isEmpty()) {
                player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
            }
        }
        SlimefunStorage.get(server).deleteBackpack(id);
    }

    public static boolean collect(Inventory inventory, ItemStack stack, ItemEntity entity) {
        if (!(inventory.player instanceof ServerPlayer player) || player.isSpectator()
                || !Addons.isEnabled("crystamaehistoria")) {
            return false;
        }
        String id = SlimefunItems.idOf(stack);
        var crystal = CrystamaeMachines.crystalPart(id);
        if (crystal == null) {
            return false;
        }
        int requiredTier = crystal.rarity() == ROWS.length - 1 ? 1 : crystal.rarity() + 2;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack satchel = inventory.getItem(i);
            int tier = tier(player, satchel);
            if (tier == 0) {
                continue;
            }
            if (satchel.getCount() != 1) {
                player.sendSystemMessage(Component.literal(STACKED));
                return false;
            }
            CompoundTag counts = contents(satchel);
            if (counts == null || tier < requiredTier) {
                player.sendSystemMessage(Component.literal(
                        "You have a Crystamae Satchel that has not yet been setup. Open the satchel first."));
                continue;
            }
            int stored = counts.getIntOr(id, 0);
            if (stored > Integer.MAX_VALUE - stack.getCount()) {
                continue;
            }
            counts.putInt(id, stored + stack.getCount());
            save(satchel, counts);
            inventory.setChanged();
            if (player.containerMenu instanceof SatchelMenu menu && menu.satchel == satchel) {
                menu.refresh();
            }
            player.level().sendParticles(new DustParticleOptions(DUST_COLORS[crystal.type()], 1),
                    entity.getX(), entity.getY(), entity.getZ(), 10, .4, .4, .4, 0);
            return true;
        }
        return false;
    }

    private static CompoundTag contents(ItemStack satchel) {
        var data = satchel.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag().getCompound(DATA).orElse(null);
    }

    static void preserveUpgradeContents(ItemStack input, ItemStack output) {
        int tier = tier(SlimefunItems.idOf(input));
        String outputId = SlimefunItems.idOf(output);
        if (tier == 0 || tier(outputId) != tier + 1) {
            return;
        }
        output.set(DataComponents.CUSTOM_DATA, input.get(DataComponents.CUSTOM_DATA));
        SlimefunItems.setId(output, outputId);
        CompoundTag counts = contents(output);
        if (counts != null) {
            save(output, counts);
        }
    }

    private static void save(ItemStack satchel, CompoundTag counts) {
        SlimefunItems.mergeData(satchel, tag -> tag.put(DATA, counts));
        satchel.set(DataComponents.MAX_STACK_SIZE, 1);
        long total = 0;
        for (String id : counts.keySet()) {
            total += counts.getIntOr(id, 0);
        }
        var lore = new ArrayList<>(SlimefunItems.stack(SlimefunItems.idOf(satchel))
                .getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(Component.literal("Stored: " + total + " crystals"));
        satchel.set(DataComponents.LORE, new ItemLore(lore));
    }

    private static final class SatchelMenu extends ChestMenu {
        private final Inventory inventory;
        private final SimpleContainer display;
        private final InteractionHand hand;
        private final ItemStack satchel;
        private final int tier;

        SatchelMenu(int sync, Inventory inventory, SimpleContainer display, InteractionHand hand,
                ItemStack satchel, int tier) {
            super(MenuType.GENERIC_9x6, sync, inventory, display, 6);
            this.inventory = inventory;
            this.display = display;
            this.hand = hand;
            this.satchel = satchel;
            this.tier = tier;
            for (int i = tier * 9; i < 54; i++) {
                ItemStack pane = new ItemStack(Items.STAINED_GLASS_PANE.black());
                pane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
                display.setItem(i, pane);
            }
            refresh();
        }

        private static String crystalId(int slot) {
            return "CRY_CRYSTAL_" + ROWS[slot / 9] + "_" + CrystamaeMachinesData.TYPES[slot % 9];
        }

        private void refresh() {
            CompoundTag counts = contents(satchel);
            for (int i = 0; i < tier * 9; i++) {
                String id = crystalId(i);
                ItemStack icon = SlimefunItems.stack(id);
                icon.set(DataComponents.LORE, new ItemLore(java.util.List.of(Component.empty(),
                        Component.literal("Amount: " + counts.getIntOr(id, 0)))));
                display.setItem(i, icon);
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return player.getItemInHand(hand) == satchel && satchel.getCount() == 1
                    && Addons.isEnabled("crystamaehistoria") && tier(player, satchel) == tier;
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            if (!stillValid(player) || slot < 0 || slot >= tier * 9
                    || (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE)
                    || inventory.getFreeSlot() == -1) {
                return;
            }
            String id = crystalId(slot);
            CompoundTag counts = contents(satchel);
            int stored = counts.getIntOr(id, 0);
            if (stored <= 0) {
                return;
            }
            ItemStack withdrawn = SlimefunItems.stack(id);
            int requested = input == ContainerInput.QUICK_MOVE ? Math.min(stored, withdrawn.getMaxStackSize()) : 1;
            withdrawn.setCount(requested);
            inventory.add(withdrawn);
            counts.putInt(id, stored - (requested - withdrawn.getCount()));
            save(satchel, counts);
            inventory.setChanged();
            refresh();
        }
    }
}
