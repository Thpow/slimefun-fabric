package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * Cultivation fruit trees (upstream TreeListener/CultivationTree/TreeDesign):
 * a planted CLT_TREE_* sapling that vanilla-grows (randomtick/bonemeal, hooked
 * alongside the exotic sapling mixin) is replaced by the tree's design structure.
 * Vanilla blocks paste directly (log/wood axis honoured); slimefun fruit markers
 * become player heads textured like the tree's produce and registered under the
 * produce id so breaking drops the fruit. Leaves are registered as cultivation
 * leaves: breaking one has upstream CultivationLeaves' 20% chance to drop the
 * tree's sapling item. Upstream requires every design position to be air before
 * growth (testBuild), otherwise growth fails.
 */
public final class CultivationTrees {

    private record DesignBlock(String blockId, int x, int y, int z, String axis) {}

    private static final Map<String, String> TREE_DESIGN = new HashMap<>();
    private static final Map<String, String> TREE_PRODUCE = new HashMap<>();
    private static final Map<String, java.util.List<DesignBlock>> DESIGNS = new HashMap<>();
    private static final Set<String> LEAF_IDS = new HashSet<>();
    private static boolean loaded;

    static void init() {
        if (loaded) {
            return;
        }
        loaded = true;
        try (var reader = new InputStreamReader(
                CultivationTrees.class.getResourceAsStream("/slimefun/cultivation_trees.json"))) {
            JsonObject root = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("trees").entrySet()) {
                JsonObject t = e.getValue().getAsJsonObject();
                TREE_DESIGN.put(e.getKey(), t.get("design").getAsString());
                TREE_PRODUCE.put(e.getKey(), t.get("produce").getAsString());
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("designs").entrySet()) {
                java.util.List<DesignBlock> blocks = new java.util.ArrayList<>();
                for (JsonElement be : e.getValue().getAsJsonArray()) {
                    JsonObject b = be.getAsJsonObject();
                    blocks.add(new DesignBlock(
                            b.get("block_id").getAsString(),
                            b.get("x").getAsInt(), b.get("y").getAsInt(), b.get("z").getAsInt(),
                            b.has("axis") ? b.get("axis").getAsString() : null));
                }
                DESIGNS.put(e.getKey(), blocks);
            }
        } catch (Exception ex) {
            throw new RuntimeException("failed to load cultivation tree designs", ex);
        }
        for (String tree : TREE_DESIGN.keySet()) {
            LEAF_IDS.add(leafId(tree));
        }
    }

    private static String leafId(String treeId) {
        // upstream CultivationLeaves: "CLT_LEAVES_" + tree id minus the CLT_ prefix
        return "CLT_LEAVES_" + treeId.substring(4);
    }

    public static boolean isTreeSapling(String id) {
        init();
        return TREE_DESIGN.containsKey(id);
    }

    /** Hooked from the sapling mixin after the exotic check. True when handled. */
    public static boolean growTracked(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        init();
        if (state.hasProperty(net.minecraft.world.level.block.SaplingBlock.STAGE)
                && state.getValue(net.minecraft.world.level.block.SaplingBlock.STAGE) == 0) {
            return false;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !TREE_DESIGN.containsKey(id)) {
            return false;
        }
        if (com.slimefun.fabric.still.StillBonsai.suppressesGrowth(level, pos)) {
            return true; // bonsai training consumes the growth attempt but keeps the tree small
        }
        java.util.List<DesignBlock> design = DESIGNS.get(TREE_DESIGN.get(id));
        if (design == null) {
            return false;
        }
        // upstream TreeDesign.testBuild: every position must be air or growth fails
        for (DesignBlock b : design) {
            if (b.x() == 0 && b.y() == 0 && b.z() == 0) {
                continue;
            }
            if (!level.getBlockState(pos.offset(b.x(), b.y(), b.z())).isAir()) {
                return true; // growth consumed but blocked: upstream cancels the vanilla tree either way
            }
        }
        paste(level, pos, id, design);
        level.levelEvent(2001, pos, Block.getId(Blocks.OAK_LEAVES.defaultBlockState()));
        return true;
    }

    private static void paste(ServerLevel level, BlockPos origin, String treeId,
            java.util.List<DesignBlock> design) {
        String dim = level.dimension().identifier().toString();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String produce = TREE_PRODUCE.get(treeId);
        for (DesignBlock b : design) {
            BlockPos pos = origin.offset(b.x(), b.y(), b.z());
            if (b.blockId().startsWith("slimefun:")) {
                // fruit marker: player head textured like the produce, registered
                // under the produce id so breaking drops the fruit (upstream stores
                // tree.getProduce().getId() for heads)
                level.setBlock(pos, Blocks.PLAYER_HEAD.defaultBlockState(), 3);
                ItemStack fruitStack = SlimefunItems.stack(produce);
                if (!fruitStack.isEmpty() && level.getBlockEntity(pos) != null) {
                    level.getBlockEntity(pos).applyComponentsFromItemStack(fruitStack);
                    level.getBlockEntity(pos).setChanged();
                    level.sendBlockUpdated(pos, Blocks.PLAYER_HEAD.defaultBlockState(),
                            Blocks.PLAYER_HEAD.defaultBlockState(), 3);
                }
                storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), produce);
                continue;
            }
            String mcId = b.blockId().substring("minecraft:".length()).toLowerCase();
            Block block = BuiltInRegistries.BLOCK.getValue(
                    net.minecraft.resources.Identifier.withDefaultNamespace(mcId));
            if (block == null || block == Blocks.AIR) {
                continue;
            }
            BlockState bs = block.defaultBlockState();
            if (b.axis() != null && bs.hasProperty(RotatedPillarBlock.AXIS)) {
                bs = bs.setValue(RotatedPillarBlock.AXIS, switch (b.axis()) {
                    case "X" -> net.minecraft.core.Direction.Axis.X;
                    case "Z" -> net.minecraft.core.Direction.Axis.Z;
                    default -> net.minecraft.core.Direction.Axis.Y;
                });
            }
            level.setBlock(pos, bs, 3);
            if (bs.is(BlockTags.LEAVES)) {
                storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), leafId(treeId));
            }
        }
    }

    /**
     * Upstream CultivationLeaves break: 20% chance to drop the tree sapling item,
     * no other drops. Returns the tree id whose leaf this is, or null.
     */
    public static String treeOfLeaf(String storedId) {
        init();
        if (storedId == null || !storedId.startsWith("CLT_LEAVES_")) {
            return null;
        }
        String tree = "CLT_" + storedId.substring("CLT_LEAVES_".length());
        return TREE_DESIGN.containsKey(tree) ? tree : null;
    }

    private CultivationTrees() {}
}
