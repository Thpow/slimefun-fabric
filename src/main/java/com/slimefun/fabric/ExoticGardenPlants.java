package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Source-backed ExoticGarden grass-drop behavior. */
public final class ExoticGardenPlants implements ModInitializer {

    private static final double GRASS_DROP_CHANCE = 0.06;

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)
                    || player == null || player.isCreative()
                    || !state.is(Blocks.SHORT_GRASS)) {
                return;
            }

            List<Item> pool = grassDropPool();
            Item drop = chooseGrassDrop(serverLevel.getRandom(), pool);
            if (drop != null) {
                Block.popResource(serverLevel, pos, new ItemStack(drop));
            }
        });
    }

    /**
     * ExoticGarden's default config enables every registered entry in its
     * grass-drops map: vanilla seeds/saplings plus all addon bushes/saplings.
     */
    static List<Item> grassDropPool() {
        List<Item> pool = new ArrayList<>();
        pool.add(Items.WHEAT_SEEDS);
        pool.add(Items.PUMPKIN_SEEDS);
        pool.add(Items.MELON_SEEDS);
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String path = id.getPath();
            if (path.endsWith("_sapling") || "mangrove_propagule".equals(path)) {
                pool.add(item);
            }
        }
        pool.addAll(SlimefunData.items.entrySet().stream()
                .filter(entry -> isGrassDropItem(entry.getKey(), entry.getValue()))
                .map(entry -> SlimefunItems.get(entry.getKey()))
                .filter(java.util.Objects::nonNull)
                .map(SlimefunItems.SfItem::base)
                .toList());
        // Grass Seeds is registered as a non-block Slimefun item and is part
        // of ExoticGarden's grass-drops map as well.
        SlimefunItems.SfItem grassSeeds = SlimefunItems.get("GRASS_SEEDS");
        if (grassSeeds != null) {
            pool.add(grassSeeds.base());
        }
        return pool;
    }

    private static boolean isGrassDropItem(String id, com.google.gson.JsonElement definition) {
        if (!definition.isJsonObject()) {
            return false;
        }
        String pack = Addons.addonOfItem(id);
        if (!"exoticgarden".equals(pack)) {
            return false;
        }
        String base = definition.getAsJsonObject().has("base")
                ? definition.getAsJsonObject().get("base").getAsString() : "";
        return "OAK_SAPLING".equals(base);
    }

    /** Returns null on a failed 6% roll; otherwise uniformly chooses a pool entry. */
    static Item chooseGrassDrop(net.minecraft.util.RandomSource random, List<Item> pool) {
        if (pool.isEmpty() || random.nextDouble() >= GRASS_DROP_CHANCE) {
            return null;
        }
        return pool.get(random.nextInt(pool.size()));
    }
}
