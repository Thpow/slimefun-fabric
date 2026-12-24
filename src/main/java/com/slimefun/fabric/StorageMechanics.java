package com.slimefun.fabric;

import java.util.Set;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

/** Runtime storage and protection for PrivateStorage's placeable chest items. */
public final class StorageMechanics {

    private static final Set<String> PUBLIC_CHESTS = Set.of(
            "OAK_CHEST", "BIRCH_CHEST", "SPRUCE_CHEST", "JUNGLE_CHEST", "ACACIA_CHEST",
            "DARK_OAK_CHEST", "IRON_CHEST", "GOLDEN_CHEST", "DIAMOND_CHEST", "EMERALD_CHEST",
            "OBSIDIAN_CHEST", "STEEL_CHEST");

    private StorageMechanics() {}

    public static void register() {
        UseBlockCallback.EVENT.register(StorageMechanics::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(StorageMechanics::beforeBreak);
        PlayerBlockBreakEvents.AFTER.register(StorageMechanics::afterBreak);
    }

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        int size = sizeOf(id);
        if (size == 0) {
            return InteractionResult.PASS;
        }
        if (isPrivate(id) && !owns(player, level, pos)) {
            player.sendSystemMessage(Component.literal("This safe belongs to someone else."));
            return InteractionResult.FAIL;
        }
        open(serverPlayer, level, pos, id, size);
        return InteractionResult.SUCCESS;
    }

    private static boolean beforeBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (!isPrivate(id) || owns(player, level, pos)) {
            return true;
        }
        player.sendSystemMessage(Component.literal("This safe belongs to someone else."));
        return false;
    }

    private static void afterBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        String id = SlimefunBlocks.idAt(level, pos);
        int size = sizeOf(id);
        if (size == 0 || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        String key = storageKey(level, pos);
        ItemStack[] items = new ItemStack[size];
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        storage.readBlockInventory(key, items);
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty()) {
                Block.popResource(level, pos, item);
            }
        }
        storage.deleteBlockInventory(key);
    }

    private static void open(ServerPlayer player, Level level, BlockPos pos, String id, int size) {
        String key = storageKey(level, pos);
        SimpleContainer container = new SimpleContainer(size);
        ItemStack[] contents = new ItemStack[size];
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        storage.readBlockInventory(key, contents);
        for (int i = 0; i < size; i++) {
            if (contents[i] != null) {
                container.setItem(i, contents[i]);
            }
        }
        int rows = size / 9;
        var def = SlimefunItems.get(id);
        Component title = def != null ? def.name() : Component.literal(id);
        player.openMenu(new SimpleMenuProvider(
                (syncId, inventory, viewer) -> new StorageMenu(
                        menuType(rows), syncId, inventory, container, rows,
                        () -> storage.writeBlockInventory(key, container)),
                title));
    }

    private static boolean owns(Player player, Level level, BlockPos pos) {
        String owner = SlimefunStorage.get(level.getServer()).blockOwner(
                level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
        return owner.equals(player.getUUID().toString());
    }

    private static boolean isPrivate(String id) {
        return id != null && id.startsWith("PRIVATE_SAFE_");
    }

    private static String storageKey(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static int sizeOf(String id) {
        if (id == null || !(id.startsWith("PRIVATE_SAFE_") || PUBLIC_CHESTS.contains(id))) {
            return 0;
        }
        if (id.endsWith("_OAK") || id.endsWith("_BIRCH") || id.endsWith("_SPRUCE")
                || id.endsWith("_JUNGLE") || id.endsWith("_ACACIA")
                || id.endsWith("_DARK_OAK") || id.equals("OAK_CHEST")
                || id.equals("BIRCH_CHEST") || id.equals("SPRUCE_CHEST")
                || id.equals("JUNGLE_CHEST") || id.equals("ACACIA_CHEST")
                || id.equals("DARK_OAK_CHEST")) {
            return 18;
        }
        if (id.endsWith("_IRON") || id.equals("IRON_CHEST")) {
            return 27;
        }
        if (id.endsWith("_GOLD") || id.equals("GOLDEN_CHEST")
                || id.endsWith("_OBSIDIAN") || id.equals("OBSIDIAN_CHEST")) {
            return 36;
        }
        if (id.endsWith("_DIAMOND") || id.equals("DIAMOND_CHEST")
                || id.endsWith("_STEEL") || id.equals("STEEL_CHEST")) {
            return 45;
        }
        if (id.endsWith("_EMERALD") || id.equals("EMERALD_CHEST")) {
            return 54;
        }
        return 0;
    }

    private static MenuType<?> menuType(int rows) {
        return switch (rows) {
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    private static final class StorageMenu extends ChestMenu {
        private final Runnable onClose;

        private StorageMenu(MenuType<?> type, int syncId, net.minecraft.world.entity.player.Inventory inventory,
                Container container, int rows, Runnable onClose) {
            super(type, syncId, inventory, container, rows);
            this.onClose = onClose;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            onClose.run();
        }
    }
}
