package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * FluffyMachines Cargo Manipulator. Right-click copies a cargo node's channel
 * and filter configuration, left-click pastes it onto the same node type, and
 * sneak-right-click resets the node. Filter items are reference stacks but,
 * like upstream, pasting them consumes one matching item from the player's
 * inventory and clearing returns existing filter items.
 */
final class FluffyMachinesCargoManipulator {

    private record CopiedNode(String nodeType, CompoundTag state) {}
    private static final Map<UUID, CopiedNode> COPIES = new HashMap<>();

    private FluffyMachinesCargoManipulator() {}

    static boolean use(ServerPlayer player, ServerLevel level, BlockPos pos, boolean leftClick) {
        ItemStack held = player.getMainHandItem();
        if (!"CARGO_MANIPULATOR".equals(SlimefunItems.idOf(held))
                || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), "CARGO_MANIPULATOR")
                || !Researches.isUnlocked(player, "CARGO_MANIPULATOR")) {
            return false;
        }
        String nodeType = SlimefunBlocks.idAt(level, pos);
        if (!isNode(nodeType)) {
            return false;
        }
        if (leftClick) {
            paste(player, level, pos, nodeType);
        } else if (player.isShiftKeyDown()) {
            clear(player, level, pos, nodeType);
        } else {
            copy(player, level, pos, nodeType);
        }
        return true;
    }

    private static boolean isNode(String id) {
        return "CARGO_NODE_INPUT".equals(id) || "CARGO_NODE_OUTPUT".equals(id)
                || "CARGO_NODE_OUTPUT_ADVANCED".equals(id);
    }

    private static String nodeKey(ServerLevel level, BlockPos pos) {
        return "cargo:" + level.dimension().identifier().toString()
                + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static void copy(ServerPlayer player, ServerLevel level, BlockPos pos, String nodeType) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(nodeKey(level, pos)).copy();
        if ("CARGO_NODE_OUTPUT".equals(nodeType)) {
            // Upstream's simple output node has no 3x3 filter inventory.
            state.remove("filter");
        }
        COPIES.put(player.getUUID(), new CopiedNode(nodeType, state));
        player.sendSystemMessage(Component.literal("Your " + nodeType + " has been copied."));
        particles(level, pos, ParticleTypes.HAPPY_VILLAGER);
    }

    private static void paste(ServerPlayer player, ServerLevel level, BlockPos pos, String nodeType) {
        CopiedNode copied = COPIES.get(player.getUUID());
        if (copied == null) {
            player.sendSystemMessage(Component.literal("You have not copied a cargo node yet."));
            return;
        }
        if (!copied.nodeType().equals(nodeType)) {
            player.sendSystemMessage(Component.literal("Copied node type does not match this cargo node!"));
            particles(level, pos, ParticleTypes.ANGRY_VILLAGER);
            return;
        }

        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = nodeKey(level, pos);
        if (!"CARGO_NODE_OUTPUT".equals(nodeType)) {
            pasteFilters(player, storage.machineState(key), copied.state().getListOrEmpty("filter"));
        }
        storage.clearMachineState(key);
        CompoundTag target = storage.machineState(key);
        for (String name : copied.state().keySet()) {
            net.minecraft.nbt.Tag tag = copied.state().get(name);
            if (tag != null) {
                target.put(name, tag.copy());
            }
        }
        storage.touchMachines();
        player.sendSystemMessage(Component.literal("Your " + nodeType + " has been pasted."));
        particles(level, pos, ParticleTypes.HAPPY_VILLAGER);
    }

    private static void pasteFilters(ServerPlayer player, CompoundTag currentState, ListTag wanted) {
        ListTag current = currentState.getListOrEmpty("filter");
        for (int i = 0; i < 9; i++) {
            ItemStack want = i < wanted.size()
                    ? Electric.decodeStack(wanted.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            ItemStack cur = i < current.size()
                    ? Electric.decodeStack(current.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (!want.isEmpty() && ItemStack.isSameItemSameComponents(want, cur)) {
                continue;
            }
            if (!cur.isEmpty()) {
                giveOrDrop(player, cur);
            }
            writeFilter(current, i, ItemStack.EMPTY);
            if (!want.isEmpty()) {
                int slot = findMatching(player, want);
                if (slot < 0) {
                    player.sendSystemMessage(Component.literal("You do not have "
                            + want.getHoverName().getString() + ". Skipping this item."));
                    continue;
                }
                ItemStack consumed = player.getInventory().getItem(slot);
                ItemStack reference = consumed.copyWithCount(1);
                consumed.shrink(1);
                player.getInventory().setItem(slot, consumed.isEmpty() ? ItemStack.EMPTY : consumed);
                writeFilter(current, i, reference);
            }
        }
        currentState.put("filter", current);
    }

    private static void clear(ServerPlayer player, ServerLevel level, BlockPos pos, String nodeType) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineState(nodeKey(level, pos));
        if (!"CARGO_NODE_OUTPUT".equals(nodeType)) {
            ListTag filter = state.getListOrEmpty("filter");
            for (int i = 0; i < filter.size(); i++) {
                ItemStack stack = Electric.decodeStack(filter.getCompoundOrEmpty(i));
                if (!stack.isEmpty()) {
                    giveOrDrop(player, stack);
                }
            }
        }
        storage.clearMachineState(nodeKey(level, pos));
        CompoundTag reset = storage.machineState(nodeKey(level, pos));
        reset.putInt("channel", 0);
        if (!"CARGO_NODE_OUTPUT".equals(nodeType)) {
            reset.putString("filter_type", "whitelist");
            reset.putBoolean("filter_lore", true);
            reset.putInt("rr_index", 0);
            if ("CARGO_NODE_INPUT".equals(nodeType)) {
                reset.putBoolean("round_robin", false);
                reset.putBoolean("smart_fill", false);
            }
        }
        storage.touchMachines();
        player.sendSystemMessage(Component.literal("The selected Cargo Node has been cleared"));
        particles(level, pos, ParticleTypes.FLAME);
    }

    private static void writeFilter(ListTag filter, int index, ItemStack stack) {
        while (filter.size() <= index) {
            filter.add(Electric.encodeStack(ItemStack.EMPTY));
        }
        filter.set(index, Electric.encodeStack(stack));
    }

    private static int findMatching(ServerPlayer player, ItemStack want) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (!candidate.isEmpty() && ItemStack.isSameItemSameComponents(candidate, want)) {
                return i;
            }
        }
        return -1;
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack.copy())) {
            player.drop(stack.copy(), false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static void particles(ServerLevel level, BlockPos pos, net.minecraft.core.particles.SimpleParticleType type) {
        level.sendParticles(type, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                10, 0.25, 0.25, 0.25, 0.02);
    }
}
