package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

/**
 * FluffyMachines Dolly. Right-click a vanilla chest to pick up its contents;
 * right-click a placement surface to recreate it. Double chests are preserved
 * using upstream's right-hand placement rule and 500 ms anti-dupe cooldown.
 *
 * <p>Intentional vanilla-client deviation: upstream mutates the item material
 * between MINECART and CHEST_MINECART. Fabric server-side items cannot change
 * their visible base type, so this port keeps the minecart base and mirrors
 * empty/carrying state in visible lore while the contents themselves live in
 * custom_data.
 */
final class FluffyMachinesDolly {

    private static final int DELAY_MS = 500;
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();
    private static final String CARRYING = "dolly_carrying";
    private static final String DOUBLE = "dolly_double";
    private static final String CONTENTS = "dolly_contents";
    private static final String STATE_PREFIX = "Dolly: ";

    private FluffyMachinesDolly() {}

    static boolean use(ServerPlayer player, ServerLevel level, BlockHitResult hit) {
        ItemStack dolly = player.getMainHandItem();
        if (!"DOLLY".equals(SlimefunItems.idOf(dolly)) || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), "DOLLY")
                || !Researches.isUnlocked(player, "DOLLY")) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long last = COOLDOWNS.get(player.getUUID());
        if (last != null && now - last < DELAY_MS) {
            player.sendSystemMessage(Component.literal("Please wait before using the dolly again!"));
            return true;
        }
        COOLDOWNS.put(player.getUUID(), now);

        BlockPos clicked = hit.getBlockPos();
        if (SlimefunBlocks.idAt(level, clicked) != null) {
            return false;
        }
        if (level.getBlockState(clicked).is(Blocks.CHEST)) {
            pickupChest(player, level, clicked, dolly);
        } else if (isCarrying(dolly)) {
            placeChest(player, level, clicked.relative(hit.getDirection()), dolly);
        }
        return true;
    }

    private static void pickupChest(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack dolly) {
        if (isCarrying(dolly)) {
            player.sendSystemMessage(Component.literal("This dolly is already carrying a chest!"));
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock chestBlock)) {
            return;
        }
        Container inventory = ChestBlock.getContainer(chestBlock, state, level, pos, true);
        if (inventory == null) {
            return;
        }
        boolean doubleChest = inventory.getContainerSize() >= 54;
        ListTag contents = new ListTag();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            contents.add(Electric.encodeStack(inventory.getItem(i).copy()));
            inventory.setItem(i, ItemStack.EMPTY);
        }

        List<BlockPos> remove = new ArrayList<>();
        remove.add(pos);
        if (doubleChest && state.hasProperty(BlockStateProperties.CHEST_TYPE)
                && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) {
            remove.add(pos.relative(ChestBlock.getConnectedDirection(state)));
        }
        for (BlockPos chestPos : remove) {
            level.removeBlock(chestPos, false);
        }

        CompoundTag tag = tagOf(dolly);
        tag.putBoolean(CARRYING, true);
        tag.putBoolean(DOUBLE, doubleChest);
        tag.put(CONTENTS, contents);
        writeTag(dolly, tag);
        player.sendSystemMessage(Component.literal("You have picked up this chest"));
    }

    private static void placeChest(ServerPlayer player, ServerLevel level, BlockPos first, ItemStack dolly) {
        CompoundTag tag = tagOf(dolly);
        boolean doubleChest = tag.getBooleanOr(DOUBLE, false);
        Direction chestFace = player.getDirection().getOpposite();
        BlockPos second = doubleChest ? first.relative(rightOf(chestFace)) : first;
        if (!level.getBlockState(first).isAir() || (doubleChest && !level.getBlockState(second).isAir())) {
            player.sendSystemMessage(Component.literal("You can't fit your chest there!"));
            return;
        }

        var single = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, chestFace);
        level.setBlockAndUpdate(first, single);
        if (doubleChest) {
            level.setBlockAndUpdate(second, single);
            level.setBlockAndUpdate(first, single.setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT));
            level.setBlockAndUpdate(second, single.setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT));
        }

        ListTag contents = tag.getListOrEmpty(CONTENTS);
        if (doubleChest) {
            // Vanilla combined chests expose LEFT slots 0-26 before RIGHT
            // slots 27-53. Upstream makes the clicked placement the RIGHT half
            // and its right-hand neighbor the LEFT half.
            if (level.getBlockEntity(first) instanceof Container rightHalf) {
                for (int i = 27; i < Math.min(54, contents.size()); i++) {
                    rightHalf.setItem(i - 27, Electric.decodeStack(contents.getCompoundOrEmpty(i)));
                }
            }
            if (level.getBlockEntity(second) instanceof Container leftHalf) {
                for (int i = 0; i < Math.min(27, contents.size()); i++) {
                    leftHalf.setItem(i, Electric.decodeStack(contents.getCompoundOrEmpty(i)));
                }
            }
        } else if (level.getBlockEntity(first) instanceof Container inventory) {
            for (int i = 0; i < Math.min(27, contents.size()); i++) {
                inventory.setItem(i, Electric.decodeStack(contents.getCompoundOrEmpty(i)));
            }
        }

        tag.putBoolean(CARRYING, false);
        tag.putBoolean(DOUBLE, false);
        tag.remove(CONTENTS);
        writeTag(dolly, tag);
        player.sendSystemMessage(Component.literal("Chest has been placed"));
    }

    /** Upstream getRightBlock: NORTH→WEST, EAST→NORTH, SOUTH→EAST, WEST→SOUTH. */
    private static Direction rightOf(Direction facing) {
        return switch (facing) {
            case NORTH -> Direction.WEST;
            case EAST -> Direction.NORTH;
            case SOUTH -> Direction.EAST;
            case WEST -> Direction.SOUTH;
            default -> facing;
        };
    }

    private static boolean isCarrying(ItemStack stack) {
        return tagOf(stack).getBooleanOr(CARRYING, false);
    }

    private static CompoundTag tagOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    private static void writeTag(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        var lore = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.removeIf(line -> line.getString().startsWith(STATE_PREFIX));
        lore.add(Component.literal(STATE_PREFIX + (tag.getBooleanOr(CARRYING, false)
                ? "Carrying a chest" : "Empty")));
        stack.set(DataComponents.LORE, new ItemLore(lore));
    }
}
