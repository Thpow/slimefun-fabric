package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Port of Sefiraat's CrystamaeHistoria core loop (Realisation Altar).
 *
 * <p>Upstream (https://github.com/Sefiraat/CrystamaeHistoria) is a GUI-driven
 * pipeline: the Chronicler Panel turns blocks into "storied" items over time,
 * the Realisation Altar converts each stored story into an amethyst bud that
 * matures (small -> medium -> large) and drops story shards (Crystamae
 * crystals) when the large bud is broken. This port keeps the observable
 * realisation loop without menus or per-stack story PDC:
 *
 * <ul>
 *   <li>Right-click a placed {@code CRY_REALISATION_ALTAR_1..5} while holding
 *       an item to consume one item and "realise" it. Items may only be
 *       realised when the material's upstream block tier (blocks.yml) is
 *       {@code <= altarTier + 1}, exactly as upstream
 *       {@code RealisationAltarCache#processItem} gates it. Tiers 1-2 are
 *       the default for everything not listed below (they are accepted by
 *       every altar anyway, so only tiers 3-5 are tabulated). Items not
 *       present in upstream blocks.yml (incl. all Slimefun items) are
 *       treated as tier 1.</li>
 *   <li>Each realised item tries to spawn a small amethyst bud on a solid
 *       block within the same X/Z window as upstream ({@code [-3..3]} at the
 *       altar's Y). Buds grow small -> medium (1/10 per pass) -> large
 *       (1/20 per pass), matching {@code RealisationAltarCache#tryGrow}.</li>
 *   <li>Breaking a tracked large bud cancels the vanilla break and drops one
     *       Crystamae crystal; the bud remembers the rarity rolled at
     *       realisation time from the consumed item's upstream per-tier
     *       {@code StoryChances} and a uniformly random element (upstream picks
     *       element from the consumed item's upstream block-story shard
     *       profile.</li>
 *   <li>Per-player realised progress ({@code TIMES_REALISED} per item id and
 *       a distinct-story count, mirroring upstream {@code PlayerStatistics})
 *       is persisted under {@code machines/crystamae_player:<uuid>} and
 *       reported in chat.</li>
 *   <li>Tier 5 altars pick up items tossed on top, like upstream
 *       {@code tryInsertItem}, crediting the block owner.</li>
 *   <li>Breaking an altar removes its realised buds (upstream
 *       {@code kill()}).</li>
 * </ul>
 *
 * <p>Not implemented (needs systems outside this file's scope): Chronicler
 * Panel story generation, Liquefaction Basin, staves/charged plates/spell
 * casting (the addon data defines no castable spell items), runes.
 *
 * <p>Central wiring (SlimefunMod) calls {@link #onInitialize()}.
 */
public final class CrystamaeHistoriaMechanics implements ModInitializer {

    /** CRY_REALISATION_ALTAR_1..5 -> altar tier (upstream constructor arg). */
    private static final Map<String, Integer> ALTARS = Map.of(
            "CRY_REALISATION_ALTAR_1", 1,
            "CRY_REALISATION_ALTAR_2", 2,
            "CRY_REALISATION_ALTAR_3", 3,
            "CRY_REALISATION_ALTAR_4", 4,
            "CRY_REALISATION_ALTAR_5", 5);

    /** CRY_LIQUEFACTION_BASIN_1..5 -> basin tier. */
    private static final Map<String, Integer> BASINS = Map.of(
            "CRY_LIQUEFACTION_BASIN_1", 1,
            "CRY_LIQUEFACTION_BASIN_2", 2,
            "CRY_LIQUEFACTION_BASIN_3", 3,
            "CRY_LIQUEFACTION_BASIN_4", 4,
            "CRY_LIQUEFACTION_BASIN_5", 5);

    /** Upstream StoryType order used by blocks.yml shard vectors and crystal ids. */
    private static final String[] ELEMENTS = {
        "ELEMENTAL", "MECHANICAL", "ALCHEMICAL", "HISTORICAL", "HUMAN",
        "ANIMAL", "CELESTIAL", "VOID", "PHILOSOPHICAL"
    };

    /** Crystal rarities reachable through StoryChances rolls (not UNIQUE). */
    private static final String[] RARITIES = {
        "COMMON", "UNCOMMON", "RARE", "EPIC", "MYTHICAL"
    };

    /**
     * Upstream StoriesManager#fillBlockTierMap: per block tier, the percent
     * chances of drawing a {common, uncommon, rare, epic, mythical} story.
     * UNIQUE stories are per-block and out of scope for this port.
     */
    private static final int[][] STORY_CHANCES = {
        {85, 15, 0, 0, 0},    // tier 1
        {70, 25, 5, 0, 0},    // tier 2
        {50, 35, 10, 5, 0},   // tier 3
        {25, 40, 20, 10, 5},  // tier 4
        {5, 30, 30, 20, 15}   // tier 5
    };

    // Upstream blocks.yml materials with tier >= 3 (tiers 1-2 are implicit
    // defaults; every altar accepts them so they need no table).
    private static final String[] TIER_3 = {
        "ACTIVATOR_RAIL", "ANVIL", "BLUE_ICE", "BREWING_STAND", "CHIPPED_ANVIL",
        "CHISELED_QUARTZ_BLOCK", "COPPER_BLOCK", "CREEPER_HEAD", "DEEPSLATE_DIAMOND_ORE",
        "DEEPSLATE_GOLD_ORE", "DEEPSLATE_LAPIS_ORE", "DETECTOR_RAIL", "DIAMOND", "DIAMOND_ORE",
        "EMERALD", "ENCHANTED_BOOK", "ENCHANTING_TABLE", "EXPERIENCE_BOTTLE",
        "FERMENTED_SPIDER_EYE", "FURNACE_MINECART", "GOLDEN_APPLE", "GOLDEN_AXE",
        "GOLDEN_BOOTS", "GOLDEN_CHESTPLATE", "GOLDEN_HELMET", "GOLDEN_HOE",
        "GOLDEN_HORSE_ARMOR", "GOLDEN_LEGGINGS", "GOLDEN_PICKAXE", "GOLDEN_SHOVEL",
        "GOLDEN_SWORD", "GOLD_BLOCK", "GOLD_ORE", "HOPPER_MINECART", "IRON_AXE",
        "IRON_BLOCK", "IRON_BOOTS", "IRON_CHESTPLATE", "IRON_HELMET", "IRON_HOE",
        "IRON_HORSE_ARMOR", "IRON_LEGGINGS", "IRON_PICKAXE", "IRON_SHOVEL", "IRON_SWORD",
        "LAPIS_BLOCK", "MUSIC_DISC_PIGSTEP", "NAME_TAG", "NAUTILUS_SHELL", "NETHERITE_SCRAP",
        "NETHER_GOLD_ORE", "OXIDIZED_COPPER", "QUARTZ_BLOCK", "QUARTZ_BRICKS", "RAW_GOLD_BLOCK",
        "REDSTONE_BLOCK", "RESPAWN_ANCHOR", "SMOOTH_QUARTZ", "SPAWNER", "STICKY_PISTON",
        "TNT_MINECART", "TOTEM_OF_UNDYING", "TURTLE_HELMET", "WAXED_COPPER_BLOCK",
        "WAXED_EXPOSED_COPPER", "WAXED_OXIDIZED_COPPER", "WAXED_WEATHERED_COPPER",
        "WEATHERED_COPPER", "WITHER_SKELETON_SKULL"
    };
    private static final String[] TIER_4 = {
        "ANCIENT_DEBRIS", "CONDUIT", "DEEPSLATE_EMERALD_ORE", "DIAMOND_AXE",
        "DIAMOND_BLOCK", "DIAMOND_BOOTS", "DIAMOND_CHESTPLATE", "DIAMOND_HELMET",
        "DIAMOND_HOE", "DIAMOND_HORSE_ARMOR", "DIAMOND_LEGGINGS", "DIAMOND_PICKAXE",
        "DIAMOND_SHOVEL", "DIAMOND_SWORD", "DRAGON_BREATH", "ELYTRA", "EMERALD_BLOCK",
        "EMERALD_ORE", "ENDER_CHEST", "HEART_OF_THE_SEA", "LODESTONE", "NETHERITE_INGOT",
        "TRIDENT"
    };
    private static final String[] TIER_5 = {
        "DRAGON_EGG", "DRAGON_HEAD", "ENCHANTED_GOLDEN_APPLE", "END_CRYSTAL",
        "NETHERITE_AXE", "NETHERITE_BLOCK", "NETHERITE_BOOTS", "NETHERITE_CHESTPLATE",
        "NETHERITE_HELMET", "NETHERITE_HOE", "NETHERITE_LEGGINGS", "NETHERITE_PICKAXE",
        "NETHERITE_SHOVEL", "NETHERITE_SWORD", "NETHER_STAR"
    };

    private static final Map<String, Integer> MATERIAL_TIERS = buildMaterialTiers();
    /** Story shard vectors loaded verbatim from upstream blocks.yml. */
    private static final Map<String, int[]> BLOCK_SHARDS = loadBlockShardProfiles();

    /** SlimefunStorage machine-state keys. */
    private static final String PLAYER_STATE = "crystamae_player:";
    private static final String ALTAR_STATE = "crystamae_altar:";
    private static final String BUD_INDEX = "crystamae_buds";

    /** Growth pass interval in ticks (upstream ticks ~every 0.5s; 20 is bounded). */
    private static final int GROW_INTERVAL = 20;

    /** Pending altar breaks captured BEFORE the block map entry is removed. */
    private static final Map<UUID, BlockPos> BROKEN_ALTARS = new HashMap<>();

    @Override
    public void onInitialize() {
        new CrystamaeHistoriaMagic().onInitialize();
        UseBlockCallback.EVENT.register(CrystamaeHistoriaMechanics::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(CrystamaeHistoriaMechanics::onBeforeBreak);
        PlayerBlockBreakEvents.AFTER.register(CrystamaeHistoriaMechanics::onAfterBreak);
        ServerTickEvents.END_SERVER_TICK.register(CrystamaeHistoriaMechanics::onTick);
    }

    // ---------------- realisation ----------------

    private static InteractionResult onUseBlock(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String slimefunId = SlimefunBlocks.idAt(level, pos);
        Integer altarTier = slimefunId != null ? ALTARS.get(slimefunId) : null;
        Integer basinTier = slimefunId != null ? BASINS.get(slimefunId) : null;
        if (altarTier != null && !player.isShiftKeyDown()) {
            ItemStack held = player.getItemInHand(hand);
            String heldSf = SlimefunItems.idOf(held);
            // Held placeable sf blocks place normally (upstream had a GUI, so
            // this conflict never existed there).
            if (heldSf != null && isPlaceable(heldSf)) {
                return InteractionResult.PASS;
            }
            if (held.isEmpty()) {
                reportProgress(sp, level, altarTier);
                return InteractionResult.SUCCESS;
            }
            int itemTier = materialTier(held, heldSf);
            if (itemTier > Math.min(altarTier + 1, 5)) {
                tell(sp, "This altar cannot realise "
                        + held.getHoverName().getString() + " (item tier " + itemTier
                        + " — it needs a tier " + (itemTier - 1) + "+ altar).");
                return InteractionResult.FAIL;
            }
            held.shrink(1);
            realise(level, pos, altarTier, held, heldSf, itemTier, player.getUUID(), sp);
            return InteractionResult.SUCCESS;
        } else if (basinTier != null) {
            // TODO: implement liquefaction basin logic
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /**
     * Consumes one already-shrunk copy's worth of story: records per-player
     * realisation progress and tries to grow a realised amethyst bud.
     */
    private static void realise(Level level, BlockPos altarPos, int altarTier,
            ItemStack consumed, String consumedSf, int itemTier, UUID owner,
            ServerPlayer notify) {
        String dim = dimKey(level);
        String altarKey = dim + ";" + altarPos.getX() + ";" + altarPos.getY()
                + ";" + altarPos.getZ();
        String itemKey = consumedSf != null
                ? consumedSf
                : BuiltInRegistries.ITEM.getKey(consumed.getItem()).toString();
        SlimefunStorage st = SlimefunStorage.get(level.getServer());

        // PlayerStatistics#addRealisation: TIMES_REALISED per material.
        CompoundTag playerState = st.machineState(PLAYER_STATE + owner);
        CompoundTag items = playerState.getCompoundOrEmpty("items");
        int times = items.getIntOr(itemKey, 0) + 1;
        items.putInt(itemKey, times);
        playerState.put("items", items);
        int total = playerState.getIntOr("total", 0) + 1;
        playerState.putInt("total", total);

        // RealisationAltarCache#processItem: pick a random spot in [-3..3]
        // on the altar's Y that is empty with a solid block below.
        BlockPos budPos = null;
        for (int i = 0; i < 8 && budPos == null; i++) {
            int dx = level.getRandom().nextInt(-3, 4);
            int dz = level.getRandom().nextInt(-3, 4);
            BlockPos candidate = altarPos.offset(dx, 0, dz);
            if (level.getBlockState(candidate).isAir()
                    && level.getBlockState(candidate.below()).isSolidRender()) {
                budPos = candidate;
            }
        }
        if (budPos != null) {
            level.setBlock(budPos, Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), 3);
            int rarity = rollRarity(itemTier, level);
            int element = rollShardElement(consumed, level);
            CompoundTag index = st.machineState(BUD_INDEX);
            CompoundTag bud = new CompoundTag();
            bud.putString("a", altarKey);
            bud.putInt("r", rarity);
            bud.putInt("e", element);
            index.put(posKey(dim, budPos), bud);
            CompoundTag altarState = st.machineState(ALTAR_STATE + altarKey);
            ListTag buds = altarState.getListOrEmpty("buds");
            buds.add(StringTag.valueOf(posKey(dim, budPos)));
            altarState.put("buds", buds);
            spawnParticles(level, budPos.getX() + 0.5, budPos.getY() + 0.2,
                    budPos.getZ() + 0.5, ParticleTypes.CRIMSON_SPORE, 3);
        }
        st.touchMachines();

        spawnParticles(level, altarPos.getX() + 0.5, altarPos.getY() + 0.2,
                altarPos.getZ() + 0.5,
                net.minecraft.core.particles.ColorParticleOption.create(
                        ParticleTypes.FLASH, 0xFFFFF0), 2);
        if (notify != null) {
            String name = consumed.getHoverName().getString();
            int unique = items.keySet().size();
            if (times == 1) {
                tell(notify, "The altar realises " + name
                        + " — a new story is recorded. (" + unique
                        + " unique stories realised)");
            } else {
                tell(notify, "The altar realises " + name + " (x" + times
                        + "). " + unique + " unique stories realised.");
            }
        }
    }

    /**
     * Upstream StoryShardProfile drops per-element crystal amounts from the
     * story's nine-value shard list. The equivalent selectable element is
     * therefore weighted by the positive shard counts, not uniformly picked.
     * Items without a block-story definition use the addon input fallback
     * distribution (all nine equally likely), as no story profile exists.
     */
    private static int rollShardElement(ItemStack stack, Level level) {
        if (SlimefunItems.idOf(stack) == null) {
            String material = BuiltInRegistries.ITEM.getKey(stack.getItem())
                    .getPath().toUpperCase(Locale.ROOT);
            int[] profile = BLOCK_SHARDS.get(material);
            if (profile != null) {
                int total = 0;
                for (int weight : profile) {
                    total += weight;
                }
                if (total > 0) {
                    int roll = level.getRandom().nextInt(total);
                    for (int i = 0; i < profile.length; i++) {
                        roll -= profile[i];
                        if (roll < 0) {
                            return i;
                        }
                    }
                }
            }
        }
        return level.getRandom().nextInt(ELEMENTS.length);
    }

    private static Map<String, int[]> loadBlockShardProfiles() {
        Map<String, int[]> profiles = new HashMap<>();
        try (var in = CrystamaeHistoriaMechanics.class.getResourceAsStream(
                "/slimefun/crystamaehistoria_block_shards.json")) {
            if (in == null) {
                throw new IllegalStateException("Missing Crystamae shard profile resource");
            }
            var root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (var entry : root.entrySet()) {
                var values = entry.getValue().getAsJsonArray();
                if (values.size() != ELEMENTS.length) {
                    throw new IllegalStateException("Invalid Crystamae shard profile: " + entry.getKey());
                }
                int[] profile = new int[values.size()];
                for (int i = 0; i < profile.length; i++) {
                    profile[i] = values.get(i).getAsInt();
                }
                profiles.put(entry.getKey(), profile);
            }
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Failed to load Crystamae shard profiles", ex);
        }
        return Map.copyOf(profiles);
    }


    /** Upstream StoryChances cumulative roll for the consumed item's tier. */
    private static int rollRarity(int itemTier, Level level) {
        int[] chances = STORY_CHANCES[Math.min(Math.max(itemTier, 1), 5) - 1];
        int roll = level.getRandom().nextInt(100);
        int cumulative = 0;
        for (int i = 0; i < chances.length; i++) {
            cumulative += chances[i];
            if (roll < cumulative) {
                return i;
            }
        }
        return chances.length - 1;
    }

    private static void reportProgress(ServerPlayer player, Level level, int altarTier) {
        CompoundTag playerState = SlimefunStorage.get(level.getServer())
                .machineState(PLAYER_STATE + player.getUUID());
        CompoundTag items = playerState.getCompoundOrEmpty("items");
        tell(player, "Realisation Altar (tier " + altarTier + ", realises item tiers 1-"
                + Math.min(altarTier + 1, 5) + "). You have realised "
                + items.keySet().size() + " unique stories, "
                + playerState.getIntOr("total", 0) + " realisations in total.");
    }

    // ---------------- bud growth & tier-5 pickup ----------------

    private static void onTick(MinecraftServer server) {
        if (server.getTickCount() % GROW_INTERVAL != 0) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(server);
        java.util.Set<String> altarKeys = new java.util.HashSet<>();
        for (String tid : ALTARS.keySet()) altarKeys.addAll(st.keysWithId(tid));
        for (String ak : altarKeys) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, ak)) continue;
            String av = st.blockMap().get(ak);
            if (av == null) continue;
            var e = java.util.Map.entry(ak, av);
            Integer altarTier = ALTARS.get(e.getValue());
            if (altarTier == null) {
                continue;
            }
            String[] parts = e.getKey().split(";");
            if (parts.length != 4) {
                continue;
            }
            ServerLevel level = levelFor(server, parts[0]);
            if (level == null) {
                continue;
            }
            BlockPos altarPos;
            try {
                altarPos = new BlockPos(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            } catch (NumberFormatException ex) {
                continue;
            }
            growBuds(level, st, e.getKey(), altarPos);
            if (altarTier >= 5) {
                tryPickUp(level, st, altarPos, altarTier);
            }
        }
    }

    private static void growBuds(ServerLevel level, SlimefunStorage st,
            String altarKey, BlockPos altarPos) {
        CompoundTag altarState = st.machineState(ALTAR_STATE + altarKey);
        ListTag buds = altarState.getListOrEmpty("buds");
        if (buds.isEmpty()) {
            return;
        }
        String dim = dimKey(level);
        CompoundTag index = st.machineState(BUD_INDEX);
        ListTag kept = new ListTag();
        boolean dirty = false;
        for (Tag t : buds) {
            String key = t.asString().orElse("");
            BlockPos pos = unposKey(key);
            if (pos == null || !index.contains(key)) {
                dirty = true;
                continue;
            }
            if (!level.hasChunkAt(pos)) {
                kept.add(t);
                continue;
            }
            var state = level.getBlockState(pos);
            if (state.is(Blocks.SMALL_AMETHYST_BUD)) {
                if (level.getRandom().nextInt(10) == 0) {
                    level.setBlock(pos, Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState(), 3);
                    spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.2,
                            pos.getZ() + 0.5, ParticleTypes.CRIMSON_SPORE, 3);
                }
                kept.add(t);
            } else if (state.is(Blocks.MEDIUM_AMETHYST_BUD)) {
                if (level.getRandom().nextInt(20) == 0) {
                    level.setBlock(pos, Blocks.LARGE_AMETHYST_BUD.defaultBlockState(), 3);
                    spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.2,
                            pos.getZ() + 0.5, ParticleTypes.CRIMSON_SPORE, 3);
                }
                kept.add(t);
            } else if (state.is(Blocks.LARGE_AMETHYST_BUD)) {
                // summonFullyGrownParticles
                spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.2,
                        pos.getZ() + 0.5, ParticleTypes.WAX_OFF, 3);
                kept.add(t);
            } else {
                // Bud is gone (broken by other means, piston-pop, etc.).
                index.remove(key);
                dirty = true;
            }
        }
        if (dirty || kept.size() != buds.size()) {
            altarState.put("buds", kept);
            st.touchMachines();
        }
    }

    /** Tier-5 altars pick up items thrown on top (upstream tryInsertItem). */
    private static void tryPickUp(ServerLevel level, SlimefunStorage st,
            BlockPos altarPos, int altarTier) {
        AABB box = new AABB(
                altarPos.getX() + 0.2, altarPos.getY() + 1.0, altarPos.getZ() + 0.2,
                altarPos.getX() + 0.8, altarPos.getY() + 1.6, altarPos.getZ() + 0.8);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box,
                ItemEntity::isAlive);
        if (items.isEmpty()) {
            return;
        }
        ItemEntity entity = items.get(0);
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }
        String sf = SlimefunItems.idOf(stack);
        if (sf != null && isPlaceable(sf)) {
            return;
        }
        int itemTier = materialTier(stack, sf);
        if (itemTier > Math.min(altarTier + 1, 5)) {
            return; // upstream reject() drops it back out; here it just stays.
        }
        ItemStack one = stack.copyWithCount(1);
        if (stack.getCount() == 1) {
            entity.discard();
        } else {
            stack.shrink(1);
            entity.setItem(stack);
        }
        // Credit the block owner (SlimefunBlocks records the placer uuid).
        String ownerString = st.blockOwner(dimKey(level), altarPos.getX(),
                altarPos.getY(), altarPos.getZ());
        UUID owner;
        try {
            owner = UUID.fromString(ownerString);
        } catch (IllegalArgumentException ex) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        realise(level, altarPos, altarTier, one, sf, itemTier, owner, player);
    }

    // ---------------- crystal harvest & altar removal ----------------

    private static boolean onBeforeBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide()) {
            return true;
        }
        // Harvesting a realised large bud: cancel the vanilla break (upstream
        // CrystalBreakListener cancels + setType(AIR) to stop silk-touch
        // drops) and pop the Crystamae crystal instead.
        if (state.is(Blocks.LARGE_AMETHYST_BUD)) {
            String dim = dimKey(level);
            SlimefunStorage st = SlimefunStorage.get(level.getServer());
            CompoundTag index = st.machineState(BUD_INDEX);
            String key = posKey(dim, pos);
            CompoundTag bud = index.getCompoundOrEmpty(key);
            if (!bud.isEmpty()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                int rarity = Math.min(bud.getIntOr("r", 0), RARITIES.length - 1);
                int element = Math.min(bud.getIntOr("e", 0), ELEMENTS.length - 1);
                ItemStack crystal = SlimefunItems.stack(
                        "CRY_CRYSTAL_" + RARITIES[rarity] + "_" + ELEMENTS[element]);
                if (crystal.isEmpty()) {
                    crystal = new ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD);
                }
                Block.popResource(level, pos, crystal);
                index.remove(key);
                removeFromAltarList(st, bud.getStringOr("a", ""), key);
                st.touchMachines();
                return false;
            }
        }
        // Capture the altar id BEFORE SlimefunBlocks' AFTER handler clears
        // the block map, so buds can be killed after the break completes.
        String sfId = SlimefunBlocks.idAt(level, pos);
        if (sfId != null && ALTARS.containsKey(sfId)) {
            BROKEN_ALTARS.put(player.getUUID(), pos.immutable());
        }
        return true;
    }

    private static void onAfterBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide()) {
            return;
        }
        String dim = dimKey(level);
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        // Small/medium realised buds broken the vanilla way just lose their
        // tracking (upstream only intercepts large buds).
        if (state.is(Blocks.SMALL_AMETHYST_BUD) || state.is(Blocks.MEDIUM_AMETHYST_BUD)) {
            CompoundTag index = st.machineState(BUD_INDEX);
            String key = posKey(dim, pos);
            CompoundTag bud = index.getCompoundOrEmpty(key);
            if (!bud.isEmpty()) {
                index.remove(key);
                removeFromAltarList(st, bud.getStringOr("a", ""), key);
                st.touchMachines();
            }
        }
        // Upstream RealisationAltarCache#kill: breaking the altar removes
        // every realised bud it spawned.
        BlockPos broken = BROKEN_ALTARS.remove(player.getUUID());
        if (broken != null && broken.equals(pos)) {
            String altarKey = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            CompoundTag altarState = st.machineState(ALTAR_STATE + altarKey);
            ListTag buds = altarState.getListOrEmpty("buds");
            CompoundTag index = st.machineState(BUD_INDEX);
            for (Tag t : buds) {
                String key = t.asString().orElse("");
                BlockPos budPos = unposKey(key);
                if (budPos == null) {
                    continue;
                }
                var budState = level.getBlockState(budPos);
                if (budState.is(Blocks.SMALL_AMETHYST_BUD)
                        || budState.is(Blocks.MEDIUM_AMETHYST_BUD)
                        || budState.is(Blocks.LARGE_AMETHYST_BUD)) {
                    level.setBlock(budPos, Blocks.AIR.defaultBlockState(), 3);
                    spawnParticles(level, budPos.getX() + 0.5, budPos.getY() + 0.2,
                            budPos.getZ() + 0.5,
                            net.minecraft.core.particles.ColorParticleOption.create(
                                    ParticleTypes.FLASH, 0xFFFFF0), 2);
                }
                index.remove(key);
            }
            st.clearMachineState(ALTAR_STATE + altarKey);
            st.touchMachines();
        }
    }

    private static void removeFromAltarList(SlimefunStorage st, String altarKey,
            String budKey) {
        if (altarKey.isEmpty()) {
            return;
        }
        CompoundTag altarState = st.machineState(ALTAR_STATE + altarKey);
        ListTag buds = altarState.getListOrEmpty("buds");
        ListTag kept = new ListTag();
        for (Tag t : buds) {
            if (!budKey.equals(t.asString().orElse(""))) {
                kept.add(t);
            }
        }
        altarState.put("buds", kept);
    }

    // ---------------- helpers ----------------

    private static Map<String, Integer> buildMaterialTiers() {
        Map<String, Integer> map = new HashMap<>();
        for (String m : TIER_3) {
            map.put(m, 3);
        }
        for (String m : TIER_4) {
            map.put(m, 4);
        }
        for (String m : TIER_5) {
            map.put(m, 5);
        }
        return Map.copyOf(map);
    }

    /**
     * The upstream blocks.yml tier for a held item. Slimefun items and
     * vanilla items without a BlockDefinition are treated as tier 1.
     */
    private static int materialTier(ItemStack stack, String sfId) {
        if (sfId != null) {
            return 1;
        }
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem())
                .getPath().toUpperCase(Locale.ROOT);
        return MATERIAL_TIERS.getOrDefault(name, 1);
    }

    /** Mirrors Mechanics.isPlaceable so held sf blocks still place. */
    private static boolean isPlaceable(String id) {
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        return def != null && def.base() instanceof BlockItem
                && (def.itemClass() == null
                        || !SlimefunBlocks.NOT_PLACEABLE.contains(def.itemClass()));
    }

    private static ServerLevel levelFor(MinecraftServer server, String dim) {
        for (ServerLevel level : server.getAllLevels()) {
            if (dimKey(level).equals(dim)) {
                return level;
            }
        }
        return null;
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    private static String posKey(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static BlockPos unposKey(String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            return new BlockPos(Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void spawnParticles(Level level, double x, double y, double z,
            net.minecraft.core.particles.ParticleOptions type, int count) {
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(type, x, y, z, count, 0.4, 0.4, 0.4, 0.0);
        }
    }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal("Crystamae Historia: " + message));
    }
}
