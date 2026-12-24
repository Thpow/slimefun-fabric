package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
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
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Passive SimpleMaterialGenerators addon behavior. This class is registered as
 * its own Fabric entrypoint so it remains independent of {@link Mechanics} and
 * {@link SlimefunMod}.
 *
 * <p>Generator progress is kept in SlimefunStorage's per-position machine state
 * and advanced once per Slimefun tick. The output stacks are ordinary vanilla items:
 * placed generators retain their vanilla block type and emitted items have no
 * Slimefun-only item data.
 */
public final class SimpleMaterialGeneratorsMechanics implements ModInitializer {

    private record Generator(int rate, Item output) {}

    private record Placed(ResourceKey<Level> dimension, BlockPos clicked, BlockPos adjacent, String id) {}

    private static final Map<String, Generator> GENERATORS = Map.of(
            "SMG_GENERATOR_COBBLESTONE", new Generator(4, Items.COBBLESTONE),
            "SMG_GENERATOR_STONE", new Generator(8, Items.STONE),
            "SMG_GENERATOR_SMOOTH_STONE", new Generator(12, Items.SMOOTH_STONE),
            "SMG_GENERATOR_GRAVEL", new Generator(6, Items.GRAVEL),
            "SMG_GENERATOR_SAND", new Generator(8, Items.SAND),
            "SMG_GENERATOR_GLASS", new Generator(12, Items.GLASS),
            "SMG_GENERATOR_NETHERRACK", new Generator(6, Items.NETHERRACK),
            "SMG_GENERATOR_SOUL_SAND", new Generator(8, Items.SOUL_SAND));

    private static final Set<String> ACTIVE_GENERATORS = new HashSet<>();
    private static final List<Placed> PENDING_PLACEMENTS = new ArrayList<>();
    private static final Map<String, BlockPos> POSITIONS = new HashMap<>();
    private static final String MULTIBLOCK_ID = "SMG_GENERATOR_MULTIBLOCK";
    private static final String PROGRESS_KEY = "smg_progress";
    private static MinecraftServer initializedServer;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }

            String id = SlimefunItems.idOf(player.getItemInHand(hand));
            if (MULTIBLOCK_ID.equals(id)) {
                return rejectDummy(player);
            }
            if (id != null && GENERATORS.containsKey(id)) {
                PENDING_PLACEMENTS.add(new Placed(
                        level.dimension(),
                        hit.getBlockPos().immutable(),
                        hit.getBlockPos().relative(hit.getDirection()).immutable(),
                        id));
            }
            return InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide()
                    && MULTIBLOCK_ID.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
                return rejectDummy(player);
            }
            return InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String key = key(level.dimension().identifier().toString(), pos);
                ACTIVE_GENERATORS.remove(key);
                POSITIONS.remove(key);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(SimpleMaterialGeneratorsMechanics::tick);
    }

    private static InteractionResult rejectDummy(Player player) {
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Psst, this Item is just a dummy. You need to place the actual generator down."));
            // The client has already predicted the placement.
            serverPlayer.containerMenu.sendAllDataToRemote();
        }
        return InteractionResult.FAIL;
    }

    private static void tick(MinecraftServer server) {
        initializeExistingGenerators(server);
        resolvePlacements(server);
        if (server.getTickCount() % Electric.TICK_INTERVAL != 0) {
            return;
        }

        for (String key : new ArrayList<>(ACTIVE_GENERATORS)) {
            BlockPos pos = POSITIONS.get(key);
            if (pos == null) {
                ACTIVE_GENERATORS.remove(key);
                continue;
            }

            String[] parts = key.split(";", 4);
            if (parts.length != 4) {
                ACTIVE_GENERATORS.remove(key);
                POSITIONS.remove(key);
                continue;
            }
            ServerLevel level;
            try {
                ResourceKey<Level> dimension =
                        ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0]));
                level = server.getLevel(dimension);
            } catch (IllegalArgumentException exception) {
                ACTIVE_GENERATORS.remove(key);
                POSITIONS.remove(key);
                SlimefunStorage.get(server).clearMachineState(key);
                continue;
            }
            if (level == null || !level.hasChunkAt(pos)) {
                continue;
            }

            String id = SlimefunBlocks.idAt(level, pos);
            Generator generator = id == null ? null : GENERATORS.get(id);
            if (generator == null) {
                ACTIVE_GENERATORS.remove(key);
                POSITIONS.remove(key);
                SlimefunStorage.get(server).clearMachineState(key);
                continue;
            }

            BlockPos chestPos = pos.above();
            if (!level.getBlockState(chestPos).is(Blocks.CHEST)) {
                continue;
            }
            var chestState = level.getBlockState(chestPos);
            Container inventory = ChestBlock.getContainer(
                    (ChestBlock) chestState.getBlock(), chestState, level, chestPos, true);
            if (inventory == null || !hasEmptySlot(inventory)) {
                continue;
            }

            SlimefunStorage storage = SlimefunStorage.get(server);
            var machineState = storage.machineState(key);
            int progress = machineState.getIntOr(PROGRESS_KEY, 0);
            if (progress >= generator.rate()) {
                // Commit the reset before touching the chest. On an interrupted
                // save this favors a lost item over a duplicated output.
                machineState.putInt(PROGRESS_KEY, 0);
                storage.touchMachines();
                insertOne(inventory, new ItemStack(generator.output()));
            } else {
                machineState.putInt(PROGRESS_KEY, progress + 1);
                storage.touchMachines();
            }
        }
    }

    private static void initializeExistingGenerators(MinecraftServer server) {
        if (initializedServer == server) {
            return;
        }
        initializedServer = server;
        ACTIVE_GENERATORS.clear();
        POSITIONS.clear();
        PENDING_PLACEMENTS.clear();
        for (Map.Entry<String, String> entry : SlimefunStorage.get(server).blockMap().entrySet()) {
            if (GENERATORS.containsKey(entry.getValue())) {
                add(entry.getKey());
            }
        }
    }

    private static void resolvePlacements(MinecraftServer server) {
        if (PENDING_PLACEMENTS.isEmpty()) {
            return;
        }
        for (Placed placement : PENDING_PLACEMENTS) {
            ServerLevel level = server.getLevel(placement.dimension());
            if (level == null) {
                continue;
            }
            for (BlockPos pos : List.of(placement.clicked(), placement.adjacent())) {
                if (placement.id().equals(SlimefunBlocks.idAt(level, pos))) {
                    add(key(placement.dimension().identifier().toString(), pos));
                    break;
                }
            }
        }
        PENDING_PLACEMENTS.clear();
    }

    private static boolean hasEmptySlot(Container inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Mirrors Bukkit Inventory.addItem for one vanilla stack. */
    private static void insertOne(Container inventory, ItemStack output) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (!current.isEmpty()
                    && ItemStack.isSameItemSameComponents(current, output)
                    && current.getCount() < current.getMaxStackSize()) {
                current.grow(1);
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
            ACTIVE_GENERATORS.add(key);
            POSITIONS.put(key, pos);
        } catch (NumberFormatException ignored) {
            // Ignore malformed saved block keys rather than preventing startup.
        }
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
