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
import net.minecraft.world.level.block.state.BlockBehaviour;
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

    private static final Map<String, Tree> TREES = new HashMap<>();
    private static final Set<String> FRUITS = new HashSet<>();
    private static final List<Ingredient> SLIMEFUN_GRASS_DROPS = new ArrayList<>();
    private static final List<Item> VANILLA_GRASS_DROPS = new ArrayList<>();
    private static boolean initialized;
    private static boolean saplingsLoaded;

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
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED
                .register(server -> init());
    }

    /** Loads the additive data annotations from exoticgarden.json. */
    public static synchronized void init() {
        if (!initialized && SlimefunData.items != null) {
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

            // Upstream: wheat/pumpkin/melon seeds plus every dynamic Tag.SAPLINGS
            // material, then the addon's grass seeds/crop bushes/tree saplings.
            VANILLA_GRASS_DROPS.add(Items.WHEAT_SEEDS);
            VANILLA_GRASS_DROPS.add(Items.PUMPKIN_SEEDS);
            VANILLA_GRASS_DROPS.add(Items.MELON_SEEDS);
            initialized = true;
        }
        loadSaplingsWhenBound();
    }

    /**
     * Tags are not bound during mod initialization. Retry lazily instead of
     * crashing startup; by the first gameplay/test use the tag manager is ready.
     */
    private static void loadSaplingsWhenBound() {
        if (saplingsLoaded) {
            return;
        }
        try {
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block.defaultBlockState().is(BlockTags.SAPLINGS)
                        && block.asItem() != Items.AIR
                        && !VANILLA_GRASS_DROPS.contains(block.asItem())) {
                    VANILLA_GRASS_DROPS.add(block.asItem());
                }
            }
            saplingsLoaded = true;
        } catch (IllegalStateException ignored) {
            // Tags are not bound yet; the next init() call retries.
        }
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

    private static final Map<Class<?>, Boolean> INTERACTABLE_CLASSES = new HashMap<>();

    private static boolean canOverwrite(BlockState state) {
        if (state.isAir() || state.is(BlockTags.SAPLINGS)) {
            return true;
        }
        return !state.isSolid() && !isInteractable(state) && !isUnbreakableMaterial(state);
    }

    private static boolean isInteractable(BlockState state) {
        return INTERACTABLE_CLASSES.computeIfAbsent(state.getBlock().getClass(),
                ExoticTrees::computeInteractable);
    }

    private static boolean computeInteractable(Class<?> blockClass) {
        for (Class<?> type = blockClass; type != null && type != BlockBehaviour.class;
                type = type.getSuperclass()) {
            try {
                type.getDeclaredMethod("useWithoutItem", BlockState.class, Level.class,
                        BlockPos.class, Player.class, BlockHitResult.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            }
            try {
                type.getDeclaredMethod("useItemOn", ItemStack.class, BlockState.class,
                        Level.class, BlockPos.class, Player.class, InteractionHand.class,
                        BlockHitResult.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return false;
    }

    private static boolean isUnbreakableMaterial(BlockState state) {
        return state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK) || state.is(Blocks.BEDROCK)
                || state.is(Blocks.BARRIER) || state.is(Blocks.NETHER_PORTAL)
                || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_PORTAL_FRAME)
                || state.is(Blocks.END_GATEWAY) || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.JIGSAW);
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
            case 161 -> switch (type % 4) {
                case 0 -> Blocks.ACACIA_LEAVES;
                case 1 -> Blocks.DARK_OAK_LEAVES;
                default -> null;
            };
            case 162 -> switch (type % 4) {
                case 0 -> Blocks.ACACIA_LOG;
                case 1 -> Blocks.DARK_OAK_LOG;
                default -> null;
            };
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
}
