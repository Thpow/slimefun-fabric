package com.slimefun.fabric.item;

import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Openable Slimefun backpacks whose contents persist server-side. */
public final class Backpacks {

    private static final String UUID_KEY = "backpack_uuid";

    /** @return the slot count if this Slimefun id is a backpack, else null. */
    public static Integer sizeOf(String sfId) {
        if (sfId == null || !SlimefunData.backpacks.has(sfId)) {
            return null;
        }
        return SlimefunData.backpacks.get(sfId).getAsInt();
    }

    public static String idOf(ItemStack stack) {
        return SlimefunItems.idOf(stack);
    }

    public static boolean open(ServerPlayer player, ItemStack stack) {
        String sfId = SlimefunItems.idOf(stack);
        Integer size = sizeOf(sfId);
        if (size == null) {
            return false;
        }
        SlimefunItems.SfItem def = SlimefunItems.get(sfId);
        UUID id = backpackId(stack);

        SimpleContainer container = load(player.level().getServer(), id, size);

        Component title = def != null ? def.name() : Component.literal("Backpack");
        player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, p) -> new BackpackMenu(
                        menuType(size), syncId, inventory, container, size / 9, id,
                        () -> save(player, id, container)),
                title));
        return true;
    }

    private static void save(ServerPlayer player, UUID id, SimpleContainer container) {
        SlimefunStorage.get(player.level().getServer()).writeBackpack(id, container);
    }

    /**
     * Loads the backpack contents bound to this stack into a container without
     * opening a menu (assigns a uuid on first use). Pair with
     * {@link #saveBackpack} after mutating.
     */
    public static SimpleContainer storage(ServerPlayer player, ItemStack stack) {
        Integer size = sizeOf(SlimefunItems.idOf(stack));
        if (size == null) {
            return null;
        }
        return load(player.level().getServer(), backpackId(stack), size);
    }

    public static SimpleContainer load(MinecraftServer server, UUID id, int size) {
        SimpleContainer container = new SimpleContainer(size);
        ItemStack[] contents = new ItemStack[size];
        SlimefunStorage.get(server).readBackpack(id, contents, size);
        for (int i = 0; i < size; i++) {
            if (contents[i] != null) {
                container.setItem(i, contents[i]);
            }
        }
        return container;
    }

    /** The id of a backpack that has been used before, else null. */
    public static UUID boundId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        String existing = data != null ? data.copyTag().getStringOr(UUID_KEY, "") : "";
        return existing.isEmpty() ? null : UUID.fromString(existing);
    }

    /** Whether a player is viewing this backpack; closing the menu overwrites its contents. */
    public static boolean isOpen(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayers().stream().anyMatch(
                p -> p.containerMenu instanceof BackpackMenu menu && menu.backpackId().equals(id));
    }

    /** Persists a container previously obtained via {@link #storage}. */
    public static void saveBackpack(ServerPlayer player, ItemStack stack, SimpleContainer container) {
        save(player, backpackId(stack), container);
    }

    /** Returns the persistent backpack id, assigning one on first use. */
    private static UUID backpackId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        UUID existing = boundId(stack);
        if (existing != null) {
            return existing;
        }
        UUID id = UUID.randomUUID();
        tag.putString(UUID_KEY, id.toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return id;
    }

    private static MenuType<?> menuType(int size) {
        return switch (size / 9) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    /** Ender Backpack -> the player's own ender chest. */
    public static void openEnder(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, p) -> new ChestMenu(
                        MenuType.GENERIC_9x3, syncId, inventory, player.getEnderChestInventory(), 3),
                Component.literal("Ender Backpack")));
    }

    /** Portable Dustbin -> a 27-slot container whose contents vanish on close. */
    public static void openDustbin(ServerPlayer player) {
        SimpleContainer trash = new SimpleContainer(27);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inventory, trash, 3) {
                    @Override
                    public void removed(Player pl) {
                        for (int i = 0; i < trash.getContainerSize(); i++) {
                            trash.setItem(i, ItemStack.EMPTY);
                        }
                        super.removed(pl);
                    }
                },
                Component.literal("Portable Dustbin")));
    }
}
