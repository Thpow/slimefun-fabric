package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Handles DynaTech Auto Input and Auto Output upgrades on machines.
 */
public final class DynaTechAutomation {

    private static final String AUTO_INPUT = "DYNATECH_AUTO_INPUT_UPGRADE";
    private static final String AUTO_OUTPUT = "DYNATECH_AUTO_OUTPUT_UPGRADE";

    public static void register() {
        // Ticked via DynaTechMechanics end server tick.
    }

    public static boolean isUpgrade(String id) {
        return AUTO_INPUT.equals(id) || AUTO_OUTPUT.equals(id);
    }

    public static InteractionResult install(SlimefunStorage storage, String key, String targetId,
            String upgradeId, ItemStack held, Direction face) {
        CompoundTag state = storage.machineState(key);
        String upgrades = state.getStringOr("upgrades", "");
        String shortId = AUTO_INPUT.equals(upgradeId) ? "auto_input" : "auto_output";
        if (upgrades.contains(shortId)) {
            return InteractionResult.FAIL;
        }
        String faceStr = switch (face) {
            case UP -> "up";
            case DOWN -> "down";
            case NORTH -> "north";
            case SOUTH -> "south";
            case EAST -> "east";
            case WEST -> "west";
        };
        String entry = "{id:" + shortId + ",face:" + faceStr + "}";
        state.putString("upgrades", upgrades.isEmpty() ? entry : upgrades + "," + entry);
        storage.touchMachines();
        held.shrink(1);
        return InteractionResult.SUCCESS;
    }

    public static void tick(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        // iterate only blocks carrying machine state — the full-map scan both cost
        // O(all blocks) per tick and (worse) allocated+persisted empty state tags
        // for every stateless block via creating machineState()
        for (String key : storage.machineStateKeys()) {
            String id = blocks.get(key);
            if (id == null || !Addons.isEnabled("dynatech") || SlimefunItems.disabledFor(server, id)) {
                continue;
            }
            CompoundTag state = storage.machineStateOrNull(key);
            if (state == null) {
                continue;
            }
            String upgrades = state.getStringOr("upgrades", "");
            if (upgrades.isEmpty()) {
                continue;
            }
            ServerLevel level = levelFor(server, key);
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(key);
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            if (upgrades.contains("auto_input")) {
                tickAutoInput(storage, level, pos, state, parseFace(upgrades, "auto_input"));
            }
            if (upgrades.contains("auto_output")) {
                tickAutoOutput(storage, level, pos, state, parseFace(upgrades, "auto_output"));
            }
        }
    }

    private static Direction parseFace(String upgrades, String type) {
        int idx = upgrades.indexOf("{id:" + type);
        if (idx == -1) return Direction.UP;
        int faceIdx = upgrades.indexOf("face:", idx);
        if (faceIdx == -1) return Direction.UP;
        int endIdx = upgrades.indexOf("}", faceIdx);
        if (endIdx == -1) endIdx = upgrades.length();
        String f = upgrades.substring(faceIdx + 5, endIdx).trim();
        return switch (f) {
            case "down" -> Direction.DOWN;
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            default -> Direction.UP;
        };
    }

    private static void tickAutoInput(SlimefunStorage storage, ServerLevel level, BlockPos pos,
            CompoundTag state, Direction face) {
        BlockPos chestPos = pos.relative(face);
        BlockEntity be = level.getBlockEntity(chestPos);
        if (!(be instanceof ChestBlockEntity chest)) {
            return;
        }
        ListTag in = state.getListOrEmpty("in");
        boolean changed = false;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack chestStack = chest.getItem(i);
            if (chestStack.isEmpty()) {
                continue;
            }
            // Try inserting into machine input slots (0 to in.size()-1 or first 2 slots)
            for (int s = 0; s < Math.max(2, in.size()); s++) {
                ItemStack slotStack = s < in.size() ? Electric.decodeStack(in.getCompoundOrEmpty(s)) : ItemStack.EMPTY;
                if (slotStack.isEmpty()) {
                    ItemStack moved = chestStack.copyWithCount(1);
                    chestStack.shrink(1);
                    writeSlot(in, s, moved);
                    changed = true;
                    break;
                } else if (ItemStack.isSameItemSameComponents(slotStack, chestStack)
                        && slotStack.getCount() < slotStack.getMaxStackSize()
                        && chestStack.getCount() > 0) {
                    slotStack.grow(1);
                    chestStack.shrink(1);
                    writeSlot(in, s, slotStack);
                    changed = true;
                    break;
                }
            }
            if (chestStack.isEmpty()) {
                chest.setItem(i, ItemStack.EMPTY);
            }
        }
        if (changed) {
            state.put("in", in);
            chest.setChanged();
        }
    }

    private static void tickAutoOutput(SlimefunStorage storage, ServerLevel level, BlockPos pos,
            CompoundTag state, Direction face) {
        BlockPos chestPos = pos.relative(face);
        BlockEntity be = level.getBlockEntity(chestPos);
        if (!(be instanceof ChestBlockEntity chest)) {
            return;
        }
        ListTag out = state.getListOrEmpty("out");
        boolean changed = false;
        for (int i = 0; i < out.size(); i++) {
            ItemStack stack = Electric.decodeStack(out.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            // Try pushing into chest inventory
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack chestStack = chest.getItem(slot);
                if (chestStack.isEmpty()) {
                    chest.setItem(slot, stack.copy());
                    writeSlot(out, i, ItemStack.EMPTY);
                    changed = true;
                    break;
                } else if (ItemStack.isSameItemSameComponents(chestStack, stack)
                        && chestStack.getCount() + stack.getCount() <= chestStack.getMaxStackSize()) {
                    chestStack.grow(stack.getCount());
                    writeSlot(out, i, ItemStack.EMPTY);
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            state.put("out", out);
            chest.setChanged();
        }
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.contains(";") ? key.substring(0, key.indexOf(';')) : key;
        try {
            var dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(dim));
            return server.getLevel(dimension);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void writeSlot(ListTag list, int i, ItemStack stack) {
        while (list.size() <= i) {
            list.add(new CompoundTag());
        }
        list.set(i, Electric.encodeStack(stack));
    }
}
