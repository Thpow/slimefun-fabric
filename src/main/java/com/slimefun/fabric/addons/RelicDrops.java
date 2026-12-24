package com.slimefun.fabric.addons;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.TinkerPlacedBlocks;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Relics of Cthonia relic acquisition system, ported from upstream:
 *
 * <ul>
 *   <li>MiningListener — breaking natural blocks in the nether can drop relics; each relic
 *       has a per-relic dropChance and drops on a per-relic random subset of the 16 source
 *       materials. Max 2 relics per block. Player-placed blocks are excluded (anti-farm).</li>
 *   <li>MobListener — killing nether mobs (with a player killer) can drop relics the same way.</li>
 *   <li>PiglinMainListener — using a relic on an adult piglin starts a barter: after the vanilla
 *       admire delay the relic condition is rolled (success when roll &lt;= condition), and on
 *       success the piglin drops one random reward from the relic's rarity-tier reward list,
 *       amount = relic piglinRewardAmount. On failure the relic is lost with angry particles.</li>
 * </ul>
 *
 * <p>Each relic item carries its condition (1-99) in visible lore exactly like upstream
 * ("&lt;condition&gt;%") — mirrored in custom_data for machine reads only.
 *
 * <p>Per-relic drop chance, reward amount, source and reward tables live in
 * {@code config/slimefun/relic-settings.json} (upstream relic-settings.yml).
 *
 * <p>Deviations: upstream randomizes the default source/reward tables on first install; this
 * port derives those defaults from the overworld world seed. Placed-block tracking is in-memory
 * (as is upstream's block metadata). The piglin does not visually hold the relic during barter.
 */
public final class RelicDrops implements SlimefunAddon {

    /** relic id -> [chancePercent, piglinRewardAmount, dropSize, rarityTier(0=common..4=legendary)] */
    private static final Map<String, double[]> RELICS = new HashMap<>();

    static {
        // defaults verified against upstream core/Items.java constructor arguments
        relic("COMMON_RELIC_CTHONIAN_PEARL", 12.57, 3, 3, 0);
        relic("COMMON_RELIC_FISHING_SACK", 12.28, 3, 3, 0);
        relic("COMMON_RELIC_HEALING_POTION", 12.32, 3, 3, 0);
        relic("COMMON_RELIC_LEATHER_HELMET", 12.24, 3, 3, 0);
        relic("COMMON_RELIC_MUSHROOM", 12.18, 3, 3, 0);
        relic("COMMON_RELIC_PETTY_MARBLE_BLOCK", 12.53, 3, 3, 0);
        relic("COMMON_RELIC_RING_OF_SUFFERING", 12.54, 3, 3, 0);
        relic("UNCOMMON_RELIC_AGED_WINE", 9.32, 2, 3, 1);
        relic("UNCOMMON_RELIC_BLUE_GLOWSTONE", 9.02, 2, 3, 1);
        relic("UNCOMMON_RELIC_CTHONIAN_TOKEN", 9.01, 2, 3, 1);
        relic("UNCOMMON_RELIC_GRAY_BERRY", 9.38, 2, 3, 1);
        relic("UNCOMMON_RELIC_PINK_SALT", 9.15, 2, 3, 1);
        relic("UNCOMMON_RELIC_SKULL_HAT", 9.62, 2, 3, 1);
        relic("UNCOMMON_RELIC_TANZANITE_BLOCK", 9.32, 2, 3, 1);
        relic("RARE_RELIC_BLAZE_ASHES", 7.14, 1, 2, 2);
        relic("RARE_RELIC_CERULEAN_GEM", 7.05, 1, 2, 2);
        relic("RARE_RELIC_CROSSED_SWORDS", 7.54, 1, 2, 2);
        relic("RARE_RELIC_GOLDEN_JAR", 7.32, 1, 2, 2);
        relic("RARE_RELIC_HORN_OF_TAURUS", 7.54, 1, 2, 2);
        relic("RARE_RELIC_MARRIAGE_RING", 7.12, 1, 3, 2);
        relic("RARE_RELIC_TERRACOTTA_POT", 7.91, 1, 3, 2);
        relic("EPIC_RELIC_BOTTLE_O_POWER", 4.42, 1, 2, 3);
        relic("EPIC_RELIC_FLAWLESS_AQUA_GEM", 4.94, 1, 2, 3);
        relic("EPIC_RELIC_LUMINOUS_PEARL", 4.67, 1, 2, 3);
        relic("EPIC_RELIC_VALIANT_TALISMAN", 4.32, 1, 2, 3);
        relic("EPIC_RELIC_FERVOR_HELMET", 4.13, 1, 2, 3);
        relic("EPIC_RELIC_THUNDER_IN_A_BOTTLE", 4.34, 1, 2, 3);
        relic("LEGENDARY_RELIC_EYE_OF_SAURON", 1.12, 2, 2, 4);
        relic("LEGENDARY_RELIC_MYSTERIOUS_HOLOCRON", 1.24, 2, 2, 4);
        relic("LEGENDARY_RELIC_SKULL_OF_PROMETHEUS", 1.06, 2, 2, 4);
        relic("LEGENDARY_RELIC_MAGMA_GAUNTLET", 1.42, 2, 2, 4);
        relic("LEGENDARY_RELIC_GLAZING_PEARL", 1.35, 2, 2, 4);
        relic("LEGENDARY_RELIC_SAPPHIRE_RING", 1.02, 2, 2, 4);
    }

    private static void relic(String id, double chance, int amount, int size, int tier) {
        RELICS.put(id, new double[] {chance, amount, size, tier});
    }

    /** Upstream DEFAULT_BLOCK_SOURCES (AbstractRelic). */
    private static final String[] BLOCK_SOURCES = {
        "netherrack", "blackstone", "basalt", "magma_block",
        "soul_soil", "soul_sand", "nether_wart_block", "warped_wart_block",
        "crimson_nylium", "mycelium", "podzol", "warped_nylium",
        "gravel", "nether_gold_ore", "nether_quartz_ore", "ancient_debris"
    };

    /** Upstream nether_mobs.json. */
    private static final String[] NETHER_MOBS = {
        "piglin", "strider", "piglin_brute", "zoglin", "zombified_piglin", "hoglin",
        "magma_cube", "ghast", "blaze", "skeleton", "wither_skeleton"
    };

    /** Upstream piglin_barter_list.json, per rarity tier. */
    private static final String[][] BARTER_REWARDS = {
        {"COPPER_WIRE", "COPPER_INGOT", "SILVER_INGOT", "BOOKSHELF", "CLAY", "IRON_ORE", "GOLD_INGOT"},
        {"ALUMINUM_BRONZE_INGOT", "BRONZE_INGOT", "SWORD_OF_BEHEADING", "BASIC_CIRCUIT_BOARD", "REPEATER", "GOLD_ORE", "ELECTRIC_MOTOR"},
        {"CARBON", "SEISMIC_AXE", "ALUMINUM_BRASS_INGOT", "ENERGY_REGULATOR", "SYNTHETIC_SAPPHIRE", "ELECTRIC_DUST_WASHER", "SOLAR_GENERATOR_2"},
        {"SOLAR_GENERATOR_4", "SYNTHETIC_DIAMOND", "REDSTONE_ALLOY", "GILDED_IRON_CHESTPLATE", "EXPLOSIVE_BOW", "PROGRAMMABLE_ANDROID_2", "LARGE_CAPACITOR"},
        {"CARBONADO_EDGED_CAPACITOR", "REINFORCED_ALLOY_INGOT", "GOLD_12K_LEGGINGS", "ICY_BOW", "CARBONADO", "PROGRAMMABLE_ANDROID_3", "PLASTIC_SHEET"}
    };

    private static final String CONDITION_KEY = "relic_condition";
    private static final String SPAWNER_MOB_TAG = "slimefun.relics_spawner_mob";
    private static final Logger LOGGER = LoggerFactory.getLogger("slimefun/relics");

    private static final Set<GlobalPos> PLACER_PLACED = new HashSet<>();
    private static final Set<GlobalPos> PLACED_BREAKS = new HashSet<>();

    private static Map<String, Settings> settings;

    private record Settings(double dropChance, int rewardAmount, List<String> materials,
            List<String> mobs, List<String> rewards) {}
    /** Vanilla barter admire time is 119 ticks (PiglinAi.BARTER_ADMIRE_DURATION approximation). */
    private static final int BARTER_TICKS = 119;

    private static final Map<UUID, PendingTrade> PENDING_TRADES = new ConcurrentHashMap<>();

    private record PendingTrade(String relicId, int condition, int ticksLeft, String rewardId, int amount) {}

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        PlayerBlockBreakEvents.BEFORE.register(RelicDrops::beforeBreak);
        PlayerBlockBreakEvents.AFTER.register(RelicDrops::afterBreak);
        ServerLivingEntityEvents.AFTER_DEATH.register(RelicDrops::onDeath);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(RelicDrops::onDamage);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> reloadSettings());
        UseEntityCallback.EVENT.register(RelicDrops::onUseEntity);
        ServerTickEvents.END_SERVER_TICK.register(RelicDrops::tickTrades);
    }

    public static boolean isRelic(String id) {
        return id != null && RELICS.containsKey(id);
    }

    // ---------- per-relic settings (upstream relic-settings.yml) ----------

    public static Path settingsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("slimefun").resolve("relic-settings.json");
    }

    public static void reloadSettings() {
        settings = null;
    }

    private static Random seededRandom(ServerLevel level, String relicId, String salt) {
        long seed = level.getServer().overworld().getSeed();
        return new Random(seed ^ relicId.hashCode() ^ salt.hashCode());
    }

    /** Upstream initDefault*: defaultDropSize random ATTEMPTS with dedupe, so
     *  collisions shrink the subset below defaultDropSize. */
    private static List<String> randomSubset(Random random, String[] pool, int attempts) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            String pick = pool[random.nextInt(pool.length)];
            if (!out.contains(pick)) {
                out.add(pick);
            }
        }
        return out;
    }

    /** Loads the settings file, writing defaults for any missing entry. */
    private static Settings settings(ServerLevel level, String relicId) {
        if (settings == null) {
            settings = loadSettings(level);
        }
        return settings.get(relicId);
    }

    private static Map<String, Settings> loadSettings(ServerLevel level) {
        Path file = settingsFile();
        JsonObject root = new JsonObject();
        boolean writable = true;
        if (Files.exists(file)) {
            try {
                root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Unreadable {}, using default relic settings", file, e);
                writable = false;
            }
        }
        boolean changed = false;
        Map<String, Settings> loaded = new HashMap<>();
        for (var relic : RELICS.entrySet()) {
            String id = relic.getKey();
            double[] cfg = relic.getValue();
            int size = (int) cfg[2];
            JsonObject defaults = new JsonObject();
            defaults.addProperty("drop-chance", cfg[0]);
            defaults.addProperty("piglin-reward-amount", (int) cfg[1]);
            defaults.add("drops-on-mob", jsonArray(
                    randomSubset(seededRandom(level, id, "mobs"), NETHER_MOBS, size)));
            defaults.add("drops-on-material", jsonArray(
                    randomSubset(seededRandom(level, id, "materials"), BLOCK_SOURCES, size)));
            defaults.add("piglin-barter-rewards", jsonArray(randomSubset(
                    seededRandom(level, id, "rewards"), BARTER_REWARDS[(int) cfg[3]], size)));

            if (!root.has(id)) {
                root.add(id, new JsonObject());
                changed = true;
            }
            JsonObject section = root.get(id).isJsonObject() ? root.getAsJsonObject(id) : defaults;
            for (var entry : defaults.entrySet()) {
                if (!section.has(entry.getKey())) {
                    section.add(entry.getKey(), entry.getValue());
                    changed = true;
                }
            }
            try {
                loaded.put(id, parseSettings(section));
            } catch (RuntimeException e) {
                LOGGER.warn("Invalid settings for {} in {}, using defaults", id, file, e);
                loaded.put(id, parseSettings(defaults));
            }
        }
        if (changed && writable) {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root));
            } catch (IOException e) {
                LOGGER.warn("Could not write {}", file, e);
            }
        }
        return loaded;
    }

    private static Settings parseSettings(JsonObject section) {
        return new Settings(
                section.get("drop-chance").getAsDouble(),
                section.get("piglin-reward-amount").getAsInt(),
                strings(section, "drops-on-material").stream().map(RelicDrops::path).toList(),
                strings(section, "drops-on-mob").stream().map(RelicDrops::path).toList(),
                strings(section, "piglin-barter-rewards").stream()
                        .map(id -> id.toUpperCase(Locale.ROOT))
                        .filter(id -> {
                            boolean known = !rewardStack(id, 1).isEmpty();
                            if (!known) {
                                LOGGER.warn("Unknown piglin barter reward '{}'", id);
                            }
                            return known;
                        })
                        .toList());
    }

    private static String path(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    private static List<String> strings(JsonObject section, String key) {
        List<String> out = new ArrayList<>();
        for (JsonElement element : section.getAsJsonArray(key)) {
            out.add(element.getAsString().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static JsonArray jsonArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    // ---------- relic stack creation with visible condition ----------

    /** Create a relic stack with random condition 1-99 visible in lore (upstream randomRelic). */
    public static ItemStack randomRelic(String relicId, net.minecraft.util.RandomSource random) {
        ItemStack stack = SlimefunItems.stack(relicId);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int condition = 1 + random.nextInt(99);
        applyCondition(stack, condition);
        return stack;
    }

    public static void applyCondition(ItemStack stack, int condition) {
        // visible lore line carrying the condition, exactly as upstream shows "<condition>%"
        ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new ArrayList<>(lore.lines());
        lines.add(Component.literal("§d" + condition + "%"));
        stack.set(DataComponents.LORE, new ItemLore(lines));
        // machine-readable mirror of the same visible state, MERGED into existing
        // custom_data — never replace it wholesale or the slimefun identity id is wiped
        var existing = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        existing.putInt(CONDITION_KEY, condition);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(existing));
    }

    public static int conditionOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return 0;
        }
        return data.copyTag().getIntOr(CONDITION_KEY, 0);
    }

    // ---------- mining drops ----------

    /** Block placers bypass BlockItem.place (upstream BlockPlacerPlaceEvent). */
    public static void markPlacerPlaced(Level level, BlockPos pos) {
        PLACER_PLACED.add(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    // the placed marker is read before the break, while nothing has cleared it yet
    private static boolean beforeBreak(Level level, Player player, BlockPos pos,
            BlockState state, BlockEntity blockEntity) {
        if (level instanceof ServerLevel) {
            GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
            if (TinkerPlacedBlocks.isPlaced(level, pos) || PLACER_PLACED.contains(key)) {
                PLACED_BREAKS.add(key);
            } else {
                PLACED_BREAKS.remove(key);
            }
        }
        return true;
    }

    private static void afterBreak(Level level, Player player, BlockPos pos,
            BlockState state, BlockEntity blockEntity) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
        boolean placed = PLACED_BREAKS.remove(key);
        PLACER_PLACED.remove(key);
        if (placed) {
            if (!player.hasCorrectToolForDrops(state)) {
                TinkerPlacedBlocks.unmark(level, pos);
            }
            return; // player-placed: no relics, upstream anti-farm
        }
        if (level.dimension() != Level.NETHER || !Addons.isEnabled("relicsofcthonia")) {
            return;
        }
        rollMiningDrop(serverLevel, pos, state.getBlock());
    }

    /** Core mining-drop roll, upstream MiningListener semantics minus the dimension gate
     *  (separated so GameTests in the test dimension can exercise the real path). */
    public static int rollMiningDrop(ServerLevel serverLevel, BlockPos pos, Block block) {
        String blockId = BuiltInRegistries.BLOCK.getKey(block).getPath();
        int dropped = 0;
        List<String> relicIds = shuffledRelicIds(serverLevel);
        for (String relicId : relicIds) {
            Settings cfg = settings(serverLevel, relicId);
            if (!cfg.materials().contains(blockId)) {
                continue;
            }
            double chance = cfg.dropChance() / 100.0;
            if (serverLevel.getRandom().nextDouble() < chance) {
                ItemStack drop = randomRelic(relicId, serverLevel.getRandom());
                if (!drop.isEmpty()) {
                    spawnDrop(serverLevel, pos, drop);
                    if (++dropped >= 2) {
                        break;
                    }
                }
            }
        }
        return dropped;
    }

    // ---------- mob drops ----------

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel serverLevel)
                || entity instanceof Player
                || serverLevel.dimension() != Level.NETHER
                || !(entity.getKillCredit() instanceof Player)
                || entity.entityTags().contains(SPAWNER_MOB_TAG)
                || !Addons.isEnabled("relicsofcthonia")) {
            return;
        }
        rollMobDrop(serverLevel, entity);
    }

    /** Upstream MobListener#onMobSpawn: nether spawner mobs never drop relics. */
    public static void markSpawnerMob(Entity entity) {
        if (entity.level().dimension() == Level.NETHER) {
            entity.getSelfAndPassengers().forEach(e -> e.addTag(SPAWNER_MOB_TAG));
        }
    }

    /** Core mob-drop roll minus the dimension gate (test-visible). */
    public static int rollMobDrop(ServerLevel serverLevel, LivingEntity entity) {
        String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        int dropped = 0;
        for (String relicId : shuffledRelicIds(serverLevel)) {
            Settings cfg = settings(serverLevel, relicId);
            if (!cfg.mobs().contains(mobId)) {
                continue;
            }
            double chance = cfg.dropChance() / 100.0;
            if (serverLevel.getRandom().nextDouble() < chance) {
                ItemStack drop = randomRelic(relicId, serverLevel.getRandom());
                if (!drop.isEmpty()) {
                    entity.spawnAtLocation(serverLevel, drop);
                    if (++dropped >= 2) {
                        break;
                    }
                }
            }
        }
        return dropped;
    }

    private static List<String> shuffledRelicIds(ServerLevel level) {
        List<String> ids = new ArrayList<>(RELICS.keySet());
        java.util.Collections.shuffle(ids, new java.util.Random(level.getRandom().nextInt()));
        return ids;
    }

    // ---------- piglin bartering ----------

    private static InteractionResult onUseEntity(
            Player player, Level level, InteractionHand hand, Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (level.isClientSide()
                || !(level instanceof ServerLevel serverLevel)
                || !(entity instanceof Piglin piglin)
                || !piglin.isAdult()
                || !Addons.isEnabled("relicsofcthonia")) {
            return InteractionResult.PASS;
        }
        // upstream cancels every interaction with a piglin that is trading a relic
        if (PENDING_TRADES.containsKey(piglin.getUUID())) {
            return InteractionResult.FAIL;
        }
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String relicId = SlimefunItems.idOf(held);
        // vanilla PiglinAi#canAdmire: not while admiring or after being hurt
        if (!isRelic(relicId)
                || piglin.getBrain().hasMemoryValue(MemoryModuleType.ADMIRING_ITEM)
                || piglin.getBrain().hasMemoryValue(MemoryModuleType.ADMIRING_DISABLED)) {
            return InteractionResult.PASS;
        }
        startTrade(serverLevel, piglin, held, relicId);
        return InteractionResult.CONSUME;
    }

    /** Upstream PiglinMainListener#onDamage: being hit by an entity cancels the trade and,
     *  as with a vanilla barter, the relic is not returned. */
    private static void onDamage(LivingEntity entity, DamageSource source,
            float baseDamage, float damageTaken, boolean blocked) {
        if (source.getEntity() != null || source.getDirectEntity() != null) {
            PENDING_TRADES.remove(entity.getUUID());
        }
    }

    /** Barter start minus interact-event plumbing (test-visible). Consumes one relic item. */
    public static void startTrade(ServerLevel serverLevel, Piglin piglin, ItemStack held, String relicId) {
        int condition = conditionOf(held);
        Settings cfg = settings(serverLevel, relicId);
        List<String> rewards = cfg.rewards();
        if (rewards.isEmpty()) {
            return;
        }
        String rewardId = rewards.get(serverLevel.getRandom().nextInt(rewards.size()));
        // consume the relic up front (upstream: piglin takes it as barter input)
        held.shrink(1);
        PENDING_TRADES.put(piglin.getUUID(),
                new PendingTrade(relicId, condition, BARTER_TICKS, rewardId, cfg.rewardAmount()));
        piglin.getNavigation().stop();
    }

    public static void tickTrades(net.minecraft.server.MinecraftServer server) {
        if (PENDING_TRADES.isEmpty()) {
            return;
        }
        for (var it = PENDING_TRADES.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            PendingTrade trade = entry.getValue();
            Entity entity = null;
            for (ServerLevel level : server.getAllLevels()) {
                entity = level.getEntity(entry.getKey());
                if (entity != null) {
                    break;
                }
            }
            if (!(entity instanceof Piglin piglin) || !piglin.isAlive()) {
                it.remove(); // piglin gone: trade voids, upstream clears state on damage/death
                continue;
            }
            int left = trade.ticksLeft() - 1;
            if (left > 0) {
                entry.setValue(new PendingTrade(trade.relicId(), trade.condition(), left,
                        trade.rewardId(), trade.amount()));
                continue;
            }
            it.remove();
            ServerLevel level = (ServerLevel) piglin.level();
            // upstream: fail when random 0-99 > condition
            if (level.getRandom().nextInt(100) > trade.condition()) {
                level.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                        piglin.getX(), piglin.getY() + 2.2, piglin.getZ(), 1, 0, 0, 0, 0);
                piglin.playSound(net.minecraft.sounds.SoundEvents.PIGLIN_ANGRY, 1.0F, 1.0F);
                continue;
            }
            ItemStack reward = rewardStack(trade.rewardId(), trade.amount());
            if (reward.isEmpty()) {
                continue;
            }
            while (!reward.isEmpty()) {
                level.addFreshEntity(new ItemEntity(level, piglin.getX(), piglin.getY() + 1.0,
                        piglin.getZ(), reward.split(reward.getMaxStackSize())));
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    piglin.getX(), piglin.getY() + 2.2, piglin.getZ(), 1, 0, 0, 0, 0);
            piglin.playSound(net.minecraft.sounds.SoundEvents.PIGLIN_ADMIRING_ITEM, 1.0F, 1.0F);
        }
    }

    /** Resolve a reward id that may be a slimefun item or a vanilla item (BOOKSHELF, CLAY...). */
    static ItemStack rewardStack(String id, int amount) {
        try {
            // a namespace always means the registry item, never a same-named slimefun one
            ItemStack stack = id.contains(":") ? ItemStack.EMPTY : SlimefunItems.stack(id);
            if (!stack.isEmpty()) {
                stack = stack.copy();
                stack.setCount(amount);
                return stack;
            }
        } catch (IllegalArgumentException unknown) {
            // not a slimefun id — try vanilla below
        }
        Identifier key = Identifier.tryParse(id.toLowerCase(java.util.Locale.ROOT));
        Item vanilla = key == null ? null : BuiltInRegistries.ITEM.getValue(key);
        if (vanilla != null && vanilla != net.minecraft.world.item.Items.AIR) {
            return new ItemStack(vanilla, amount);
        }
        return ItemStack.EMPTY;
    }

    private static void spawnDrop(ServerLevel level, BlockPos pos, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        entity.setDeltaMovement(
                (level.getRandom().nextDouble() - 0.5) * 0.2,
                0.2,
                (level.getRandom().nextDouble() - 0.5) * 0.2);
        level.addFreshEntity(entity);
    }
}
