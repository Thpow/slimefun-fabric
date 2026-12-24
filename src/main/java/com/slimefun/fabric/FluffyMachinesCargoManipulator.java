package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

final class FluffyMachinesCargoManipulator {
    private static final String ID = "CARGO_MANIPULATOR";
    private static final String INPUT = "CARGO_NODE_INPUT";
    private static final String OUTPUT = "CARGO_NODE_OUTPUT";
    private static final String ADVANCED = "CARGO_NODE_OUTPUT_ADVANCED";
    private record CopiedNode(String type, CompoundTag settings) {}
    private static final Map<UUID, CopiedNode> COPIES = new HashMap<>();

    private FluffyMachinesCargoManipulator() {}

    static void forget(ServerPlayer player) {
        COPIES.remove(player.getUUID());
    }

    static boolean use(ServerPlayer player, ServerLevel level, BlockPos pos, boolean paste) {
        if (player.isSpectator() || !ID.equals(SlimefunItems.idOf(player.getMainHandItem()))
                || !Addons.isEnabled("fluffymachines")
                || SlimefunItems.disabledFor(level.getServer(), ID)
                || !Researches.isUnlocked(player, ID)) {
            return false;
        }
        String type = SlimefunBlocks.idAt(level, pos);
        if ((!INPUT.equals(type) && !OUTPUT.equals(type) && !ADVANCED.equals(type))
                || !level.mayInteract(player, pos)) {
            return true;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = "cargo:" + level.dimension().identifier() + ";"
                + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        CompoundTag state = storage.machineState(key);
        if (paste) {
            if (paste(player, level, pos, type, state)) {
                storage.touchMachines();
            }
        } else if (player.isShiftKeyDown()) {
            if (!OUTPUT.equals(type)) {
                for (int i = 0; i < 9; i++) {
                    giveOrDrop(player, filterAt(state.getListOrEmpty("filter"), i));
                }
                state.remove("filter");
                state.putString("filter_type", "whitelist");
                state.putBoolean("filter_lore", true);
                state.putInt("rr_index", 0);
                if (INPUT.equals(type)) {
                    state.putBoolean("round_robin", false);
                    state.putBoolean("smart_fill", false);
                }
            }
            state.putInt("channel", 0);
            storage.touchMachines();
            feedback(player, level, pos, "The selected Cargo Node has been cleared.", ParticleTypes.FLAME);
        } else {
            COPIES.put(player.getUUID(), new CopiedNode(type, state.copy()));
            feedback(player, level, pos, "Your " + type + " has been copied.", ParticleTypes.HAPPY_VILLAGER);
        }
        return true;
    }

    private static boolean paste(ServerPlayer player, ServerLevel level, BlockPos pos, String type, CompoundTag state) {
        CopiedNode copied = COPIES.get(player.getUUID());
        if (copied == null) {
            player.sendSystemMessage(Component.literal("You have not copied a cargo node yet."));
            return false;
        }
        if (!type.equals(copied.type())) {
            feedback(player, level, pos, "Copied node type does not match this cargo node!",
                    ParticleTypes.ANGRY_VILLAGER);
            return false;
        }
        CompoundTag settings = copied.settings();
        state.putInt("channel", settings.getIntOr("channel", 0));
        if (!OUTPUT.equals(type)) {
            ListTag wanted = settings.getListOrEmpty("filter");
            ListTag current = state.getListOrEmpty("filter");
            ListTag result = new ListTag();
            for (int i = 0; i < 9; i++) {
                ItemStack existing = filterAt(current, i);
                ItemStack requested = filterAt(wanted, i);
                if (ItemStack.isSameItemSameComponents(existing, requested)) {
                    result.add(Electric.encodeStack(existing));
                    continue;
                }
                giveOrDrop(player, existing);
                result.add(Electric.encodeStack(takeFilter(player, requested)));
            }
            state.put("filter", result);
            state.putString("filter_type", settings.getStringOr("filter_type",
                    wanted.isEmpty() ? "blacklist" : "whitelist"));
            state.putBoolean("filter_lore", settings.getBooleanOr("filter_lore", true));
            state.putInt("rr_index", settings.getIntOr("rr_index", 0));
            if (INPUT.equals(type)) {
                state.putBoolean("round_robin", settings.getBooleanOr("round_robin", false));
                state.putBoolean("smart_fill", settings.getBooleanOr("smart_fill", false));
            }
        }
        feedback(player, level, pos, "Your " + type + " has been pasted.", ParticleTypes.HAPPY_VILLAGER);
        return true;
    }

    private static ItemStack filterAt(ListTag filter, int slot) {
        return Electric.decodeStack(filter.getCompoundOrEmpty(slot));
    }

    private static ItemStack takeFilter(ServerPlayer player, ItemStack wanted) {
        if (wanted.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (ItemStack.isSameItemSameComponents(inventory.getItem(i), wanted)) {
                return inventory.removeItem(i, 1);
            }
        }
        player.sendSystemMessage(Component.literal("You do not have "
                + wanted.getHoverName().getString() + ". Skipping this item."));
        return ItemStack.EMPTY;
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty()) {
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
    }

    private static void feedback(ServerPlayer player, ServerLevel level, BlockPos pos, String message,
            SimpleParticleType particle) {
        player.sendSystemMessage(Component.literal(message));
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                10, 0.25, 0.25, 0.25, 0.02);
    }
}
