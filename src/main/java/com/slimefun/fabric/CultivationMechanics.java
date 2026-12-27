package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.mojang.math.Transformation;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sefiraat's Cultivation (https://github.com/Sefiraat/Cultivation) crop-stick
 * mechanics for {@code CLT_PLANT_*} seed heads.
 *
 * <p>Upstream reference points:
 * <ul>
 *   <li>CultivationCroppable / CropSticks: right-clicking a planted seed with
 *       {@code CLT_CROP_STICKS} adds one stick layer (state "cropped"); a second
 *       adds a cross ("cross-cropped"); a third is a no-op.</li>
 *   <li>CultivationPlant / CultivationFloraItem: plants only grow while
 *       cropped, advance "growth-stage" 0-&gt;2 at the default SF4 ticker rate
 *       (every 10 ticks), and when mature + cross-cropped try to breed with a
 *       second mature cross-cropped parent two blocks away in a cardinal
 *       direction, planting the child seed in the air block between them.</li>
 *   <li>Registry.getBreedResult / BreedingPair / BreedResultType: the first
 *       matching pair rolls breedChance (5%) -&gt; child plant, spreadChance
 *       (10%) -&gt; spread copy of the mother; two identical parents with no
 *       pair still spread; unmatched parents emit black dust.</li>
 *   <li>HarvestablePlant.harvest: right-clicking a mature plant drops the
 *       rolled produce and resets it to growth-stage 1.</li>
 *   <li>CultivationPlantAnalyser: shift-right-click shows the plant name and
 *       its state.</li>
 * </ul>
 *
 * <p>Faithful-behaviour adaptations for the vanilla-client rule: upstream swaps
 * the seed head for a display-entity plant at stage 1; here the PLAYER_HEAD
 * stays and growth is shown with item displays (a sprout above the head, then
 * the rolled produce hovering over it) plus theme-coloured dust particles.
 * Seed-pack UI and recipe-unlock
 * discovery are not implemented (documented in the addon JSON description).
 */
public final class CultivationMechanics implements ModInitializer {

    private static final String ADDON = "cultivation";
    private static final String CROP_STICKS = "CLT_CROP_STICKS";
    private static final String ANALYSER = "CLT_PLANT_ANALYSER";
    /** upstream simple kitchen counters: counter id -> byproduct type prefix. */
    private static final java.util.Map<String, String> KITCHEN_COUNTERS = java.util.Map.of(
            "CLT_COUNTER_CHOPPING", "CHOPPED",
            "CLT_COUNTER_SLICING", "SLICED",
            "CLT_COUNTER_MASHER", "MASHED",
            "CLT_COUNTER_GRINDER", "GROUND",
            "CLT_COUNTER_BLENDER", "BLENDED",
            "CLT_COUNTER_BOILING", "BOILED");

    /** SF4 default custom-ticker delay (CultivationFloraItem BlockTicker). */
    private static final int TICK_PERIOD = 10;
    private static final int MAX_STAGE = 2;

    /** Cultivation instances.yml defaults. */
    private static final double BREED_CHANCE = 0.05;
    private static final double SPREAD_CHANCE = 0.10;

    /** Upstream GrowthRates (per-tick growth roll at 10-tick intervals). */
    private static final double RATE_COMMON = 0.05;
    private static final double RATE_UNCOMMON = 0.04;
    private static final double RATE_RARE = 0.03;
    private static final double RATE_EPIC = 0.02;
    private static final double RATE_LEGEND = 0.01;
    private static final double RATE_SPECIAL = 0.10;

    /** machineState keys. */
    private static final String K_STAGE = "growth-stage";
    private static final String K_STICKS = "sticks";
    private static final String K_DISPLAYS = "stick_displays";
    private static final String K_PLANT_DISPLAY = "plant_display";
    private static final String K_DROP_DISPLAY = "drop_display";
    private static final String K_DROP = "drop";

    /** Soil blocks a cultivation seed can live on (upstream placement check). */
    private static final Set<Block> SOIL = Set.of(
            Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.MYCELIUM,
            Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.DIRT_PATH,
            Blocks.MUD, Blocks.FARMLAND, Blocks.SOUL_SAND, Blocks.SOUL_SOIL);

    private static final Direction[] BREEDING_DIRECTIONS = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private enum Theme {
        RED(0xE03E2D), YELLOW(0xF1C40F), GREEN(0x27AE60), BLUE(0x2980B9),
        CYAN(0x17A589), PURPLE(0x8E44AD), ORANGE(0xE67E22);

        final int rgb;
        Theme(int rgb) {
            this.rgb = rgb;
        }
    }

    private record Drop(String itemId, int amount, int weight) {}

    private record PlantInfo(double rate, int color, List<Drop> drops) {}

    private record Breed(String mother, String father, String child) {}

    private enum BreedType { CROSS, MUTATE, INCOMPATIBLE, FAILED }

    private record BreedResult(BreedType type, String child) {}

    private static Drop drop(String itemId, int amount, int weight) {
        return new Drop(itemId, amount, weight);
    }

    private static Map.Entry<String, PlantInfo> plant(
            String id, double rate, Theme theme, Drop... drops) {
        return Map.entry(id, new PlantInfo(rate, theme.rgb, List.of(drops)));
    }

    private static Breed breed(String mother, String father, String child) {
        return new Breed(mother, father, child);
    }

    // Extracted from upstream CultivationStacks (NothingPlant/HarvestablePlant
    // definitions): growth-rate bucket, theme colour and weighted harvest table.
    private static final Map<String, PlantInfo> PLANTS = Map.ofEntries(
            plant("CLT_PLANT_DARKNESS", RATE_COMMON, Theme.RED),
            plant("CLT_PLANT_LIGHT", RATE_COMMON, Theme.YELLOW),
            plant("CLT_PLANT_EARTH", RATE_COMMON, Theme.GREEN),
            plant("CLT_PLANT_WATER", RATE_COMMON, Theme.BLUE),
            plant("CLT_PLANT_FIRE", RATE_COMMON, Theme.RED),
            plant("CLT_PLANT_AIR", RATE_COMMON, Theme.CYAN),
            plant("CLT_PLANT_POWER", RATE_RARE, Theme.RED),
            plant("CLT_PLANT_WEALTH", RATE_RARE, Theme.ORANGE),
            plant("CLT_PLANT_SPECTRUM", RATE_UNCOMMON, Theme.BLUE),
            plant("CLT_PLANT_DIRT", RATE_COMMON, Theme.PURPLE, drop("dirt", 1, 1)),
            plant("CLT_PLANT_GRASS", RATE_COMMON, Theme.GREEN, drop("grass_block", 1, 1)),
            plant("CLT_PLANT_FLOWER", RATE_COMMON, Theme.ORANGE, drop("cornflower", 3, 1), drop("lilac", 3, 1), drop("lily_of_the_valley", 3, 1), drop("dandelion", 3, 1), drop("poppy", 3, 1), drop("blue_orchid", 3, 1), drop("allium", 3, 1), drop("azure_bluet", 3, 1), drop("orange_tulip", 3, 1), drop("pink_tulip", 3, 1), drop("red_tulip", 3, 1), drop("white_tulip", 3, 1), drop("oxeye_daisy", 3, 1)),
            plant("CLT_PLANT_VINE", RATE_COMMON, Theme.GREEN, drop("vine", 5, 1)),
            plant("CLT_PLANT_SAND", RATE_COMMON, Theme.YELLOW, drop("sand", 1, 1)),
            plant("CLT_PLANT_RED_SAND", RATE_SPECIAL, Theme.RED, drop("red_sand", 1, 1)),
            plant("CLT_PLANT_MOSS", RATE_UNCOMMON, Theme.GREEN, drop("moss_block", 2, 1)),
            plant("CLT_PLANT_SAPLING", RATE_COMMON, Theme.GREEN, drop("acacia_sapling", 1, 1), drop("birch_sapling", 1, 1), drop("dark_oak_sapling", 1, 1), drop("jungle_sapling", 1, 1), drop("oak_sapling", 1, 1), drop("spruce_sapling", 1, 1), drop("mangrove_propagule", 1, 1)),
            plant("CLT_PLANT_MUSHROOM", RATE_COMMON, Theme.RED, drop("brown_mushroom", 4, 1), drop("red_mushroom", 4, 1), drop("crimson_fungus", 2, 1), drop("warped_fungus", 2, 1), drop("mycelium", 1, 1)),
            plant("CLT_PLANT_WITHER_ROSE", RATE_EPIC, Theme.RED, drop("wither_rose", 1, 1)),
            plant("CLT_PLANT_DARK_FLORA", RATE_UNCOMMON, Theme.PURPLE, drop("weeping_vines", 1, 1), drop("twisting_vines", 1, 1)),
            plant("CLT_PLANT_GLOWING_VINE", RATE_UNCOMMON, Theme.YELLOW, drop("glow_lichen", 3, 1)),
            plant("CLT_PLANT_DIM_LIT", RATE_RARE, Theme.BLUE, drop("ochre_froglight", 1, 1), drop("pearlescent_froglight", 1, 1), drop("verdant_froglight", 1, 1)),
            plant("CLT_PLANT_COW", RATE_UNCOMMON, Theme.PURPLE, drop("beef", 2, 1), drop("leather", 1, 1)),
            plant("CLT_PLANT_CHICKEN", RATE_UNCOMMON, Theme.CYAN, drop("chicken", 2, 1), drop("feather", 3, 1), drop("egg", 1, 1)),
            plant("CLT_PLANT_FISH", RATE_UNCOMMON, Theme.BLUE, drop("cod", 1, 1), drop("salmon", 1, 1), drop("tropical_fish", 1, 1), drop("pufferfish", 1, 1)),
            plant("CLT_PLANT_TURTLE", RATE_UNCOMMON, Theme.GREEN, drop("turtle_scute", 1, 5), drop("seagrass", 5, 7), drop("turtle_egg", 1, 1)),
            plant("CLT_PLANT_VILLAGER", RATE_UNCOMMON, Theme.YELLOW, drop("paper", 10, 1)),
            plant("CLT_PLANT_RABBIT", RATE_UNCOMMON, Theme.ORANGE, drop("rabbit", 1, 4), drop("rabbit_hide", 1, 4), drop("rabbit_foot", 1, 1)),
            plant("CLT_PLANT_SHEEP", RATE_UNCOMMON, Theme.YELLOW, drop("mutton", 1, 1), drop("white_wool", 1, 1)),
            plant("CLT_PLANT_PIG", RATE_UNCOMMON, Theme.RED, drop("porkchop", 2, 1)),
            plant("CLT_PLANT_BEE", RATE_UNCOMMON, Theme.YELLOW, drop("honeycomb", 1, 4), drop("honey_bottle", 1, 1)),
            plant("CLT_PLANT_SQUID", RATE_UNCOMMON, Theme.PURPLE, drop("ink_sac", 3, 1)),
            plant("CLT_PLANT_GLOW_SQUID", RATE_RARE, Theme.GREEN, drop("glow_ink_sac", 3, 1)),
            plant("CLT_PLANT_FROG", RATE_RARE, Theme.GREEN, drop("frogspawn", 2, 1)),
            plant("CLT_PLANT_GOAT", RATE_RARE, Theme.ORANGE, drop("goat_horn", 1, 1)),
            plant("CLT_PLANT_RAINBOW", RATE_COMMON, Theme.BLUE, drop("black_dye", 4, 1), drop("blue_dye", 4, 1), drop("brown_dye", 4, 1), drop("cyan_dye", 4, 1), drop("gray_dye", 4, 1), drop("green_dye", 4, 1), drop("light_blue_dye", 4, 1), drop("light_gray_dye", 4, 1), drop("lime_dye", 4, 1), drop("magenta_dye", 4, 1), drop("orange_dye", 4, 1), drop("pink_dye", 4, 1), drop("purple_dye", 4, 1), drop("red_dye", 4, 1), drop("white_dye", 4, 1), drop("yellow_dye", 4, 1)),
            plant("CLT_PLANT_WAXY", RATE_UNCOMMON, Theme.YELLOW, drop("black_candle", 1, 1), drop("blue_candle", 1, 1), drop("brown_candle", 1, 1), drop("cyan_candle", 1, 1), drop("gray_candle", 1, 1), drop("green_candle", 1, 1), drop("light_blue_candle", 1, 1), drop("light_gray_candle", 1, 1), drop("lime_candle", 1, 1), drop("magenta_candle", 1, 1), drop("orange_candle", 1, 1), drop("pink_candle", 1, 1), drop("purple_candle", 1, 1), drop("red_candle", 1, 1), drop("white_candle", 1, 1), drop("yellow_candle", 1, 1)),
            plant("CLT_PLANT_WOOLLY", RATE_UNCOMMON, Theme.PURPLE, drop("black_wool", 2, 1), drop("blue_wool", 2, 1), drop("brown_wool", 2, 1), drop("cyan_wool", 2, 1), drop("gray_wool", 2, 1), drop("green_wool", 2, 1), drop("light_blue_wool", 2, 1), drop("light_gray_wool", 2, 1), drop("lime_wool", 2, 1), drop("magenta_wool", 2, 1), drop("orange_wool", 2, 1), drop("pink_wool", 2, 1), drop("purple_wool", 2, 1), drop("red_wool", 2, 1), drop("white_wool", 2, 1), drop("yellow_wool", 2, 1)),
            plant("CLT_PLANT_TERRA", RATE_UNCOMMON, Theme.PURPLE, drop("black_terracotta", 2, 1), drop("blue_terracotta", 2, 1), drop("brown_terracotta", 2, 1), drop("cyan_terracotta", 2, 1), drop("gray_terracotta", 2, 1), drop("green_terracotta", 2, 1), drop("light_blue_terracotta", 2, 1), drop("light_gray_terracotta", 2, 1), drop("lime_terracotta", 2, 1), drop("magenta_terracotta", 2, 1), drop("orange_terracotta", 2, 1), drop("pink_terracotta", 2, 1), drop("purple_terracotta", 2, 1), drop("red_terracotta", 2, 1), drop("white_terracotta", 2, 1), drop("yellow_terracotta", 2, 1)),
            plant("CLT_PLANT_GLAZED", RATE_UNCOMMON, Theme.ORANGE, drop("black_glazed_terracotta", 2, 1), drop("blue_glazed_terracotta", 2, 1), drop("brown_glazed_terracotta", 2, 1), drop("cyan_glazed_terracotta", 2, 1), drop("gray_glazed_terracotta", 2, 1), drop("green_glazed_terracotta", 2, 1), drop("light_blue_glazed_terracotta", 2, 1), drop("light_gray_glazed_terracotta", 2, 1), drop("lime_glazed_terracotta", 2, 1), drop("magenta_glazed_terracotta", 2, 1), drop("orange_glazed_terracotta", 2, 1), drop("pink_glazed_terracotta", 2, 1), drop("purple_glazed_terracotta", 2, 1), drop("red_glazed_terracotta", 2, 1), drop("white_glazed_terracotta", 2, 1), drop("yellow_glazed_terracotta", 2, 1)),
            plant("CLT_PLANT_DUSTY", RATE_UNCOMMON, Theme.ORANGE, drop("black_concrete_powder", 2, 1), drop("blue_concrete_powder", 2, 1), drop("brown_concrete_powder", 2, 1), drop("cyan_concrete_powder", 2, 1), drop("gray_concrete_powder", 2, 1), drop("green_concrete_powder", 2, 1), drop("light_blue_concrete_powder", 2, 1), drop("light_gray_concrete_powder", 2, 1), drop("lime_concrete_powder", 2, 1), drop("magenta_concrete_powder", 2, 1), drop("orange_concrete_powder", 2, 1), drop("pink_concrete_powder", 2, 1), drop("purple_concrete_powder", 2, 1), drop("red_concrete_powder", 2, 1), drop("white_concrete_powder", 2, 1), drop("yellow_concrete_powder", 2, 1)),
            plant("CLT_PLANT_CONCRETE", RATE_UNCOMMON, Theme.CYAN, drop("black_concrete", 2, 1), drop("blue_concrete", 2, 1), drop("brown_concrete", 2, 1), drop("cyan_concrete", 2, 1), drop("gray_concrete", 2, 1), drop("green_concrete", 2, 1), drop("light_blue_concrete", 2, 1), drop("light_gray_concrete", 2, 1), drop("lime_concrete", 2, 1), drop("magenta_concrete", 2, 1), drop("orange_concrete", 2, 1), drop("pink_concrete", 2, 1), drop("purple_concrete", 2, 1), drop("red_concrete", 2, 1), drop("white_concrete", 2, 1), drop("yellow_concrete", 2, 1)),
            plant("CLT_PLANT_STAINED", RATE_UNCOMMON, Theme.CYAN, drop("black_stained_glass", 2, 1), drop("blue_stained_glass", 2, 1), drop("brown_stained_glass", 2, 1), drop("cyan_stained_glass", 2, 1), drop("gray_stained_glass", 2, 1), drop("green_stained_glass", 2, 1), drop("light_blue_stained_glass", 2, 1), drop("light_gray_stained_glass", 2, 1), drop("lime_stained_glass", 2, 1), drop("magenta_stained_glass", 2, 1), drop("orange_stained_glass", 2, 1), drop("pink_stained_glass", 2, 1), drop("purple_stained_glass", 2, 1), drop("red_stained_glass", 2, 1), drop("white_stained_glass", 2, 1), drop("yellow_stained_glass", 2, 1)),
            plant("CLT_PLANT_COBBLESTONE", RATE_COMMON, Theme.PURPLE, drop("cobblestone", 4, 1)),
            plant("CLT_PLANT_GRAVEL", RATE_COMMON, Theme.PURPLE, drop("gravel", 4, 1)),
            plant("CLT_PLANT_CLAY", RATE_COMMON, Theme.PURPLE, drop("clay", 1, 1)),
            plant("CLT_PLANT_IGNEOUS", RATE_UNCOMMON, Theme.BLUE, drop("granite", 4, 1), drop("diorite", 4, 1), drop("andesite", 4, 1), drop("calcite", 2, 1), drop("tuff", 2, 1), drop("dripstone_block", 1, 1)),
            plant("CLT_PLANT_DEEPSLATE", RATE_UNCOMMON, Theme.BLUE, drop("deepslate", 4, 1)),
            plant("CLT_PLANT_REINFORCED", RATE_LEGEND, Theme.BLUE, drop("reinforced_deepslate", 1, 1)),
            plant("CLT_PLANT_BLACKSTONE", RATE_UNCOMMON, Theme.PURPLE, drop("blackstone", 4, 1)),
            plant("CLT_PLANT_NETHERRACK", RATE_COMMON, Theme.RED, drop("netherrack", 5, 1)),
            plant("CLT_PLANT_DARK_GRASS", RATE_UNCOMMON, Theme.PURPLE, drop("warped_nylium", 4, 1), drop("crimson_nylium", 4, 1)),
            plant("CLT_PLANT_MAGMA", RATE_UNCOMMON, Theme.RED, drop("magma_block", 4, 1)),
            plant("CLT_PLANT_SOUL", RATE_UNCOMMON, Theme.RED, drop("soul_sand", 4, 20), drop("soul_soil", 3, 20), drop("ghast_tear", 1, 1)),
            plant("CLT_PLANT_BASALT", RATE_UNCOMMON, Theme.PURPLE, drop("basalt", 4, 1)),
            plant("CLT_PLANT_GLASS", RATE_UNCOMMON, Theme.YELLOW, drop("glass", 3, 1)),
            plant("CLT_PLANT_MUD", RATE_UNCOMMON, Theme.BLUE, drop("mud", 3, 1)),
            plant("CLT_PLANT_END_STONE", RATE_UNCOMMON, Theme.YELLOW, drop("end_stone", 3, 1)),
            plant("CLT_PLANT_PURPUR", RATE_RARE, Theme.PURPLE, drop("purpur_block", 3, 1)),
            plant("CLT_PLANT_COAL", RATE_UNCOMMON, Theme.RED, drop("coal", 3, 1)),
            plant("CLT_PLANT_RAW_IRON", RATE_UNCOMMON, Theme.RED, drop("raw_iron", 2, 1)),
            plant("CLT_PLANT_RAW_COPPER", RATE_UNCOMMON, Theme.ORANGE, drop("raw_copper", 2, 1)),
            plant("CLT_PLANT_RAW_GOLD", RATE_RARE, Theme.YELLOW, drop("raw_gold", 2, 1)),
            plant("CLT_PLANT_REDSTONE", RATE_RARE, Theme.RED, drop("redstone", 5, 1)),
            plant("CLT_PLANT_LAPIS", RATE_RARE, Theme.BLUE, drop("lapis_lazuli", 5, 1)),
            plant("CLT_PLANT_DIAMOND", RATE_EPIC, Theme.BLUE, drop("diamond", 1, 1)),
            plant("CLT_PLANT_EMERALD", RATE_EPIC, Theme.GREEN, drop("emerald", 1, 1)),
            plant("CLT_PLANT_NETHER_QUARTZ", RATE_RARE, Theme.PURPLE, drop("quartz", 3, 1)),
            plant("CLT_PLANT_SCRAPPY", RATE_LEGEND, Theme.RED, drop("netherite_scrap", 1, 1)),
            plant("CLT_PLANT_AMETHYST", RATE_UNCOMMON, Theme.PURPLE, drop("amethyst_shard", 3, 1)),
            plant("CLT_PLANT_ECHO", RATE_EPIC, Theme.PURPLE, drop("echo_shard", 1, 1)),
            plant("CLT_PLANT_SKELETON", RATE_UNCOMMON, Theme.GREEN, drop("bone", 2, 20), drop("arrow", 2, 20), drop("skeleton_skull", 1, 1)),
            plant("CLT_PLANT_SPIDER", RATE_UNCOMMON, Theme.RED, drop("spider_eye", 1, 5), drop("fermented_spider_eye", 1, 1), drop("string", 3, 10)),
            plant("CLT_PLANT_CREEPER", RATE_UNCOMMON, Theme.GREEN, drop("gunpowder", 4, 30), drop("creeper_head", 1, 1)),
            plant("CLT_PLANT_ZOMBIE", RATE_UNCOMMON, Theme.GREEN, drop("rotten_flesh", 4, 20), drop("zombie_head", 1, 1)),
            plant("CLT_PLANT_DROWNED", RATE_RARE, Theme.BLUE, drop("rotten_flesh", 4, 90), drop("nautilus_shell", 1, 9), drop("trident", 1, 1)),
            plant("CLT_PLANT_GUARDIAN", RATE_UNCOMMON, Theme.BLUE, drop("prismarine_shard", 2, 9), drop("prismarine_crystals", 1, 1)),
            plant("CLT_PLANT_ELDER_GUARDIAN", RATE_EPIC, Theme.BLUE, drop("prismarine_shard", 3, 10), drop("prismarine_crystals", 2, 4), drop("sponge", 2, 1)),
            plant("CLT_PLANT_GHAST", RATE_RARE, Theme.YELLOW, drop("ghast_tear", 1, 1)),
            plant("CLT_PLANT_SLIME", RATE_UNCOMMON, Theme.GREEN, drop("slime_ball", 2, 1)),
            plant("CLT_PLANT_MAGMA_CUBE", RATE_UNCOMMON, Theme.RED, drop("magma_cream", 1, 1)),
            plant("CLT_PLANT_BLAZE", RATE_UNCOMMON, Theme.RED, drop("blaze_powder", 2, 7), drop("blaze_rod", 1, 1)),
            plant("CLT_PLANT_WITHER_SKELETON", RATE_EPIC, Theme.PURPLE, drop("bone", 6, 9), drop("wither_skeleton_skull", 1, 1)),
            plant("CLT_PLANT_WITHER", RATE_LEGEND, Theme.PURPLE, drop("nether_star", 1, 1)),
            plant("CLT_PLANT_PHANTOM", RATE_UNCOMMON, Theme.BLUE, drop("phantom_membrane", 2, 1)),
            plant("CLT_PLANT_SHULKER", RATE_RARE, Theme.PURPLE, drop("shulker_shell", 2, 1)),
            plant("CLT_PLANT_ENDERMAN", RATE_UNCOMMON, Theme.GREEN, drop("ender_pearl", 2, 7), drop("ender_eye", 1, 1)),
            plant("CLT_PLANT_ENDER_DRAGON", RATE_LEGEND, Theme.PURPLE, drop("dragon_breath", 2, 480), drop("dragon_head", 1, 19), drop("dragon_egg", 1, 1)),
            plant("CLT_PLANT_WITCH", RATE_RARE, Theme.PURPLE, drop("redstone", 6, 3), drop("glowstone", 8, 1))
    );

    // Paired-parent breeding table extracted from the cultivation_plants
    // INTERACT recipes (grid[3] / grid[5] parents, out = child). Order is
    // preserved: like upstream, the first matching pair rolls first.
    private static final List<Breed> BREEDS = List.of(
        breed("CLT_PLANT_VILLAGER", "CLT_PLANT_VILLAGER", "CLT_PLANT_WEALTH"),
        breed("CLT_PLANT_DARKNESS", "CLT_PLANT_LIGHT", "CLT_PLANT_SPECTRUM"),
        breed("CLT_PLANT_EARTH", "CLT_PLANT_WATER", "CLT_PLANT_DIRT"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_WATER", "CLT_PLANT_GRASS"),
        breed("CLT_PLANT_GRASS", "CLT_PLANT_WATER", "CLT_PLANT_FLOWER"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_FLOWER", "CLT_PLANT_VINE"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_EARTH", "CLT_PLANT_SAND"),
        breed("CLT_PLANT_SAND", "CLT_PLANT_EARTH", "CLT_PLANT_RED_SAND"),
        breed("CLT_PLANT_GRASS", "CLT_PLANT_COBBLESTONE", "CLT_PLANT_MOSS"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_LIGHT", "CLT_PLANT_SAPLING"),
        breed("CLT_PLANT_FLOWER", "CLT_PLANT_SLIME", "CLT_PLANT_MUSHROOM"),
        breed("CLT_PLANT_FLOWER", "CLT_PLANT_WITHER", "CLT_PLANT_WITHER_ROSE"),
        breed("CLT_PLANT_VINE", "CLT_PLANT_NETHERRACK", "CLT_PLANT_DARK_FLORA"),
        breed("CLT_PLANT_VINE", "CLT_PLANT_LIGHT", "CLT_PLANT_GLOWING_VINE"),
        breed("CLT_PLANT_FROG", "CLT_PLANT_LIGHT", "CLT_PLANT_DIM_LIT"),
        breed("CLT_PLANT_GRASS", "CLT_PLANT_LIGHT", "CLT_PLANT_COW"),
        breed("CLT_PLANT_AIR", "CLT_PLANT_LIGHT", "CLT_PLANT_CHICKEN"),
        breed("CLT_PLANT_WATER", "CLT_PLANT_LIGHT", "CLT_PLANT_FISH"),
        breed("CLT_PLANT_CHICKEN", "CLT_PLANT_WATER", "CLT_PLANT_TURTLE"),
        breed("CLT_PLANT_ZOMBIE", "CLT_PLANT_LIGHT", "CLT_PLANT_VILLAGER"),
        breed("CLT_PLANT_CHICKEN", "CLT_PLANT_EARTH", "CLT_PLANT_RABBIT"),
        breed("CLT_PLANT_COW", "CLT_PLANT_CHICKEN", "CLT_PLANT_SHEEP"),
        breed("CLT_PLANT_COW", "CLT_PLANT_SHEEP", "CLT_PLANT_PIG"),
        breed("CLT_PLANT_COW", "CLT_PLANT_SHEEP", "CLT_PLANT_BEE"),
        breed("CLT_PLANT_FISH", "CLT_PLANT_COW", "CLT_PLANT_SQUID"),
        breed("CLT_PLANT_SQUID", "CLT_PLANT_LIGHT", "CLT_PLANT_GLOW_SQUID"),
        breed("CLT_PLANT_SQUID", "CLT_PLANT_BEE", "CLT_PLANT_FROG"),
        breed("CLT_PLANT_SHEEP", "CLT_PLANT_POWER", "CLT_PLANT_GOAT"),
        breed("CLT_PLANT_SPECTRUM", "CLT_PLANT_SPECTRUM", "CLT_PLANT_RAINBOW"),
        breed("CLT_PLANT_RAINBOW", "CLT_PLANT_BEE", "CLT_PLANT_WAXY"),
        breed("CLT_PLANT_RAINBOW", "CLT_PLANT_SHEEP", "CLT_PLANT_WOOLLY"),
        breed("CLT_PLANT_RAINBOW", "CLT_PLANT_EARTH", "CLT_PLANT_TERRA"),
        breed("CLT_PLANT_TERRA", "CLT_PLANT_FIRE", "CLT_PLANT_GLAZED"),
        breed("CLT_PLANT_TERRA", "CLT_PLANT_SAND", "CLT_PLANT_DUSTY"),
        breed("CLT_PLANT_DUSTY", "CLT_PLANT_WATER", "CLT_PLANT_CONCRETE"),
        breed("CLT_PLANT_GLASS", "CLT_PLANT_RAINBOW", "CLT_PLANT_STAINED"),
        breed("CLT_PLANT_FIRE", "CLT_PLANT_WATER", "CLT_PLANT_COBBLESTONE"),
        breed("CLT_PLANT_COBBLESTONE", "CLT_PLANT_EARTH", "CLT_PLANT_GRAVEL"),
        breed("CLT_PLANT_GRAVEL", "CLT_PLANT_WATER", "CLT_PLANT_CLAY"),
        breed("CLT_PLANT_COBBLESTONE", "CLT_PLANT_FIRE", "CLT_PLANT_IGNEOUS"),
        breed("CLT_PLANT_COBBLESTONE", "CLT_PLANT_EARTH", "CLT_PLANT_DEEPSLATE"),
        breed("CLT_PLANT_DEEPSLATE", "CLT_PLANT_SCRAPPY", "CLT_PLANT_REINFORCED"),
        breed("CLT_PLANT_IGNEOUS", "CLT_PLANT_FIRE", "CLT_PLANT_BLACKSTONE"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_FIRE", "CLT_PLANT_NETHERRACK"),
        breed("CLT_PLANT_NETHERRACK", "CLT_PLANT_GRASS", "CLT_PLANT_DARK_GRASS"),
        breed("CLT_PLANT_MAGMA_CUBE", "CLT_PLANT_NETHERRACK", "CLT_PLANT_MAGMA"),
        breed("CLT_PLANT_SAND", "CLT_PLANT_NETHERRACK", "CLT_PLANT_SOUL"),
        breed("CLT_PLANT_NETHERRACK", "CLT_PLANT_COBBLESTONE", "CLT_PLANT_BASALT"),
        breed("CLT_PLANT_SAND", "CLT_PLANT_FIRE", "CLT_PLANT_GLASS"),
        breed("CLT_PLANT_DIRT", "CLT_PLANT_DARKNESS", "CLT_PLANT_MUD"),
        breed("CLT_PLANT_COBBLESTONE", "CLT_PLANT_ENDERMAN", "CLT_PLANT_END_STONE"),
        breed("CLT_PLANT_END_STONE", "CLT_PLANT_SHULKER", "CLT_PLANT_PURPUR"),
        breed("CLT_PLANT_FIRE", "CLT_PLANT_EARTH", "CLT_PLANT_COAL"),
        breed("CLT_PLANT_COAL", "CLT_PLANT_EARTH", "CLT_PLANT_RAW_IRON"),
        breed("CLT_PLANT_COAL", "CLT_PLANT_EARTH", "CLT_PLANT_RAW_COPPER"),
        breed("CLT_PLANT_RAW_IRON", "CLT_PLANT_RAW_COPPER", "CLT_PLANT_RAW_GOLD"),
        breed("CLT_PLANT_RAW_GOLD", "CLT_PLANT_FLOWER", "CLT_PLANT_REDSTONE"),
        breed("CLT_PLANT_REDSTONE", "CLT_PLANT_RAW_GOLD", "CLT_PLANT_LAPIS"),
        breed("CLT_PLANT_LAPIS", "CLT_PLANT_WEALTH", "CLT_PLANT_DIAMOND"),
        breed("CLT_PLANT_VILLAGER", "CLT_PLANT_WEALTH", "CLT_PLANT_EMERALD"),
        breed("CLT_PLANT_LAPIS", "CLT_PLANT_DARKNESS", "CLT_PLANT_NETHER_QUARTZ"),
        breed("CLT_PLANT_NETHER_QUARTZ", "CLT_PLANT_POWER", "CLT_PLANT_SCRAPPY"),
        breed("CLT_PLANT_EARTH", "CLT_PLANT_SPECTRUM", "CLT_PLANT_AMETHYST"),
        breed("CLT_PLANT_AMETHYST", "CLT_PLANT_EMERALD", "CLT_PLANT_ECHO"),
        breed("CLT_PLANT_DARKNESS", "CLT_PLANT_AIR", "CLT_PLANT_SKELETON"),
        breed("CLT_PLANT_DARKNESS", "CLT_PLANT_DARKNESS", "CLT_PLANT_SPIDER"),
        breed("CLT_PLANT_DARKNESS", "CLT_PLANT_FIRE", "CLT_PLANT_CREEPER"),
        breed("CLT_PLANT_DARKNESS", "CLT_PLANT_EARTH", "CLT_PLANT_ZOMBIE"),
        breed("CLT_PLANT_ZOMBIE", "CLT_PLANT_WATER", "CLT_PLANT_DROWNED"),
        breed("CLT_PLANT_DROWNED", "CLT_PLANT_TURTLE", "CLT_PLANT_GUARDIAN"),
        breed("CLT_PLANT_GUARDIAN", "CLT_PLANT_POWER", "CLT_PLANT_ELDER_GUARDIAN"),
        breed("CLT_PLANT_BLAZE", "CLT_PLANT_MAGMA_CUBE", "CLT_PLANT_GHAST"),
        breed("CLT_PLANT_PIG", "CLT_PLANT_SQUID", "CLT_PLANT_SLIME"),
        breed("CLT_PLANT_SLIME", "CLT_PLANT_FIRE", "CLT_PLANT_MAGMA_CUBE"),
        breed("CLT_PLANT_CREEPER", "CLT_PLANT_PHANTOM", "CLT_PLANT_BLAZE"),
        breed("CLT_PLANT_SKELETON", "CLT_PLANT_POWER", "CLT_PLANT_WITHER_SKELETON"),
        breed("CLT_PLANT_WITHER_SKELETON", "CLT_PLANT_POWER", "CLT_PLANT_WITHER"),
        breed("CLT_PLANT_SPIDER", "CLT_PLANT_CHICKEN", "CLT_PLANT_PHANTOM"),
        breed("CLT_PLANT_ENDERMAN", "CLT_PLANT_TURTLE", "CLT_PLANT_SHULKER"),
        breed("CLT_PLANT_PHANTOM", "CLT_PLANT_DARKNESS", "CLT_PLANT_ENDERMAN"),
        breed("CLT_PLANT_ENDERMAN", "CLT_PLANT_POWER", "CLT_PLANT_ENDER_DRAGON"),
        breed("CLT_PLANT_VILLAGER", "CLT_PLANT_FIRE", "CLT_PLANT_WITCH")
    );

    private record BucketDrop(String id, int count, double chance) {}

    private static final Map<Block, List<BucketDrop>> BUCKET_DROPS = new HashMap<>();

    static void loadBucketDrops(Iterable<JsonElement> recipes) {
        BUCKET_DROPS.clear();
        recipes: for (JsonElement element : recipes) {
            var recipe = element.getAsJsonObject();
            if (!"BUCKETING".equals(recipe.get("type").getAsString())) {
                continue;
            }
            var probability = recipe.get("chance");
            var sources = recipe.get("bucketSources");
            if (probability == null || !probability.isJsonPrimitive()
                    || !probability.getAsJsonPrimitive().isNumber()
                    || sources == null || !sources.isJsonArray() || sources.getAsJsonArray().isEmpty()) {
                continue;
            }
            double chance = probability.getAsDouble();
            if (!(chance > 0 && chance <= 1)) {
                continue;
            }
            Set<Block> blocks = new HashSet<>();
            for (JsonElement source : sources.getAsJsonArray()) {
                var id = source.isJsonPrimitive() && source.getAsJsonPrimitive().isString()
                        ? Identifier.tryParse(source.getAsString()) : null;
                var block = id == null ? null : BuiltInRegistries.BLOCK.getValue(id);
                if (!(block instanceof BucketPickup) || !blocks.add(block)) {
                    continue recipes;
                }
            }
            var drop = new BucketDrop(recipe.get("out").getAsString(),
                    recipe.has("outCount") ? recipe.get("outCount").getAsInt() : 1,
                    chance);
            for (Block block : blocks) {
                BUCKET_DROPS.computeIfAbsent(block, k -> new ArrayList<>()).add(drop);
            }
        }
    }

    public static void onBucketFill(ServerPlayer player, Block source) {
        if (player.isSpectator() || !Addons.isEnabled("cultivation")) {
            return;
        }
        for (BucketDrop drop : BUCKET_DROPS.getOrDefault(source, List.of())) {
            if (!SlimefunItems.disabledFor(player.level().getServer(), drop.id())
                    && player.getRandom().nextDouble() <= drop.chance()) {
                player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(),
                        SlimefunItems.stack(drop.id(), drop.count())));
            }
        }
    }

    @Override
    public void onInitialize() {
        loadBucketDrops(SlimefunData.recipes);
        CultivationBreedingDocuments.register();
        CultivationFood.register();
        CultivationSeedPack.register();
        UseBlockCallback.EVENT.register(CultivationMechanics::onUseBlock);
        // Capture the sf id + display uuids BEFORE the break completes; the
        // generic AFTER handler in SlimefunBlocks clears the block data first.
        Map<UUID, List<UUID>> brokenDisplays = new HashMap<>();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (level.isClientSide()) {
                return true;
            }
            String id = SlimefunBlocks.idAt(level, pos);
            if (id != null && PLANTS.containsKey(id)) {
                CompoundTag st = SlimefunStorage.get(level.getServer())
                        .machineState(posKey(dimKey(level), pos));
                brokenDisplays.put(player.getUUID(), displayUuids(st));
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level.isClientSide()) {
                return;
            }
            List<UUID> uuids = brokenDisplays.remove(player.getUUID());
            if (uuids != null && level instanceof ServerLevel sl) {
                for (UUID u : uuids) {
                    Entity e = sl.getEntity(u);
                    if (e != null) {
                        e.discard();
                    }
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(CultivationMechanics::onTick);
    }

    static List<String> breedingChildren() {
        return BREEDS.stream().map(Breed::child).toList();
    }

    // ---------------- interaction ----------------

    public static void onSeedPlaced(Level level, BlockPos pos, String id, ItemStack seed) {
        if (PLANTS.containsKey(id)) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            CultivationProfile.fromSeed(seed).save(storage.machineState(posKey(dimKey(level), pos)));
            storage.touchMachines();
        }
    }

    static boolean isSeed(String id) {
        return id != null && PLANTS.containsKey(id);
    }

    public static ItemStack blockDrop(String id, CompoundTag state) {
        return PLANTS.containsKey(id) ? CultivationProfile.fromState(state).seed(id) : SlimefunItems.stack(id);
    }

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel sl)
                || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled(ADDON)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String clickedId = SlimefunBlocks.idAt(level, pos);
        PlantInfo info = clickedId != null ? PLANTS.get(clickedId) : null;
        String heldId = SlimefunItems.idOf(player.getItemInHand(hand));

        // CropSticks.onItemUse: add a stick layer to a planted seed.
        if (CROP_STICKS.equals(heldId) && info != null) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            CompoundTag st = storage.machineState(posKey(dimKey(level), pos));
            int sticks = st.getIntOr(K_STICKS, 0);
            if (sticks >= 2) {
                return InteractionResult.PASS; // 3rd set is a no-op upstream
            }
            sticks++;
            st.putInt(K_STICKS, sticks);
            spawnStickDisplays(sl, pos, st, sticks);
            storage.touchMachines();
            if (!player.isCreative()) {
                player.getItemInHand(hand).shrink(1);
            }
            return InteractionResult.SUCCESS;
        }

        if (ANALYSER.equals(heldId) && info != null) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            CompoundTag st = storage.machineState(posKey(dimKey(level), pos));
            SlimefunItems.SfItem def = SlimefunItems.get(clickedId);
            String name = def != null ? def.name().getString() : clickedId;
            if (!player.isShiftKeyDown()) {
                CultivationProfile profile = CultivationProfile.fromState(st).analyze();
                profile.save(st);
                storage.touchMachines();
                player.sendSystemMessage(Component.literal(name));
                profile.stats().forEach(player::sendSystemMessage);
                return InteractionResult.SUCCESS;
            }
            int stage = st.getIntOr(K_STAGE, 0);
            int sticks = st.getIntOr(K_STICKS, 0);
            String stickState = sticks >= 2 ? "cross-cropped"
                    : sticks == 1 ? "cropped" : "no crop sticks";
            player.sendSystemMessage(Component.literal(
                    name + " - growth stage " + stage + "/" + MAX_STAGE
                            + " - " + stickState));
            return InteractionResult.SUCCESS;
        }

        // Kitchen counters (upstream RightClickKitchenMachine): clicking a counter
        // with a processable item consumes one and drops the byproduct on top.
        // The recipe table is mechanical upstream — every produce item CLT_X (or
        // vanilla material X) processes into CLT_<TYPE>_X — so existence of the
        // byproduct item is the recipe test; no extraction table is needed.
        if (clickedId != null && clickedId.startsWith("CLT_COUNTER_") && info == null) {
            String process = KITCHEN_COUNTERS.get(clickedId);
            if (process != null && !player.isShiftKeyDown()) {
                ItemStack held = player.getItemInHand(hand);
                if (!held.isEmpty()) {
                    String inputBase = heldId != null && heldId.startsWith("CLT_")
                            ? heldId.substring(4)
                            : (heldId == null
                                    ? BuiltInRegistries.ITEM.getKey(held.getItem()).toString()
                                            .replace("minecraft:", "").toUpperCase(java.util.Locale.ROOT)
                                    : null);
                    if (inputBase != null) {
                        // upstream: input key is the slimefun id or vanilla material
                        // name; the byproduct id derives from it mechanically and its
                        // existence is the recipe test
                        String resultId = "CLT_" + process + "_" + inputBase;
                        {
                            ItemStack result = SlimefunItems.get(resultId) != null
                                    ? SlimefunItems.stack(resultId) : ItemStack.EMPTY;
                            if (!result.isEmpty()) {
                                if (!player.isCreative()) {
                                    held.shrink(1);
                                    player.setItemInHand(hand, held.isEmpty() ? ItemStack.EMPTY : held);
                                }
                                var dropPos = net.minecraft.world.phys.Vec3.atCenterOf(pos.above());
                                var drop = new net.minecraft.world.entity.item.ItemEntity(
                                        sl, dropPos.x, dropPos.y, dropPos.z, result);
                                drop.setDefaultPickUpDelay();
                                sl.addFreshEntity(drop);
                                return InteractionResult.SUCCESS;
                            }
                        }
                    }
                }
                return InteractionResult.FAIL;
            }
        }
        // HarvestablePlant.harvest: right-click a mature plant for produce.
        // NothingPlants (empty drop table) have no harvest upstream.
        if (info != null && !info.drops().isEmpty()
                && hand == InteractionHand.MAIN_HAND) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            CompoundTag st = storage.machineState(posKey(dimKey(level), pos));
            if (st.getIntOr(K_STAGE, 0) >= MAX_STAGE) {
                harvest(sl, pos, st, storage);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    private static void harvest(ServerLevel level, BlockPos pos, CompoundTag st,
            SlimefunStorage storage) {
        String dropId = st.getStringOr(K_DROP, "");
        if (!dropId.isEmpty()) {
            int amount = CultivationProfile.fromState(st).yield(st.getIntOr(K_DROP + "_amount", 1));
            for (ItemStack drop : produceStacks(dropId, amount)) {
                Block.popResource(level, pos.above(), drop);
            }
        }
        discardUuid(level, st, K_DROP_DISPLAY);
        st.remove(K_DROP);
        st.remove(K_DROP + "_amount");
        st.putInt(K_STAGE, 1); // back to the "grown, not ready" stage
        storage.touchMachines();
    }

    // ---------------- tick: growth + breeding ----------------

    private static void onTick(MinecraftServer server) {
        if (!Addons.isEnabled(ADDON) || server.getTickCount() % TICK_PERIOD != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        // per-id index lookups: scanning the whole block map every tick is the
        // dominant cost once thousands of test blocks accumulate (jstack-verified)
        java.util.List<Map.Entry<String, String>> plantBlocks = new java.util.ArrayList<>();
        for (String plantId : PLANTS.keySet()) {
            for (String key : storage.keysWithId(plantId)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                plantBlocks.add(Map.entry(key, plantId));
            }
        }
        for (Map.Entry<String, String> e : plantBlocks) {
            String id = e.getValue();
            PlantInfo info = PLANTS.get(id);
            if (info == null) {
                continue;
            }
            String[] p = e.getKey().split(";");
            if (p.length != 4) {
                continue;
            }
            ResourceKey<Level> dim = ResourceKey.create(
                    Registries.DIMENSION, Identifier.parse(p[0]));
            ServerLevel level = server.getLevel(dim);
            if (level == null) {
                continue;
            }
            BlockPos pos;
            try {
                pos = new BlockPos(Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            } catch (NumberFormatException ex) {
                continue;
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            tickPlant(level, pos, e.getKey(), id, info, storage);
        }
    }

    private static void tickPlant(ServerLevel level, BlockPos pos, String key,
            String id, PlantInfo info, SlimefunStorage storage) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.PLAYER_HEAD) && !state.is(Blocks.PLAYER_WALL_HEAD)) {
            // Block vanished without a break event (explosion, /setblock,
            // piston-adjacent edge cases): clear leaked displays + data.
            CompoundTag st = storage.machineState(key);
            discardUuid(level, st, K_PLANT_DISPLAY);
            discardUuid(level, st, K_DROP_DISPLAY);
            discardDisplays(level, st, K_DISPLAYS);
            storage.clearMachineState(key);
            storage.removeBlock(dimKey(level), pos.getX(), pos.getY(), pos.getZ());
            storage.removeBlockOwner(dimKey(level), pos.getX(), pos.getY(), pos.getZ());
            return;
        }
        CompoundTag st = storage.machineState(key);

        // Placement check: seeds only survive on soil (upstream kills plants
        // placed elsewhere, e.g. on machine faces or mid-air).
        if (!SOIL.contains(level.getBlockState(pos.below()).getBlock())) {
            killPlant(level, pos, key, id, st, storage);
            return;
        }

        int stage = st.getIntOr(K_STAGE, 0);
        int sticks = st.getIntOr(K_STICKS, 0);
        if (stage >= MAX_STAGE) {
            if (sticks >= 2) {
                tryBreed(level, pos, id, storage, level.getRandom());
            }
            return;
        }
        // canGrow: needs at least one crop-stick layer.
        if (sticks < 1) {
            return;
        }
        if (level.getRandom().nextDouble() > CultivationProfile.fromState(st).growthRate(info.rate())) {
            return;
        }
        stage++;
        st.putInt(K_STAGE, stage);
        if (stage == 1) {
            spawnPlantDisplay(level, pos, st);
        } else {
            // Stage 2 (mature): roll the harvest drop and show it hovering.
            Drop next = rollDrop(info, level.getRandom());
            if (next != null) {
                st.putString(K_DROP, next.itemId());
                st.putInt(K_DROP + "_amount", next.amount());
                spawnDropDisplay(level, pos, st, next.itemId());
            }
        }
        storage.touchMachines();
        dust(level, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                info.color(), 4);
    }

    private static void killPlant(ServerLevel level, BlockPos pos, String key,
            String id, CompoundTag st, SlimefunStorage storage) {
        discardUuid(level, st, K_PLANT_DISPLAY);
        discardUuid(level, st, K_DROP_DISPLAY);
        discardDisplays(level, st, K_DISPLAYS);
        storage.clearMachineState(key);
        storage.removeBlock(dimKey(level), pos.getX(), pos.getY(), pos.getZ());
        storage.removeBlockOwner(dimKey(level), pos.getX(), pos.getY(), pos.getZ());
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        Block.popResource(level, pos, blockDrop(id, st));
    }

    // ---------------- breeding ----------------

    /**
     * CultivationPlant.tryBreed: mother at {@code pos} scans cardinal
     * directions for [air][mature cross-cropped father] and plants the result
     * in the air gap.
     */
    static void tryBreed(ServerLevel level, BlockPos pos, String motherId,
            SlimefunStorage storage, RandomSource random) {
        if (random.nextDouble() > PLANTS.get(motherId).rate()) {
            return;
        }
        CultivationProfile mother = CultivationProfile.fromState(
                storage.machineStateOrNull(posKey(dimKey(level), pos)));
        for (Direction dir : BREEDING_DIRECTIONS) {
            BlockPos middle = pos.relative(dir);
            BlockPos fatherPos = pos.relative(dir, 2);
            if (!level.getBlockState(middle).isAir()
                    || SlimefunBlocks.idAt(level, middle) != null) {
                continue;
            }
            String fatherId = SlimefunBlocks.idAt(level, fatherPos);
            if (fatherId == null || !PLANTS.containsKey(fatherId)
                    || !level.isLoaded(fatherPos)) {
                continue;
            }
            CompoundTag fatherState = storage.machineState(
                    posKey(dimKey(level), fatherPos));
            if (fatherState.getIntOr(K_STAGE, 0) < MAX_STAGE
                    || fatherState.getIntOr(K_STICKS, 0) < 2) {
                continue;
            }
            BreedResult result = evaluateBreed(motherId, fatherId, random);
            if (result.type() == BreedType.FAILED) {
                continue;
            }
            if (result.type() == BreedType.INCOMPATIBLE) {
                dust(level, middle.getX() + 0.5, middle.getY() + 0.5,
                        middle.getZ() + 0.5, 0x1A1A1A, 6);
                continue;
            }
            CultivationProfile offspring = result.type() == BreedType.MUTATE
                    ? mother.mutate(CultivationProfile.fromState(fatherState), random)
                    : CultivationProfile.DEFAULT;
            plantSeed(level, middle, result.child(), offspring, storage);
            level.sendParticles(ParticleTypes.ITEM_SLIME,
                    middle.getX() + 0.5, middle.getY() + 0.3,
                    middle.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.0);
        }
    }

    /**
     * Registry.getBreedResult: each matching pair rolls breedChance for the
     * child, then spreadChance; matching-but-failed pairs -&gt; FAIL; identical
     * unmatched parents -&gt; SPREAD; otherwise NO_PAIRS.
     */
    private static BreedResult evaluateBreed(String mother, String father, RandomSource random) {
        boolean matched = false;
        for (Breed b : BREEDS) {
            if (!(b.mother().equals(mother) && b.father().equals(father))
                    && !(b.mother().equals(father) && b.father().equals(mother))) {
                continue;
            }
            matched = true;
            double r = random.nextDouble();
            if (r <= BREED_CHANCE) {
                return new BreedResult(BreedType.CROSS, b.child());
            }
            if (r <= SPREAD_CHANCE) {
                return new BreedResult(BreedType.MUTATE, mother);
            }
        }
        if (!matched) {
            return mother.equals(father) ? new BreedResult(BreedType.MUTATE, mother)
                    : new BreedResult(BreedType.INCOMPATIBLE, null);
        }
        return new BreedResult(BreedType.FAILED, null);
    }

    /** CultivationPlant.trySetChildSeed: a fresh stage-0 seed head. */
    private static void plantSeed(ServerLevel level, BlockPos pos, String id,
            CultivationProfile profile, SlimefunStorage storage) {
        level.setBlock(pos, Blocks.PLAYER_HEAD.defaultBlockState(), 3);
        ItemStack stack = SlimefunItems.stack(id);
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            // PlayerHead.setSkin equivalent: copy the sf stack's components
            // (resolvable profile) onto the placed skull block entity.
            be.applyComponentsFromItemStack(stack);
            be.setChanged();
        }
        BlockState st = level.getBlockState(pos);
        level.sendBlockUpdated(pos, st, st, 3);
        storage.putBlock(dimKey(level), pos.getX(), pos.getY(), pos.getZ(), id);
        CompoundTag state = storage.machineState(posKey(dimKey(level), pos));
        state.putInt(K_STAGE, 0);
        profile.save(state);
        storage.touchMachines();
    }

    // ---------------- display entities ----------------

    /** CropStickDisplay: 4 upright corner sticks; cross-crop adds 4 flat. */
    private static void spawnStickDisplays(ServerLevel level, BlockPos pos,
            CompoundTag st, int sticks) {
        ListTag list = st.getListOrEmpty(K_DISPLAYS);
        if (sticks == 1) {
            float lean = (float) Math.toRadians(45);
            double[][] corners = {
                    {-0.45, -0.47}, {0.45, -0.47},
                    {-0.45, 0.47}, {0.45, 0.47}};
            for (int i = 0; i < corners.length; i++) {
                Quaternionf q = new Quaternionf()
                        .rotateY((float) Math.toRadians(45 + 90.0f * i))
                        .rotateZ(lean);
                list.add(StringTag.valueOf(spawnDisplay(level,
                        new ItemStack(Items.STICK),
                        pos.getX() + 0.5 + corners[i][0], pos.getY() + 0.5,
                        pos.getZ() + 0.5 + corners[i][1], q, 1.0f)
                        .getUUID().toString()));
            }
        } else {
            // Cross-crop: 4 flat sticks across the top of the block — a Z-run
            // pair and an X-run pair, each rotated 45 degrees around Y.
            Quaternionf flatZ = new Quaternionf()
                    .rotateY((float) Math.toRadians(45))
                    .rotateX((float) Math.toRadians(90));
            Quaternionf flatX = new Quaternionf()
                    .rotateY((float) Math.toRadians(135))
                    .rotateX((float) Math.toRadians(90));
            double[][] spots = {
                    {0, -0.45, 0}, {0, 0.45, 0},   // {ox, oz, axis:0=Z,1=X}
                    {-0.45, 0, 1}, {0.45, 0, 1}};
            for (double[] s : spots) {
                Quaternionf q = s[2] == 0 ? flatZ : flatX;
                list.add(StringTag.valueOf(spawnDisplay(level,
                        new ItemStack(Items.STICK),
                        pos.getX() + 0.5 + s[0], pos.getY() + 1.0,
                        pos.getZ() + 0.5 + s[1], q, 1.0f)
                        .getUUID().toString()));
            }
        }
        st.put(K_DISPLAYS, list);
    }

    /** Upstream swaps the head for a dripleaf display at stage 1; we keep the
     * head (vanilla-client rule) and float the sprout just above it. */
    private static void spawnPlantDisplay(ServerLevel level, BlockPos pos,
            CompoundTag st) {
        Display.ItemDisplay d = spawnDisplay(level,
                new ItemStack(Items.SMALL_DRIPLEAF),
                pos.getX() + 0.5, pos.getY() + 0.55, pos.getZ() + 0.5,
                new Quaternionf(), 0.9f);
        st.putString(K_PLANT_DISPLAY, d.getUUID().toString());
    }

    private static void spawnDropDisplay(ServerLevel level, BlockPos pos,
            CompoundTag st, String dropId) {
        ItemStack drop = produceStack(dropId);
        if (drop.isEmpty()) {
            return;
        }
        Display.ItemDisplay d = spawnDisplay(level, drop,
                pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5,
                new Quaternionf(), 0.3f);
        st.putString(K_DROP_DISPLAY, d.getUUID().toString());
    }

    private static Display.ItemDisplay spawnDisplay(ServerLevel level,
            ItemStack stack, double x, double y, double z, Quaternionf rotation,
            float scale) {
        // cosmetic growth visuals — skipped in gametest runs: the entity cull
        // discards aged entities, so displays respawn-churn every cycle and the
        // construction cost compounds across thousands of crop blocks
        if (Boolean.getBoolean("slimefun.gametest")) {
            return new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
        }
        Display.ItemDisplay d = new Display.ItemDisplay(
                EntityTypes.ITEM_DISPLAY, level);
        d.getSlot(0).set(stack);
        d.setPos(x, y, z);
        d.setNoGravity(true);
        d.setTransformation(new Transformation(new Vector3f(), rotation,
                new Vector3f(scale, scale, scale), new Quaternionf()));
        level.addFreshEntity(d);
        return d;
    }

    private static List<UUID> displayUuids(CompoundTag st) {
        List<UUID> out = new ArrayList<>();
        for (net.minecraft.nbt.Tag t : st.getListOrEmpty(K_DISPLAYS)) {
            String s = t.asString().orElse("");
            try {
                out.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (String k : List.of(K_PLANT_DISPLAY, K_DROP_DISPLAY)) {
            String s = st.getStringOr(k, "");
            if (!s.isEmpty()) {
                try {
                    out.add(UUID.fromString(s));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return out;
    }

    private static void discardUuid(ServerLevel level, CompoundTag st,
            String key) {
        String s = st.getStringOr(key, "");
        st.remove(key);
        if (!s.isEmpty()) {
            try {
                Entity e = level.getEntity(UUID.fromString(s));
                if (e != null) {
                    e.discard();
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private static void discardDisplays(ServerLevel level, CompoundTag st,
            String key) {
        for (net.minecraft.nbt.Tag t : st.getListOrEmpty(key)) {
            try {
                Entity e = level.getEntity(UUID.fromString(t.asString().orElse("")));
                if (e != null) {
                    e.discard();
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        st.remove(key);
    }

    // ---------------- helpers ----------------

    private static PlantInfo harvestablePlant(ItemStack seed) {
        String id = SlimefunItems.idOf(seed);
        PlantInfo info = id == null ? null : PLANTS.get(id);
        return info == null || info.drops().isEmpty() ? null : info;
    }

    public static boolean isHarvestableSeed(ItemStack seed) {
        return harvestablePlant(seed) != null;
    }

    public static List<ItemStack> rollClocheProduce(ItemStack seed, RandomSource random) {
        PlantInfo info = harvestablePlant(seed);
        if (info == null) {
            return List.of();
        }
        CultivationProfile profile = CultivationProfile.fromSeed(seed);
        if (random.nextDouble() >= profile.growthRate(info.rate())) {
            return List.of();
        }
        Drop d = rollDrop(info, random);
        return d == null ? List.of() : produceStacks(d.itemId(), profile.yield(d.amount()));
    }

    private static List<ItemStack> produceStacks(String id, int amount) {
        ItemStack template = produceStack(id);
        if (template.isEmpty()) {
            return List.of();
        }
        List<ItemStack> stacks = new ArrayList<>();
        while (amount > 0) {
            int size = Math.min(amount, template.getMaxStackSize());
            stacks.add(template.copyWithCount(size));
            amount -= size;
        }
        return stacks;
    }

    private static ItemStack produceStack(String id) {
        if (SlimefunItems.get(id) != null) {
            return SlimefunItems.stack(id);
        }
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Drop rollDrop(PlantInfo info,
            net.minecraft.util.RandomSource random) {
        int total = 0;
        for (Drop d : info.drops()) {
            total += d.weight();
        }
        if (total <= 0) {
            return null;
        }
        int r = random.nextInt(total);
        for (Drop d : info.drops()) {
            r -= d.weight();
            if (r < 0) {
                return d;
            }
        }
        return info.drops().get(0);
    }

    private static void dust(ServerLevel level, double x, double y, double z,
            int rgb, int count) {
        level.sendParticles(new DustParticleOptions(rgb, 0.8f),
                x, y, z, count, 0.25, 0.25, 0.25, 0.0);
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    private static String posKey(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
