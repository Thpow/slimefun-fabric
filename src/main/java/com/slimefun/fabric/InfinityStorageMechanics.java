package com.slimefun.fabric;

import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * InfinityExpansion Storage Units and Storage Forge.
 * Ported from upstream StorageUnit and StorageForge implementation.
 */
public final class InfinityStorageMechanics implements ModInitializer {

    private static final Set<String> STORAGE_IDS = Set.of(
            "BASIC_STORAGE", "ADVANCED_STORAGE", "REINFORCED_STORAGE",
            "VOID_STORAGE", "INFINITY_STORAGE", "STORAGE_FORGE");

    private static final Map<String, Integer> STORAGE_CAPACITIES = Map.of(
            "BASIC_STORAGE", 4096,
            "ADVANCED_STORAGE", 16384,
            "REINFORCED_STORAGE", 65536,
            "VOID_STORAGE", 262144,
            "INFINITY_STORAGE", Integer.MAX_VALUE,
            "STORAGE_FORGE", 1024);

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(InfinityStorageMechanics::onUseBlock);
        PlayerBlockBreakEvents.AFTER.register(InfinityStorageMechanics::afterBreak);
    }

    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player, Level level, InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !STORAGE_IDS.contains(id)) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }

        String key = storageKey(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        var state = storage.machineState(key);

        ItemStack held = serverPlayer.getItemInHand(hand);
        int capacity = STORAGE_CAPACITIES.getOrDefault(id, 4096);

        if (!held.isEmpty()) {
            // Deposit
            String storedItemId = state.getString("stored_item").orElse("");
            String heldId = SlimefunItems.idOf(held);
            String itemKey = heldId != null ? heldId : held.getItem().getDescriptionId();

            if (storedItemId.isEmpty()) {
                state.putString("stored_item", itemKey);
                state.putInt("stored_item_is_sf", heldId != null ? 1 : 0);
                int count = held.getCount();
                state.putInt("stored_count", count);
                held.setCount(0);
                storage.touchMachines();
                serverPlayer.sendSystemMessage(Component.literal("Stored " + count + " items."));
                return InteractionResult.SUCCESS;
            } else if (storedItemId.equals(itemKey)) {
                int current = state.getIntOr("stored_count", 0);
                int add = held.getCount();
                int newCount = current + add;
                if (newCount > capacity) {
                    if ("VOID_STORAGE".equals(id)) {
                        newCount = capacity;
                        held.setCount(0);
                    } else {
                        int accepted = capacity - current;
                        newCount = capacity;
                        held.shrink(accepted);
                    }
                } else {
                    held.setCount(0);
                }
                state.putInt("stored_count", newCount);
                storage.touchMachines();
                serverPlayer.sendSystemMessage(Component.literal("Stored total: " + newCount));
                return InteractionResult.SUCCESS;
            } else {
                serverPlayer.sendSystemMessage(Component.literal("Storage unit already holds a different item type!"));
                return InteractionResult.FAIL;
            }
        } else {
            // Withdraw
            String storedItemId = state.getString("stored_item").orElse("");
            int current = state.getIntOr("stored_count", 0);
            if (storedItemId.isEmpty() || current <= 0) {
                serverPlayer.sendSystemMessage(Component.literal("Storage unit is empty."));
                return InteractionResult.SUCCESS;
            }

            int toWithdraw = Math.min(64, current);
            ItemStack out;
            if (state.getIntOr("stored_item_is_sf", 0) == 1) {
                out = SlimefunItems.stack(storedItemId);
            } else {
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(storedItemId.toLowerCase()));
                out = new ItemStack(item != null ? item : net.minecraft.world.item.Items.DIAMOND, toWithdraw);
            }
            if (!out.isEmpty()) {
                out.setCount(toWithdraw);
            }

            state.putInt("stored_count", current - toWithdraw);
            storage.touchMachines();

            if (!serverPlayer.getInventory().add(out)) {
                Block.popResource(level, pos.above(), out);
            }
            serverPlayer.sendSystemMessage(Component.literal("Withdrew " + toWithdraw + " items. Remaining: " + (current - toWithdraw)));
            return InteractionResult.SUCCESS;
        }
    }

    private static void afterBreak(Level level, net.minecraft.world.entity.player.Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        String key = storageKey(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
        storage.clearMachineState(key);
    }

    private static String storageKey(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
