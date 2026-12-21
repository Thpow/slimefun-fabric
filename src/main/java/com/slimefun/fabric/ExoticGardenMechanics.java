package com.slimefun.fabric;

import com.google.gson.JsonObject;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ExoticGarden mechanics that do not fit the shared, generic item mechanics.
 *
 * <p>The Crook adds its source-defined 25% chance of an extra sapling when a
 * player breaks leaves. The chance is configured on the Crook item entry in
 * {@code exoticgarden.json}.
 */
public final class ExoticGardenMechanics implements ModInitializer {

    private static final String CROOK_ID = "CROOK";
    private static final String SAPLING_CHANCE_KEY = "sapling_chance";
    private static double saplingChance;

    @Override
    public void onInitialize() {
        loadConfiguration();
        // These addon-only handlers deliberately register from an existing
        // integrator-wired addon initializer.
        KitchenMechanics.register();
        new SlimeChemMechanics().onInitialize();
        if (saplingChance <= 0) {
            return;
        }

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)
                    || !(player instanceof ServerPlayer serverPlayer)
                    || !state.is(BlockTags.LEAVES)
                    || !Researches.isUnlocked(serverPlayer, CROOK_ID)
                    || !isHoldingCrook(serverPlayer)) {
                return;
            }

            if (serverLevel.getRandom().nextDouble() < saplingChance) {
                Item sapling = saplingFor(state);
                if (sapling != null) {
                    Block.popResource(serverLevel, pos, new ItemStack(sapling));
                }
            }
        });
    }

    private static void loadConfiguration() {
        saplingChance = 0;
        var definition = SlimefunData.items.get(CROOK_ID);
        if (definition == null || !definition.isJsonObject()) {
            return;
        }

        JsonObject item = definition.getAsJsonObject();
        if (!item.has("crook") || !item.get("crook").isJsonObject()) {
            return;
        }

        JsonObject crook = item.getAsJsonObject("crook");
        if (crook.has(SAPLING_CHANCE_KEY)) {
            saplingChance = Math.max(0, Math.min(1, crook.get(SAPLING_CHANCE_KEY).getAsDouble()));
        }
    }

    private static boolean isHoldingCrook(ServerPlayer player) {
        return CROOK_ID.equals(SlimefunItems.idOf(player.getMainHandItem()))
                || CROOK_ID.equals(SlimefunItems.idOf(player.getOffhandItem()));
    }

    private static Item saplingFor(BlockState leaves) {
        var blockId = BuiltInRegistries.BLOCK.getKey(leaves.getBlock());
        if (blockId == null) {
            return null;
        }

        String path = blockId.getPath();
        String saplingId;
        if ("mangrove_leaves".equals(path)) {
            saplingId = "mangrove_propagule";
        } else if ("azalea_leaves".equals(path) || "flowering_azalea_leaves".equals(path)) {
            saplingId = "azalea";
        } else if (path.endsWith("_leaves")) {
            saplingId = path.substring(0, path.length() - "_leaves".length()) + "_sapling";
        } else {
            return null;
        }

        Item sapling = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(saplingId));
        return sapling == Items.AIR ? null : sapling;
    }
}
