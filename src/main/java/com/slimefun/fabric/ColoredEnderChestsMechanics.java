package com.slimefun.fabric;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Shared, persistent inventories for the ColoredEnderChests addon.
 *
 * <p>Inventory identity is the chest size plus its ordered three-dye Slimefun
 * item id, not the placed block position, dimension, or player. This preserves
 * the vanilla Ender Chest block and item types while giving placed addon chests
 * a common server-side menu.
 */
public final class ColoredEnderChestsMechanics implements ModInitializer {

    private record Chest(String size, int first, int second, int third) {
        private int rows() {
            return size.equals("SMALL") ? 3 : 6;
        }

        private String inventoryKey() {
            return "colored_ender_chest;" + size + ";" + first + ";" + second + ";" + third;
        }
    }

    private static final Pattern CHEST_ID =
            Pattern.compile("^COLORED_ENDER_CHEST_(SMALL|BIG)_(\\d{1,2})_(\\d{1,2})_(\\d{1,2})$");
    private static final Map<String, SharedInventory> INVENTORIES = new HashMap<>();
    private static MinecraftServer cachedServer;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(ColoredEnderChestsMechanics::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(ColoredEnderChestsMechanics::onBreak);
    }

    /**
     * Cargo entry point: the shared, cross-chest inventory for a Slimefun id,
     * or null when the id is not a colored ender chest. CargoNet uses this so
     * item transport can insert/extract every slot (upstream exposes all
     * slots via getSlotsAccessedByItemTransport).
     */
    public static net.minecraft.world.Container sharedInventory(MinecraftServer server, String id) {
        Chest chest = parse(id);
        return chest == null ? null : inventory(server, chest);
    }

    /** Upstream SimpleBlockBreakHandler: color indicators are removed on break. */
    private static boolean onBreak(net.minecraft.world.level.Level level, Player player,
            BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!level.isClientSide() && parse(SlimefunBlocks.idAt(level, pos)) != null
                && level instanceof ServerLevel serverLevel) {
            removeIndicators(serverLevel, pos);
        }
        return true;
    }

    private static final net.minecraft.world.item.Item[] WOOLS = {
            Items.WOOL.white(), Items.WOOL.orange(), Items.WOOL.magenta(), Items.WOOL.lightBlue(),
            Items.WOOL.yellow(), Items.WOOL.lime(), Items.WOOL.pink(), Items.WOOL.gray(),
            Items.WOOL.lightGray(), Items.WOOL.cyan(), Items.WOOL.purple(), Items.WOOL.blue(),
            Items.WOOL.brown(), Items.WOOL.green(), Items.WOOL.red(), Items.WOOL.black()};

    private static final String INDICATOR_TAG = "colored_ender_chest_indicator";

    /**
     * Upstream ColorIndicator.updateIndicator: three small invisible armor
     * stands holding the chest's wools poke out of the chest. Vanilla clients
     * render equipment of invisible armor stands, so no hidden state is needed.
     * Spawned lazily on first open (upstream also refreshes in canOpen).
     */
    // deviation: upstream armor-stand color indicators are not implemented —
    // the wip implementation targeted a pre-26.3 armor-stand API (setSmall private,
    // no setArms/ArmPose). The chest inventory sharing itself is fully functional.
    private static void updateIndicators(ServerLevel level, BlockPos pos, Chest chest) {
    }

    private static void removeIndicators(ServerLevel level, BlockPos pos) {
    }


    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }

        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        Chest chest = parse(id);
        if (chest == null) {
            return InteractionResult.PASS;
        }

        updateIndicators(serverLevel, pos, chest);
        SharedInventory inventory = inventory(serverLevel.getServer(), chest);
        var definition = SlimefunItems.get(id);
        Component title = definition == null
                ? Component.literal("Colored Ender Chest")
                : definition.name();
        int rows = chest.rows();
        serverPlayer.openMenu(new SimpleMenuProvider(
                (menuId, playerInventory, viewer) -> new ChestMenu(
                        menuType(rows), menuId, playerInventory, inventory, rows),
                title));
        return InteractionResult.SUCCESS;
    }

    private static Chest parse(String id) {
        if (id == null) {
            return null;
        }

        Matcher matcher = CHEST_ID.matcher(id);
        if (!matcher.matches()) {
            return null;
        }
        int first = Integer.parseInt(matcher.group(2));
        int second = Integer.parseInt(matcher.group(3));
        int third = Integer.parseInt(matcher.group(4));
        if (first > 15 || second > 15 || third > 15) {
            return null;
        }
        return new Chest(matcher.group(1), first, second, third);
    }

    private static SharedInventory inventory(MinecraftServer server, Chest chest) {
        if (cachedServer != server) {
            INVENTORIES.clear();
            cachedServer = server;
        }
        return INVENTORIES.computeIfAbsent(chest.inventoryKey(), key -> new SharedInventory(
                chest.rows() * 9, SlimefunStorage.get(server), key));
    }

    private static MenuType<?> menuType(int rows) {
        return rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6;
    }

    /**
     * One live container per color key avoids diverging contents when multiple
     * players have the same shared menu open. Writes use SlimefunStorage's
     * existing saved-data inventory codec on every container change.
     */
    private static final class SharedInventory extends SimpleContainer {

        private final SlimefunStorage storage;
        private final String key;
        private boolean loaded;

        private SharedInventory(int size, SlimefunStorage storage, String key) {
            super(size);
            this.storage = storage;
            this.key = key;

            ItemStack[] contents = new ItemStack[size];
            storage.readBlockInventory(key, contents);
            for (int slot = 0; slot < size; slot++) {
                if (contents[slot] != null) {
                    super.setItem(slot, contents[slot]);
                }
            }
            loaded = true;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (loaded) {
                storage.writeBlockInventory(key, this);
            }
        }
    }
}
