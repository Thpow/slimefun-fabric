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

    record Deposit(int stored, int remainingInput) {}

    // STORAGE_FORGE is NOT a unit — upstream it is the CraftingBlock machine the
    // units are crafted in. It lives in machineConfig (electric) instead.
    private static final Set<String> STORAGE_IDS = Set.of(
            "BASIC_STORAGE", "ADVANCED_STORAGE", "REINFORCED_STORAGE",
            "VOID_STORAGE", "INFINITY_STORAGE");

    private static final Map<String, Integer> STORAGE_CAPACITIES = new java.util.HashMap<>(Map.of(
            "BASIC_STORAGE", 6400,
            "ADVANCED_STORAGE", 25600,
            "REINFORCED_STORAGE", 102400,
            "VOID_STORAGE", 409600,
            "INFINITY_STORAGE", 1_600_000_000));

    static {
        // upstream networks NetworkQuantumStorage SIZES ladder, 8 tiers
        int[] quantumSizes = {4096, 32768, 262144, 2097152, 16777216, 134217728, 1073741824, Integer.MAX_VALUE};
        for (int i = 0; i < quantumSizes.length; i++) {
            STORAGE_CAPACITIES.put("NTW_QUANTUM_STORAGE_" + (i + 1), quantumSizes[i]);
        }
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(InfinityStorageMechanics::onUseBlock);
        PlayerBlockBreakEvents.AFTER.register(InfinityStorageMechanics::afterBreak);
    }

    /** package-visible for behavioral tests: any registered storage unit id. */
    static String anyStorageId() {
        return STORAGE_IDS.iterator().hasNext() ? STORAGE_IDS.iterator().next() : null;
    }

    /** package-visible for behavioral tests */
    static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player, Level level, InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !(STORAGE_IDS.contains(id) || id.startsWith("NTW_QUANTUM_STORAGE_"))) {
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

        // StorageCache exposes this toggle in the status slot on every unit.
        // Sneak-use is the compact interaction exposed by this port's block callback.
        if (serverPlayer.isShiftKeyDown()) {
            boolean voidExcess = state.getBooleanOr("void_excess", false);
            state.putBoolean("void_excess", !voidExcess);
            storage.touchMachines();
            serverPlayer.sendSystemMessage(Component.literal("Void excess: " + !voidExcess));
            return InteractionResult.SUCCESS;
        }

        if (!held.isEmpty()) {
            // Deposit
            String storedItemId = state.getString("stored_item").orElse("");
            String heldId = SlimefunItems.idOf(held);
            if (CultivationMechanics.isSeed(heldId) && CultivationProfile.explicitFromSeed(held) != null) {
                serverPlayer.sendSystemMessage(Component.literal("Storage units cannot store seeds with genetic profiles."));
                return InteractionResult.FAIL;
            }
            String itemKey = heldId != null ? heldId : BuiltInRegistries.ITEM.getKey(held.getItem()).toString();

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
                Deposit deposit = deposit(current, add, capacity, state.getBooleanOr("void_excess", false));
                state.putInt("stored_count", deposit.stored());
                held.setCount(deposit.remainingInput());
                storage.touchMachines();
                serverPlayer.sendSystemMessage(Component.literal("Stored total: " + deposit.stored()));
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
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(storedItemId));
                if (item == null) {
                    serverPlayer.sendSystemMessage(Component.literal("Stored item is no longer registered."));
                    return InteractionResult.FAIL;
                }
                out = new ItemStack(item, toWithdraw);
            }
            if (!out.isEmpty()) {
                out.setCount(toWithdraw);
            }

            int remaining = current - toWithdraw;
            state.putInt("stored_count", remaining);
            if (remaining == 0) {
                state.remove("stored_item");
                state.remove("stored_item_is_sf");
            }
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
        // Upstream transfers the contents onto the distinctive dropped storage item.
        // Keep the per-block state until the drop transfer hook is wired by the integrator.
    }

    /** Storage-unit contents ride the dropped item: machine-readable custom_data
     *  plus visible lore (AGENTS.md rule 1 — never hidden-only). Empty units drop clean. */
    public static void decorateDrop(net.minecraft.world.item.ItemStack drop, String id, net.minecraft.nbt.CompoundTag state) {
        if (!isStorageUnit(id) || state == null) {
            return;
        }
        String storedItem = state.getString("stored_item").orElse("");
        int count = state.getIntOr("stored_count", 0);
        if (storedItem.isEmpty() || count <= 0) {
            return;
        }
        // merge into existing custom_data — a wholesale replace wipes slimefun_id
        // and the placed unit never registers (round-26 item-loss blocker)
        var existing = drop.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        var custom = existing != null ? existing.copyTag() : new net.minecraft.nbt.CompoundTag();
        custom.putString("stored_item", storedItem);
        custom.putInt("stored_count", count);
        custom.putInt("stored_item_is_sf", state.getIntOr("stored_item_is_sf", 0));
        drop.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(custom));
        writeContentsLore(drop, storedItem, count);
    }

    /** Visible contents line — user-facing state must never live in hidden data alone. */
    public static void writeContentsLore(net.minecraft.world.item.ItemStack stack, String storedItem, int count) {
        String pretty = storedItem.contains(":") ? storedItem.substring(storedItem.indexOf(':') + 1) : storedItem;
        pretty = pretty.replace('_', ' ');
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                        net.minecraft.network.chat.Component.literal(
                                "§7Stored: §f" + count + " × " + pretty))));
    }

    /** Contents carried on a unit item, or null when empty/clean. */
    public static net.minecraft.nbt.CompoundTag contentsOf(net.minecraft.world.item.ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        var tag = data.copyTag();
        if (tag.getString("stored_item").orElse("").isEmpty()
                || tag.getIntOr("stored_count", 0) <= 0) {
            return null;
        }
        return tag;
    }

    public static boolean isStorageUnit(String id) {
        return id != null && (STORAGE_IDS.contains(id) || id.startsWith("NTW_QUANTUM_STORAGE_"));
    }

    private static String storageKey(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    static Deposit deposit(int stored, int incoming, int capacity, boolean voidExcess) {
        int room = Math.max(0, capacity - stored);
        int accepted = Math.min(room, incoming);
        return new Deposit(stored + accepted, voidExcess ? 0 : incoming - accepted);
    }
}
