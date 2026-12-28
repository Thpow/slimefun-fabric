package com.slimefun.fabric;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class ExoticGardenPlants implements ModInitializer {
    private record Crop(String produce, int count, long growTicks, boolean doublePlant, Set<Block> soil) {
        boolean hasSoil(ServerLevel level, BlockPos pos) {
            return soil.contains(level.getBlockState(pos.below()).getBlock());
        }

        BlockState matureBase(ResolvableProfile profile) {
            return doublePlant || profile == null
                    ? Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
                    : Blocks.PLAYER_HEAD.defaultBlockState();
        }
    }

    private static final Map<String, Crop> CROPS = new HashMap<>();

    @Override
    public void onInitialize() {
        CROPS.clear();
        for (var entry : SlimefunData.items.entrySet()) {
            String id = entry.getKey();
            if (!"exoticgarden".equals(Addons.addonOfItem(id))
                    || !(id.endsWith("_BUSH") || id.endsWith("_PLANT"))) {
                continue;
            }
            var plant = entry.getValue().getAsJsonObject().getAsJsonObject("plant");
            if (plant != null && plant.has("harvest")) {
                Set<Block> soil = new HashSet<>();
                for (var name : plant.getAsJsonArray("on")) {
                    Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name.getAsString()));
                    if (block != null && block != Blocks.AIR) {
                        soil.add(block);
                    }
                }
                CROPS.put(id, new Crop(plant.get("harvest").getAsString(),
                        plant.has("harvest_count") ? plant.get("harvest_count").getAsInt() : 1,
                        (plant.has("grow_seconds") ? plant.get("grow_seconds").getAsInt() : 300) * 20L,
                        switch (id) {
                            case "TEA_LEAF_BUSH", "CURRY_LEAF_BUSH", "CILANTRO_BUSH",
                                    "BLACK_PEPPER_BUSH", "CORN_BUSH", "PINEAPPLE_BUSH",
                                    "RED_BELL_PEPPER_BUSH" -> true;
                            default -> id.endsWith("_PLANT");
                        }, Set.copyOf(soil)));
            }
        }
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(level instanceof ServerLevel serverLevel) || hand != InteractionHand.MAIN_HAND
                    || player.isShiftKeyDown() || player.getItemInHand(hand).is(Items.BONE_MEAL)) {
                return InteractionResult.PASS;
            }
            return harvest(serverLevel, hit.getBlockPos(), player)
                    ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
            if (!(level instanceof ServerLevel serverLevel)) {
                return true;
            }
            if (harvest(serverLevel, pos, player)) {
                return false;
            }
            String id = SlimefunBlocks.idAt(level, pos);
            if (isUpperHalf(serverLevel, pos, id)) {
                removeTrackedPlantBlock(serverLevel, pos);
                return false;
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) {
                return;
            }
            var storage = SlimefunStorage.get(server);
            for (var entry : CROPS.entrySet()) {
                for (String key : storage.keysWithId(entry.getKey())) {
                    String[] parts = key.split(";", 4);
                    for (ServerLevel level : server.getAllLevels()) {
                        if (!level.dimension().identifier().toString().equals(parts[0])) {
                            continue;
                        }
                        BlockPos pos = new BlockPos(Integer.parseInt(parts[1]),
                                Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                        if (!level.isLoaded(pos)) {
                            break;
                        }
                        BlockState state = level.getBlockState(pos);
                        if (state.is(BlockTags.SAPLINGS) || (state.is(Blocks.OAK_LEAVES)
                                && !plantState(level, pos).getBooleanOr("ripe", false))) {
                            CompoundTag timer = plantState(level, pos);
                            if (!timer.contains("t")) {
                                timer.putLong("t", level.getGameTime());
                                storage.touchMachines();
                            }
                            if (level.getGameTime() - timer.getLongOr("t", level.getGameTime())
                                    >= entry.getValue().growTicks()) {
                                mature(level, pos, entry.getKey());
                            }
                        }
                        break;
                    }
                }
            }
        });
    }

    public static boolean isCrop(String id) {
        return id != null && CROPS.containsKey(id);
    }

    public static boolean isUpperHalf(ServerLevel level, BlockPos pos, String id) {
        Crop crop = id == null ? null : CROPS.get(id);
        if (crop == null || !crop.doublePlant() || !level.getBlockState(pos).is(Blocks.PLAYER_HEAD)) {
            return false;
        }
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineStateOrNull(plantKey(level, pos));
        return state != null && state.getBooleanOr("upper", false);
    }

    public static boolean mature(ServerLevel level, BlockPos pos, String id) {
        Crop crop = CROPS.get(id);
        if (crop == null) {
            return false;
        }
        if (!crop.hasSoil(level, pos)) {
            if (id.equals(SlimefunBlocks.idAt(level, pos))) {
                removeTrackedPlantBlock(level, pos);
                Block.popResource(level, pos, SlimefunItems.stack(id));
            }
            return false;
        }
        BlockPos top = pos.above();
        if (crop.doublePlant() && (!level.getBlockState(top).isAir()
                || SlimefunBlocks.idAt(level, top) != null)) {
            return false;
        }
        var produce = SlimefunItems.get(crop.produce());
        ResolvableProfile profile = produce == null || produce.texture() == null
                ? null : SlimefunItems.headProfile(produce.texture());
        BlockState base = crop.matureBase(profile);
        if (crop.doublePlant()) {
            level.setBlockAndUpdate(pos, base);
            placeHead(level, top, profile);
            SlimefunBlocks.recordPlacement(level, top, id, null);
            CompoundTag upper = plantState(level, top);
            upper.putBoolean("upper", true);
        } else if (base.is(Blocks.PLAYER_HEAD)) {
            placeHead(level, pos, profile);
        } else {
            level.setBlockAndUpdate(pos, base);
        }
        plantState(level, pos).putBoolean("ripe", true);
        SlimefunStorage.get(level.getServer()).touchMachines();
        return true;
    }

    private static void placeHead(ServerLevel level, BlockPos pos, ResolvableProfile profile) {
        BlockState head = Blocks.PLAYER_HEAD.defaultBlockState();
        level.setBlockAndUpdate(pos, head);
        if (profile != null && level.getBlockEntity(pos) instanceof SkullBlockEntity skull) {
            ItemStack visual = new ItemStack(Items.PLAYER_HEAD);
            visual.set(DataComponents.PROFILE, profile);
            skull.applyComponentsFromItemStack(visual);
            skull.setChanged();
            level.sendBlockUpdated(pos, head, head, 3);
        }
    }

    private static boolean harvest(ServerLevel level, BlockPos clicked) {
        return harvest(level, clicked, null);
    }

    /** A ripe crop at {@code clicked} (or its root below), or null. */
    private record RipeCrop(Crop crop, String id, BlockPos root) {}

    private static RipeCrop ripeCropAt(ServerLevel level, BlockPos clicked) {
        String id = SlimefunBlocks.idAt(level, clicked);
        Crop crop = id == null ? null : CROPS.get(id);
        if (crop == null) {
            return null;
        }
        BlockPos root = isUpperHalf(level, clicked, id) ? clicked.below() : clicked;
        if (!id.equals(SlimefunBlocks.idAt(level, root))) {
            return null;
        }
        CompoundTag state = plantState(level, root);
        if (!state.getBooleanOr("ripe", false)
                || !(level.getBlockState(root).is(Blocks.PLAYER_HEAD)
                     || level.getBlockState(root).is(Blocks.OAK_LEAVES))) {
            return null;
        }
        return new RipeCrop(crop, id, root);
    }

    /** The regrowth transition of a manual harvest: the plant resets to an
     *  oak sapling (or is removed when the soil is gone); double plants lose
     *  their tracked upper half. No drops. */
    private static void resetForRegrowth(ServerLevel level, RipeCrop ripe) {
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos root = ripe.root();
        CompoundTag state = plantState(level, root);
        BlockPos top = root.above();
        if (ripe.crop().doublePlant() && ripe.id().equals(SlimefunBlocks.idAt(level, top))
                && isUpperHalf(level, top, ripe.id())) {
            removeTrackedPlantBlock(level, top);
        }
        if (ripe.crop().hasSoil(level, root)) {
            level.setBlockAndUpdate(root, Blocks.OAK_SAPLING.defaultBlockState());
            state.remove("ripe");
            state.putLong("t", level.getGameTime());
            storage.touchMachines();
        } else {
            removeTrackedPlantBlock(level, root);
        }
    }

    /**
     * What an android harvest would yield at {@code clicked}: the crop's
     * produce stack when ripe (player bonuses excluded), empty otherwise.
     * No world mutation — pair with {@link #harvestForAndroid}.
     */
    public static ItemStack ripeProduce(ServerLevel level, BlockPos clicked) {
        RipeCrop ripe = ripeCropAt(level, clicked);
        return ripe == null ? ItemStack.EMPTY
                : SlimefunItems.stack(ripe.crop().produce(), ripe.crop().count());
    }

    /** Performs the harvest regrowth transition without any drops; the caller
     *  collects {@link #ripeProduce} itself. */
    public static boolean harvestForAndroid(ServerLevel level, BlockPos clicked) {
        RipeCrop ripe = ripeCropAt(level, clicked);
        if (ripe == null) {
            return false;
        }
        resetForRegrowth(level, ripe);
        return true;
    }

    private static boolean harvest(ServerLevel level, BlockPos clicked,
            net.minecraft.world.entity.player.Player player) {
        RipeCrop ripe = ripeCropAt(level, clicked);
        if (ripe == null) {
            return false;
        }
        resetForRegrowth(level, ripe);
        Crop crop = ripe.crop();
        String produce = crop.produce();
        if ("TEA_LEAF".equals(produce) && player != null
                && "STILL_SHEARS".equals(SlimefunItems.idOf(player.getMainHandItem()))) {
            produce = "STILL_HANDPICKED_LEAF";
        }
        int bonus = player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                ? com.slimefun.fabric.still.StillSiddhi.handHarvestBonus(serverPlayer, ripe.root()) : 0;
        Block.popResource(level, clicked, SlimefunItems.stack(produce, crop.count() + bonus));
        return true;
    }

    public static void removeTrackedPlantBlock(ServerLevel level, BlockPos pos) {
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(plantKey(level, pos));
        level.removeBlock(pos, false);
    }

    public static String plantKey(ServerLevel level, BlockPos pos) {
        return "plant:" + level.dimension().identifier() + ";"
                + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    public static CompoundTag plantState(ServerLevel level, BlockPos pos) {
        return SlimefunStorage.get(level.getServer()).machineState(plantKey(level, pos));
    }
}
