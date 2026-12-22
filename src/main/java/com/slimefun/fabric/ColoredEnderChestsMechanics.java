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
            Items.WHITE_WOOL, Items.ORANGE_WOOL, Items.MAGENTA_WOOL, Items.LIGHT_BLUE_WOOL,
            Items.YELLOW_WOOL, Items.LIME_WOOL, Items.PINK_WOOL, Items.GRAY_WOOL,
            Items.LIGHT_GRAY_WOOL, Items.CYAN_WOOL, Items.PURPLE_WOOL, Items.BLUE_WOOL,
            Items.BROWN_WOOL, Items.GREEN_WOOL, Items.RED_WOOL, Items.BLACK_WOOL};

    private static final String INDICATOR_TAG = "colored_ender_chest_indicator";

    /**
     * Upstream ColorIndicator.updateIndicator: three small invisible armor
     * stands holding the chest's wools poke out of the chest. Vanilla clients
     * render equipment of invisible armor stands, so no hidden state is needed.
     * Spawned lazily on first open (upstream also refreshes in canOpen).
     */
    private static void updateIndicators(ServerLevel level, BlockPos pos, Chest chest) {
        removeIndicators(level, pos);
        Direction facing = level.getBlockState(pos).hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? level.getBlockState(pos).getValue(BlockStateProperties.HORIZONTAL_FACING)
                : Direction.SOUTH;
        // Upstream yaw mapping: SOUTH=0(+x), NORTH=180(-x), EAST=-90(-z), WEST=90(+z).
        int dx = switch (facing) {
            case SOUTH -> 1;
            case NORTH -> -1;
            default -> 0;
        };
        int dz = switch (facing) {
            case EAST -> -1;
            case WEST -> 1;
            default -> 0;
        };
        double baseX = pos.getX() + 0.5;
        double baseY = pos.getY() + 0.5 - 0.08;
        double baseZ = pos.getZ() + 0.5;
        int[] colors = {chest.first(), chest.second(), chest.third()};
        for (int i = 0; i < 3; i++) {
            ArmorStand stand = new ArmorStand(net.minecraft.world.entity.EntityTypes.ARMOR_STAND, level);
            stand.setPos(baseX + 0.275 * i * dx, baseY, baseZ + 0.275 * i * dz);
            stand.setInvisible(true);
            stand.setSilent(true);
            stand.setNoGravity(true);
            stand.setNoBasePlate(true);
            stand.setSmall(true);
            stand.setArms(true);
            stand.setRightArmPose(new net.minecraft.world.entity.HumanoidArm.ArmPose(
                    (float) Math.toRadians(345), 0F, 0F));
            stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new ItemStack(WOOLS[colors[i]]));
            float yaw = switch (facing) {
                case NORTH -> 180F;
                case WEST -> 90F;
                case EAST -> -90F;
                default -> 0F;
            };
            stand.setYRot(yaw);
            stand.addTag(INDICATOR_TAG);
            level.addFreshEntity(stand);
        }
    }

    /** Upstream ColorIndicator.removeIndicator: remove our tagged stands near the block. */
    private static void removeIndicators(ServerLevel level, BlockPos pos) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(pos).inflate(0.6);
        for (ArmorStand stand : level.getEntitiesOfClass(ArmorStand.class, box,
                e -> e.getTags().contains(INDICATOR_TAG))) {
            stand.discard();
        }
    }

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                || !(level instanceof ServerLevel serverLevel)) {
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
