package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * ExoticGarden fruit trees and short-grass drops. Sapling growth is hooked at
 * SaplingBlock.advanceTree by ExoticTreesSaplingMixin, so vanilla light,
 * random-tick, stage and bonemeal probability logic remains exactly intact;
 * only the final vanilla oak-tree generation is replaced by the species
 * schematic. Grass breaking uses upstream's one 6% roll plus one uniform
 * selection rather than independent per-crop chances.
 */
public final class ExoticTrees implements ModInitializer {

    private record Schematic(int width, int length, int height, byte[] blocks, byte[] data) {
        int size() {
            return width * length * height;
        }
    }

    private record Tree(String sapling, String fruit, String texture,
            List<String> soil, Schematic schematic) {}

    /** Upstream PlantsListener worldgen plant kinds. */
    private enum PlantKind { BUSH, FRUIT, DOUBLE_PLANT, ORE_PLANT }

    private record WildPlant(String id, PlantKind kind, List<Block> soil) {}

    private record PendingPlantSpawn(int x, int z, String sfId, boolean tree) {}

    private static final List<WildPlant> WILD_POOL = new ArrayList<>();
    private static final java.util.Queue<PendingPlantSpawn> PENDING_SPAWNS =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    private static final Map<String, Tree> TREES = new HashMap<>();
    private static final Set<String> FRUITS = new HashSet<>();
    private static final List<Ingredient> SLIMEFUN_GRASS_DROPS = new ArrayList<>();
    private static final List<Item> VANILLA_GRASS_DROPS = new ArrayList<>();
    private static boolean initialized;

    @Override
    public void onInitialize() {
        init();
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)) {
                return;
            }
            if (state.is(Blocks.SHORT_GRASS) && !player.isCreative()) {
                rollAndDropGrass(serverLevel, pos, serverLevel.getRandom());
            }
            if (state.is(BlockTags.LEAVES) || state.is(Blocks.PLAYER_HEAD)) {
                // A directly broken fruit head already drops through the shared
                // slimefun-block drop path; scanning the center again would double it.
                dropFruitFromTree(serverLevel, pos, state.is(Blocks.PLAYER_HEAD));
            }
        });
        UseBlockCallback.EVENT.register(ExoticTrees::onUseBlock);
        registerWorldgen();
        // tags are not bound yet during mod init ("Tags not bound" crash) —
        // the sapling-tag scan waits for server start
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block.defaultBlockState().is(BlockTags.SAPLINGS)
                        && block.asItem() != Items.AIR
                        && !VANILLA_GRASS_DROPS.contains(block.asItem())) {
                    VANILLA_GRASS_DROPS.add(block.asItem());
                }
            }
        });
    }

    /** Loads the additive data annotations from exoticgarden.json. */
    public static synchronized void init() {
        if (initialized || SlimefunData.items == null) {
            return;
        }
        TREES.clear();
        FRUITS.clear();
        SLIMEFUN_GRASS_DROPS.clear();
        VANILLA_GRASS_DROPS.clear();

        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            JsonObject def = e.getValue().getAsJsonObject();
            if (!def.has("exotic_tree")) {
                continue;
            }
            JsonObject t = def.getAsJsonObject("exotic_tree");
            JsonObject s = t.getAsJsonObject("schematic");
            byte[] blocks = Base64.getDecoder().decode(s.get("blocks").getAsString());
            byte[] data = Base64.getDecoder().decode(s.get("data").getAsString());
            List<String> soil = new ArrayList<>();
            for (JsonElement block : t.getAsJsonArray("soil")) {
                soil.add(block.getAsString());
            }
            Schematic schematic = new Schematic(
                    s.get("width").getAsInt(), s.get("length").getAsInt(),
                    s.get("height").getAsInt(), blocks, data);
            Tree tree = new Tree(e.getKey(), t.get("fruit").getAsString(),
                    t.get("texture").getAsString(), soil, schematic);
            TREES.put(e.getKey(), tree);
            FRUITS.add(tree.fruit());
        }

        for (JsonElement el : SlimefunData.recipes) {
            JsonObject recipe = el.getAsJsonObject();
            if (!"BREAKING_GRASS".equals(recipe.get("type").getAsString())) {
                continue;
            }
            Ingredient out = recipe.get("out").isJsonPrimitive()
                    ? Ingredient.sf(recipe.get("out").getAsString(),
                            recipe.has("outCount") ? recipe.get("outCount").getAsInt() : 1)
                    : Ingredient.parse(recipe.getAsJsonObject("out"));
            if (out != null) {
                SLIMEFUN_GRASS_DROPS.add(out);
            }
        }

        VANILLA_GRASS_DROPS.add(Items.WHEAT_SEEDS);
        VANILLA_GRASS_DROPS.add(Items.PUMPKIN_SEEDS);
        VANILLA_GRASS_DROPS.add(Items.MELON_SEEDS);

        WILD_POOL.clear();
        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            String id = e.getKey();
            if (id.startsWith("CLT_") || !(id.endsWith("_BUSH") || id.endsWith("_PLANT"))) {
                continue;
            }
            JsonObject def = e.getValue().getAsJsonObject();
            if (!def.has("plant")) {
                continue;
            }
            JsonObject pl = def.getAsJsonObject("plant");
            List<Block> soil = new ArrayList<>();
            if (pl.has("on")) {
                for (JsonElement b : pl.getAsJsonArray("on")) {
                    Block blk = BuiltInRegistries.BLOCK.getValue(
                            net.minecraft.resources.Identifier.withDefaultNamespace(b.getAsString()));
                    if (blk != null && blk != Blocks.AIR) {
                        soil.add(blk);
                    }
                }
            }
            if (soil.isEmpty()) {
                soil.add(Blocks.GRASS_BLOCK);
                soil.add(Blocks.DIRT);
            }
            WILD_POOL.add(new WildPlant(id, kindOf(id), soil));
        }
        initialized = true;
    }

    // ---------------- grass/crop drops ----------------

    /** Roll the upstream 6% chance and return the selected drop (or empty). */
    public static ItemStack rollGrassDrop(RandomSource random) {
        init();
        if (random.nextInt(100) >= 6) {
            return ItemStack.EMPTY;
        }
        return chooseGrassDrop(random);
    }

    /** Uniformly chooses one member of upstream's combined grass-drop pool. */
    public static ItemStack chooseGrassDrop(RandomSource random) {
        init();
        int total = VANILLA_GRASS_DROPS.size() + SLIMEFUN_GRASS_DROPS.size();
        if (total == 0) {
            return ItemStack.EMPTY;
        }
        int index = random.nextInt(total);
        if (index < VANILLA_GRASS_DROPS.size()) {
            return new ItemStack(VANILLA_GRASS_DROPS.get(index));
        }
        return SLIMEFUN_GRASS_DROPS.get(index - VANILLA_GRASS_DROPS.size()).stack();
    }

    /** Behavior used by the real block-break event. */
    public static boolean rollAndDropGrass(ServerLevel level, BlockPos pos, RandomSource random) {
        ItemStack drop = rollGrassDrop(random);
        if (drop.isEmpty()) {
            return false;
        }
        Block.popResource(level, pos, drop);
        return true;
    }

    public static int grassDropPoolSize() {
        init();
        return VANILLA_GRASS_DROPS.size() + SLIMEFUN_GRASS_DROPS.size();
    }

    // ---------------- tree growth ----------------

    /**
     * Mixin hook at the exact point where vanilla would grow the oak tree.
     * Stage-zero calls return false so vanilla still advances the visible stage;
     * mature calls paste the ExoticGarden schematic instead.
     */
    public static boolean growTracked(ServerLevel level, BlockPos pos,
            BlockState state, RandomSource random) {
        init();
        if (state.hasProperty(net.minecraft.world.level.block.SaplingBlock.STAGE)
                && state.getValue(net.minecraft.world.level.block.SaplingBlock.STAGE) == 0) {
            return false;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        Tree tree = id == null ? null : TREES.get(id);
        if (tree == null) {
            return false;
        }
        removeTracked(level, pos);
        pasteSchematic(level, pos, tree, random);
        level.levelEvent(2001, pos, Block.getId(Blocks.OAK_LEAVES.defaultBlockState()));
        return true;
    }

    /** Upstream Schematic.pasteSchematic. */
    public static void pasteSchematic(ServerLevel level, BlockPos origin,
            Tree tree, RandomSource random) {
        Schematic schematic = tree.schematic();
        String dim = dimKey(level);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        for (int x = 0; x < schematic.width(); x++) {
            for (int y = 0; y < schematic.height(); y++) {
                for (int z = 0; z < schematic.length(); z++) {
                    int index = y * schematic.width() * schematic.length()
                            + z * schematic.width() + x;
                    // Upstream uses length for X and width for Z; the shipped
                    // schematics are square, so this preserves their layout.
                    BlockPos pos = new BlockPos(
                            x + origin.getX() - schematic.length() / 2,
                            y + origin.getY(),
                            z + origin.getZ() - schematic.width() / 2);
                    if (!canOverwrite(level.getBlockState(pos))) {
                        continue;
                    }
                    int legacyId = schematic.blocks()[index] & 0xff;
                    BlockState material = parseLegacyBlock(
                            legacyId, schematic.data()[index], random);
                    if (material == null || legacyId == 0) {
                        continue;
                    }
                    level.setBlock(pos, material, 3);
                    if (material.is(BlockTags.LEAVES)) {
                        if (random.nextInt(100) < 25) {
                            storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), tree.sapling());
                        }
                    } else if (material.is(Blocks.PLAYER_HEAD)) {
                        ItemStack fruitStack = SlimefunItems.stack(tree.fruit());
                        if (level.getBlockEntity(pos) != null) {
                            level.getBlockEntity(pos).applyComponentsFromItemStack(fruitStack);
                            level.getBlockEntity(pos).setChanged();
                            level.sendBlockUpdated(pos, material, material, 3);
                        }
                        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), tree.fruit());
                    }
                }
            }
        }
    }

    /** Paste one named species; test hook and useful runtime diagnostic. */
    public static boolean pasteSchematic(ServerLevel level, BlockPos origin,
            String saplingId, RandomSource random) {
        init();
        Tree tree = TREES.get(saplingId);
        if (tree == null) {
            return false;
        }
        pasteSchematic(level, origin, tree, random);
        return true;
    }

    private static boolean canOverwrite(BlockState state) {
        if (state.isAir() || state.is(BlockTags.SAPLINGS)) {
            return true;
        }
        // Bukkit tests non-solid && non-interactable. There is no direct modern
        // interactable predicate; allowing non-solid blocks preserves the
        // grass/flower/snow/water overwrite cases without breaking solid builds.
        return !state.isSolid();
    }

    /** Exact Schematic.parseId legacy-id mapping used by upstream. */
    private static BlockState parseLegacyBlock(int id, byte data, RandomSource random) {
        int type = data & 0x0f;
        Block block = switch (id) {
            case 6 -> switch (type) {
                case 0 -> Blocks.OAK_SAPLING;
                case 1 -> Blocks.SPRUCE_SAPLING;
                case 2 -> Blocks.BIRCH_SAPLING;
                case 3 -> Blocks.JUNGLE_SAPLING;
                case 4 -> Blocks.ACACIA_SAPLING;
                case 5 -> Blocks.DARK_OAK_SAPLING;
                default -> null;
            };
            case 17 -> switch (type % 4) {
                case 0 -> Blocks.OAK_LOG;
                case 1 -> Blocks.SPRUCE_LOG;
                case 2 -> Blocks.BIRCH_LOG;
                default -> Blocks.JUNGLE_LOG;
            };
            case 18 -> switch (type % 4) {
                case 0 -> Blocks.OAK_LEAVES;
                case 1 -> Blocks.SPRUCE_LEAVES;
                case 2 -> Blocks.BIRCH_LEAVES;
                default -> Blocks.JUNGLE_LEAVES;
            };
            case 161 -> (type % 4) == 0 ? Blocks.ACACIA_LEAVES : Blocks.DARK_OAK_LEAVES;
            case 162 -> (type % 4) == 0 ? Blocks.ACACIA_LOG : Blocks.DARK_OAK_LOG;
            case 144 -> Blocks.PLAYER_HEAD;
            default -> null;
        };
        if (block == null) {
            return null;
        }
        BlockState state = block.defaultBlockState();
        if (block == Blocks.PLAYER_HEAD) {
            state = state.setValue(SkullBlock.ROTATION, random.nextInt(8) * 2);
        } else if (state.is(BlockTags.LEAVES)) {
            state = state.setValue(LeavesBlock.PERSISTENT, false);
        }
        return state;
    }

    // ---------------- tree fruit drops / harvest ----------------

    private static InteractionResult onUseBlock(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (id == null || !isFruit(id)) {
            return InteractionResult.PASS;
        }
        harvestFruit(serverLevel, hit.getBlockPos());
        return InteractionResult.FAIL;
    }

    /** Upstream harvestFruit: drop one slimefun fruit and remove the head. */
    public static boolean harvestFruit(ServerLevel level, BlockPos pos) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !isFruit(id)) {
            return false;
        }
        removeTracked(level, pos);
        level.levelEvent(2001, pos, Block.getId(Blocks.OAK_LEAVES.defaultBlockState()));
        Block.popResource(level, pos, SlimefunItems.stack(id));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        return true;
    }

    /** Upstream dropFruitFromTree: inspect the 3x3x3 cube around the block. */
    public static int dropFruitFromTree(ServerLevel level, BlockPos center,
            boolean skipCenterFruit) {
        int harvested = 0;
        for (int x = -1; x < 2; x++) {
            for (int y = -1; y < 2; y++) {
                for (int z = -1; z < 2; z++) {
                    if (skipCenterFruit && x == 0 && y == 0 && z == 0) {
                        continue;
                    }
                    BlockPos pos = center.offset(x, y, z);
                    if (!level.getBlockState(pos).isAir() && harvestFruit(level, pos)) {
                        harvested++;
                    }
                }
            }
        }
        return harvested;
    }

    /**
     * Mixin hook for natural leaf decay. Vanilla leaf loot is left alone;
     * tracked Exotic leaves manually produce their stored sapling because the
     * player-break cleanup path does not run during decay.
     */
    public static boolean handleLeafDecay(ServerLevel level, BlockPos pos, BlockState state) {
        init();
        if (!state.hasProperty(LeavesBlock.DISTANCE) || state.getValue(LeavesBlock.PERSISTENT)
                || state.getValue(LeavesBlock.DISTANCE) != LeavesBlock.DECAY_DISTANCE) {
            return false;
        }
        dropFruitFromTree(level, pos, false);
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !TREES.containsKey(id)) {
            return false;
        }
        removeTracked(level, pos);
        Block.popResource(level, pos, SlimefunItems.stack(id));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        return true;
    }

    public static boolean isFruit(String id) {
        init();
        return FRUITS.contains(id);
    }

    public static boolean isTreeSapling(String id) {
        init();
        return TREES.containsKey(id);
    }

    private static void removeTracked(ServerLevel level, BlockPos pos) {
        String dim = dimKey(level);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    /** Validates additive tree/grass data; called by this slice's GameTest. */
    public static List<String> validateData() {
        init();
        List<String> errors = new ArrayList<>();
        if (TREES.size() != 11) {
            errors.add("expected 11 exotic trees, got " + TREES.size());
        }
        for (Map.Entry<String, Tree> e : TREES.entrySet()) {
            Tree tree = e.getValue();
            if (SlimefunItems.get(tree.fruit()) == null) {
                errors.add(e.getKey() + " fruit is not a slimefun item: " + tree.fruit());
            }
            if (tree.texture() == null || tree.texture().isEmpty()) {
                errors.add(e.getKey() + " has no fruit head texture");
            }
            Schematic s = tree.schematic();
            if (s.blocks().length != s.size() || s.data().length != s.size()) {
                errors.add(e.getKey() + " schematic array length mismatch");
                continue;
            }
            int heads = 0;
            int logs = 0;
            for (int i = 0; i < s.size(); i++) {
                int legacy = s.blocks()[i] & 0xff;
                if (legacy != 0 && legacy != 6 && legacy != 17 && legacy != 18
                        && legacy != 161 && legacy != 162 && legacy != 144) {
                    errors.add(e.getKey() + " has unmapped legacy id " + legacy);
                }
                if (legacy == 144) {
                    heads++;
                }
                if (legacy == 17 || legacy == 162) {
                    logs++;
                }
            }
            if (heads == 0) {
                errors.add(e.getKey() + " schematic has no fruit heads");
            }
            if (logs == 0) {
                errors.add(e.getKey() + " schematic has no logs");
            }
        }
        if (SLIMEFUN_GRASS_DROPS.size() != 34) {
            errors.add("expected 34 slimefun BREAKING_GRASS drops, got "
                    + SLIMEFUN_GRASS_DROPS.size());
        }
        if (VANILLA_GRASS_DROPS.size() < 6) {
            errors.add("vanilla grass-drop pool did not resolve seeds/saplings");
        }
        return errors;
    }

    // ---------------- world generation ----------------

    /** Upstream registerBerry/registerPlant type table (ExoticGarden.java). */
    private static PlantKind kindOf(String id) {
        return switch (id) {
            case "GRAPE_BUSH", "BLUEBERRY_BUSH", "ELDERBERRY_BUSH", "RASPBERRY_BUSH",
                    "BLACKBERRY_BUSH", "CRANBERRY_BUSH", "COWBERRY_BUSH" -> PlantKind.BUSH;
            case "TEA_LEAF_BUSH", "CURRY_LEAF_BUSH", "CILANTRO_BUSH", "BLACK_PEPPER_BUSH",
                    "CORN_BUSH", "PINEAPPLE_BUSH", "RED_BELL_PEPPER_BUSH" -> PlantKind.DOUBLE_PLANT;
            default -> id.endsWith("_PLANT") ? PlantKind.ORE_PLANT : PlantKind.FRUIT;
        };
    }

    /** Upstream PlantsListener.onGenerate: per overworld chunk a 16% berry-bush
     *  roll, else a 22% fruit-tree roll. Rolls happen inside chunk generation but
     *  all scanning/placement is deferred to the server tick — placing blocks
     *  during generation can reenter it (the venus deadlock class). */
    private static void registerWorldgen() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (!"minecraft:overworld".equals(level.dimension().identifier().toString())
                    || System.getProperty("slimefun.gametest") != null
                    || !Addons.isEnabled("exoticgarden")) {
                return;
            }
            init();
            if (WILD_POOL.isEmpty()) {
                return;
            }
            var chunkPos = chunk.getPos();
            java.util.Random rng = new java.util.Random(level.getSeed()
                    ^ chunkPos.getMinBlockX() * 341873128712L
                    ^ chunkPos.getMinBlockZ() * 132897987541L ^ 0x1ec6a1L);
            int x = chunkPos.getMinBlockX() + rng.nextInt(16);
            int z = chunkPos.getMinBlockZ() + rng.nextInt(16);
            if (rng.nextInt(100) < 16) {
                WildPlant pick = WILD_POOL.get(rng.nextInt(WILD_POOL.size()));
                // upstream: picking an ore plant spawns nothing (dilution)
                if (pick.kind() != PlantKind.ORE_PLANT) {
                    PENDING_SPAWNS.offer(new PendingPlantSpawn(x, z, pick.id(), false));
                }
            } else if (rng.nextInt(100) < 22 && !TREES.isEmpty()) {
                List<String> species = new ArrayList<>(TREES.keySet());
                PENDING_SPAWNS.offer(new PendingPlantSpawn(x, z,
                        species.get(rng.nextInt(species.size())), true));
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            int budget = 4;
            PendingPlantSpawn spawn;
            while (budget-- > 0 && (spawn = PENDING_SPAWNS.poll()) != null) {
                ServerLevel level = server.overworld();
                BlockPos column = new BlockPos(spawn.x(), level.getMaxY(), spawn.z());
                if (!level.hasChunkAt(column)) {
                    PENDING_SPAWNS.offer(spawn);
                    continue;
                }
                if (spawn.tree()) {
                    placeWildTree(level, spawn);
                } else {
                    placeWildBush(level, spawn);
                }
            }
        });
    }

    /** Upstream growBush: first non-solid non-water position from the top down
     *  whose block below is valid soil; mature and harvestable immediately. */
    /** Test-visible (spawns are private records; use {@link #spawnWildBushForTest}). */
    private static void placeWildBush(ServerLevel level, PendingPlantSpawn spawn) {
        WildPlant plant = null;
        for (WildPlant wp : WILD_POOL) {
            if (wp.id().equals(spawn.sfId())) {
                plant = wp;
                break;
            }
        }
        if (plant == null) {
            return;
        }
        for (int y = level.getMaxY() - 2; y > 30; y--) {
            BlockPos pos = new BlockPos(spawn.x(), y, spawn.z());
            BlockState current = level.getBlockState(pos);
            if (current.isSolid() || current.is(Blocks.WATER)) {
                continue;
            }
            if (!plant.soil().contains(level.getBlockState(pos.below()).getBlock())) {
                continue;
            }
            String dim = dimKey(level);
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            if (plant.kind() == PlantKind.BUSH) {
                level.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(LeavesBlock.PERSISTENT, true), 3);
            } else {
                // FRUIT and DOUBLE_PLANT: single textured head (upstream paper path)
                ItemStack stack = SlimefunItems.stack(spawn.sfId());
                if (stack.isEmpty() || !(net.minecraft.world.level.block.Block
                        .byItem(stack.getItem()) instanceof net.minecraft.world.level.block.SkullBlock)) {
                    // bush item itself is the sapling form; use the harvest fruit's
                    // head texture by falling back to plain leaves when no head base exists
                    level.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState()
                            .setValue(LeavesBlock.PERSISTENT, true), 3);
                } else {
                    level.setBlock(pos, net.minecraft.world.level.block.Block
                            .byItem(stack.getItem()).defaultBlockState(), 3);
                    if (level.getBlockEntity(pos) != null) {
                        level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
                        level.getBlockEntity(pos).setChanged();
                    }
                }
            }
            storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), spawn.sfId());
            markPlantRipe(level, storage, dim, pos);
            return;
        }
    }

    /** Upstream pasteTree: surface scan plus soil check (flatness simplified —
     *  documented deviation: upstream also requires a 5x5 flat area). */
    private static void placeWildTree(ServerLevel level, PendingPlantSpawn spawn) {
        init();
        Tree tree = TREES.get(spawn.sfId());
        if (tree == null) {
            return;
        }
        for (int y = level.getMaxY() - 2; y > 30; y--) {
            BlockPos pos = new BlockPos(spawn.x(), y, spawn.z());
            BlockState current = level.getBlockState(pos);
            if (current.isSolid() || current.is(Blocks.WATER)) {
                continue;
            }
            Block below = level.getBlockState(pos.below()).getBlock();
            boolean soil = false;
            for (String s : tree.soil()) {
                Block want = BuiltInRegistries.BLOCK.getValue(
                        net.minecraft.resources.Identifier.withDefaultNamespace(s.toLowerCase()));
                if (want == below) {
                    soil = true;
                    break;
                }
            }
            if (!soil) {
                continue;
            }
            pasteSchematic(level, pos, tree, level.getRandom());
            return;
        }
    }

    /** GameTest hook: run the real wild-bush placement at a column. */
    public static void spawnWildBushForTest(ServerLevel level, int x, int z, String sfId) {
        init();
        placeWildBush(level, new PendingPlantSpawn(x, z, sfId, false));
    }

    /** GameTest hook: run the real wild-tree placement at a column. */
    public static boolean spawnWildTreeForTest(ServerLevel level, int x, int z, String saplingId) {
        init();
        placeWildTree(level, new PendingPlantSpawn(x, z, saplingId, true));
        return true;
    }

    public static int wildPoolSize() {
        init();
        return WILD_POOL.size();
    }

    /** Wild plants are harvestable immediately: seed the grow timer at epoch. */
    private static void markPlantRipe(ServerLevel level, SlimefunStorage storage,
            String dim, BlockPos pos) {
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        storage.machineState("plant:" + key).putLong("t", 1L);
        storage.touchMachines();
    }
}
