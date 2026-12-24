package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * PrivateStorage addon: owner-locked virtual chests.
 *
 * <p>Upstream SlimefunChest semantics (privatestorage/SlimefunChest.java):
 * PRIVATE safes open only for the placer (owner uuid stored at placement) and
 * deny item transport; PUBLIC chests open for anyone. Sizes in rows of 9 by
 * material tier: wood 2, iron 3, gold 4, diamond 5, emerald 6, obsidian 4,
 * steel 5. Contents drop when the safe is broken; PRIVATE safes can only be
 * broken by their owner.
 *
 * <p>Deviations: inventories are virtual (the placed block stays a vanilla
 * skull), so hopper automation cannot reach either tier — upstream PUBLIC
 * chests expose slots to item transport. Explosion-proofing of obsidian/steel
 * safes is not implemented (no explosion hook); contents survive regardless
 * because they are stored outside the block.
 */
public final class PrivateStorageMechanics implements ModInitializer {

    private static final Map<String, Integer> ROWS = rows();
    private static final Map<String, SafeInventory> LIVE = new HashMap<>();
    private static Object cachedServer;

    private static Map<String, Integer> rows() {
        Map<String, Integer> map = new HashMap<>();
        for (String wood : new String[]{"OAK", "BIRCH", "SPRUCE", "JUNGLE", "ACACIA", "DARK_OAK"}) {
            map.put(wood, 2);
        }
        map.put("IRON", 3);
        map.put("GOLD", 4);
        map.put("GOLDEN", 4);
        map.put("DIAMOND", 5);
        map.put("EMERALD", 6);
        map.put("OBSIDIAN", 4);
        map.put("STEEL", 5);
        return map;
    }

    private record Safe(boolean priv, int rows, String inventoryKey) {
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
            BlockPos pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);
            Safe safe = parse(id, level, pos);
            if (safe == null) {
                return InteractionResult.PASS;
            }
            ServerLevel serverLevel = (ServerLevel) level;
            SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
            String dim = dimKey(serverLevel);
            String owner = storage.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
            if (safe.priv() && !owner.isEmpty() && !owner.equals(serverPlayer.getUUID().toString())) {
                // upstream: only the owner may open a private safe
                serverPlayer.sendSystemMessage(
                        Component.literal("This safe can only be opened by its owner"));
                return InteractionResult.SUCCESS;
            }
            SafeInventory inventory = inventory(serverLevel, safe);
            var definition = SlimefunItems.get(id);
            Component title = definition == null ? Component.literal("Safe") : definition.name();
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (menuId, playerInventory, viewer) -> new ChestMenu(
                            menuType(safe.rows()), menuId, playerInventory, inventory, safe.rows()),
                    title));
            serverLevel.playSound(null, pos, net.minecraft.sounds.SoundEvents.CHEST_OPEN,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.6F);
            return InteractionResult.SUCCESS;
        });

        // upstream BlockBreakHandler: private safes only break for their owner;
        // contents scatter as drops either way
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide() || player == null) {
                return true;
            }
            String id = SlimefunBlocks.idAt(level, pos);
            Safe safe = parse(id, level, pos);
            if (safe == null) {
                return true;
            }
            if (safe.priv()) {
                String dim = dimKey(level);
                String owner = SlimefunStorage.get(level.getServer())
                        .blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                if (!owner.isEmpty() && !owner.equals(player.getUUID().toString())
                        && !player.isCreative()) {
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(
                                Component.literal("You cannot break another player's safe"));
                    }
                    return false;
                }
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
                return;
            }
            String key = inventoryKey(serverLevel, pos);
            SafeInventory inventory = LIVE.remove(key);
            dropContents(serverLevel, pos, key, inventory);
        });
    }

    private static void dropContents(ServerLevel level, BlockPos pos, String key, SafeInventory live) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        SimpleContainer contents = live != null ? live : new SimpleContainer(54);
        if (live == null) {
            ItemStack[] stored = new ItemStack[54];
            storage.readBlockInventory(key, stored);
            for (int i = 0; i < stored.length; i++) {
                if (stored[i] != null) {
                    contents.setItem(i, stored[i]);
                }
            }
        }
        boolean any = false;
        for (int slot = 0; slot < contents.getContainerSize(); slot++) {
            ItemStack stack = contents.getItem(slot);
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack.copy());
                any = true;
            }
        }
        if (any || live != null) {
            // overwrite the persisted inventory with emptiness so it cannot dupe
            storage.writeBlockInventory(key, new SimpleContainer(54));
        }
    }

    private static Safe parse(String id, net.minecraft.world.level.Level level, BlockPos pos) {
        if (id == null) {
            return null;
        }
        boolean priv = id.startsWith("PRIVATE_SAFE_");
        boolean pub = id.endsWith("_CHEST") && !id.contains("ENDER");
        if (!priv && !pub) {
            return null;
        }
        String material = priv
                ? id.substring("PRIVATE_SAFE_".length())
                : id.substring(0, id.length() - "_CHEST".length());
        Integer rows = ROWS.get(material);
        if (rows == null) {
            return null;
        }
        return new Safe(priv, rows, inventoryKey(level, pos));
    }

    private static String inventoryKey(net.minecraft.world.level.Level level, BlockPos pos) {
        return "privatestorage;" + dimKey(level) + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static String dimKey(net.minecraft.world.level.Level level) {
        return level.dimension().identifier().toString();
    }

    private static MenuType<?> menuType(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    private static SafeInventory inventory(ServerLevel level, Safe safe) {
        var server = level.getServer();
        if (cachedServer != server) {
            LIVE.clear();
            cachedServer = server;
        }
        return LIVE.computeIfAbsent(safe.inventoryKey(), key -> new SafeInventory(
                safe.rows() * 9, SlimefunStorage.get(server), key));
    }

    /** Live container mirroring ColoredEnderChests' persistence codec. */
    private static final class SafeInventory extends SimpleContainer {
        private final SlimefunStorage storage;
        private final String key;
        private boolean loaded;

        private SafeInventory(int size, SlimefunStorage storage, String key) {
            super(Math.max(size, 9));
            this.storage = storage;
            this.key = key;
            ItemStack[] contents = new ItemStack[54];
            storage.readBlockInventory(key, contents);
            for (int slot = 0; slot < Math.min(contents.length, getContainerSize()); slot++) {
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
