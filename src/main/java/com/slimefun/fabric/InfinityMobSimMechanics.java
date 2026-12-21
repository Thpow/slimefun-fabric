package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/**
 * InfinityExpansion Mob Simulation Chambers, Data Infuser, and Data Cards.
 * Ported from upstream MobSimulationChamber and MobDataCard implementation.
 */
public final class InfinityMobSimMechanics implements ModInitializer {

    private record Placed(ResourceKey<Level> dimension, BlockPos clicked, BlockPos adjacent, String id) {}

    private static final Set<String> MOB_SIM_IDS = Set.of(
            "MOB_SIMULATION_CHAMBER", "DATA_INFUSER", "EMPTY_DATA_CARD",
            "ZOMBIE_DATA_CARD", "COW_DATA_CARD", "SKELETON_DATA_CARD",
            "CREEPER_DATA_CARD", "BLAZE_DATA_CARD", "ENDER_DRAGON_DATA_CARD");

    private static final Set<String> ACTIVE_CHAMBERS = new HashSet<>();
    private static final List<Placed> PENDING_PLACEMENTS = new ArrayList<>();
    private static final Map<String, BlockPos> POSITIONS = new HashMap<>();
    private static MinecraftServer initializedServer;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);
            if ("MOB_SIMULATION_CHAMBER".equals(id)) {
                String key = key(level.dimension().identifier().toString(), pos);
                SlimefunStorage storage = SlimefunStorage.get(level.getServer());
                var state = storage.machineState(key);
                int xp = state.getIntOr("xp", 0);
                if (xp > 0) {
                    sp.giveExperienceLevels(Math.max(1, xp / 10));
                    state.putInt("xp", 0);
                    storage.touchMachines();
                    level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0f, 1.0f);
                    sp.sendSystemMessage(Component.literal("Claimed simulation XP: " + xp));
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String key = key(level.dimension().identifier().toString(), pos);
                if ("MOB_SIMULATION_CHAMBER".equals(SlimefunBlocks.idAt(level, pos))) {
                    SlimefunStorage storage = SlimefunStorage.get(level.getServer());
                    int xp = storage.machineState(key).getIntOr("xp", 0);
                    if (xp > 0 && player instanceof ServerPlayer sp) {
                        sp.giveExperienceLevels(Math.max(1, xp / 10));
                    }
                }
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String key = key(level.dimension().identifier().toString(), pos);
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(InfinityMobSimMechanics::tick);
    }

    private static void tick(MinecraftServer server) {
        initializeExistingChambers(server);

        if (server.getTickCount() % 40 != 0) {
            return;
        }

        for (String key : new ArrayList<>(ACTIVE_CHAMBERS)) {
            BlockPos pos = POSITIONS.get(key);
            if (pos == null) {
                ACTIVE_CHAMBERS.remove(key);
                continue;
            }

            String[] parts = key.split(";", 4);
            if (parts.length != 4) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }
            ServerLevel level;
            try {
                ResourceKey<Level> dimension =
                        ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0]));
                level = server.getLevel(dimension);
            } catch (IllegalArgumentException exception) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }
            if (level == null || !level.hasChunkAt(pos)) {
                continue;
            }

            if (!"MOB_SIMULATION_CHAMBER".equals(SlimefunBlocks.idAt(level, pos))) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }

            SlimefunStorage storage = SlimefunStorage.get(server);
            var state = storage.machineState(key);
            int xp = state.getIntOr("xp", 0) + 5;
            state.putInt("xp", xp);
            storage.touchMachines();

            BlockPos chestPos = pos.above();
            if (level.getBlockState(chestPos).is(Blocks.CHEST)) {
                var chestState = level.getBlockState(chestPos);
                Container inventory = ChestBlock.getContainer(
                        (ChestBlock) chestState.getBlock(), chestState, level, chestPos, true);
                if (inventory != null && hasEmptySlot(inventory)) {
                    insertOne(inventory, new ItemStack(Items.ROTTEN_FLESH, 4));
                }
            } else {
                Block.popResource(level, pos.above(), new ItemStack(Items.ROTTEN_FLESH, 2));
            }
        }
    }

    private static void initializeExistingChambers(MinecraftServer server) {
        if (initializedServer == server) {
            return;
        }
        initializedServer = server;
        ACTIVE_CHAMBERS.clear();
        POSITIONS.clear();
        for (Map.Entry<String, String> entry : SlimefunStorage.get(server).blockMap().entrySet()) {
            if ("MOB_SIMULATION_CHAMBER".equals(entry.getValue())) {
                add(entry.getKey());
            }
        }
    }

    private static boolean hasEmptySlot(Container inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void insertOne(Container inventory, ItemStack output) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (!current.isEmpty()
                    && ItemStack.isSameItemSameComponents(current, output)
                    && current.getCount() + output.getCount() <= current.getMaxStackSize()) {
                current.grow(output.getCount());
                inventory.setChanged();
                return;
            }
        }

        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                inventory.setItem(slot, output);
                inventory.setChanged();
                return;
            }
        }
    }

    private static void add(String key) {
        String[] parts = key.split(";", 4);
        if (parts.length != 4) {
            return;
        }
        try {
            BlockPos pos = new BlockPos(
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            ACTIVE_CHAMBERS.add(key);
            POSITIONS.put(key, pos);
        } catch (NumberFormatException ignored) {}
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
