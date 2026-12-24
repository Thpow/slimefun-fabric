package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Galactifun space-travel core loop, verified against upstream:
 * <ul>
 *   <li>{@code Rocket}: fuel range gating, world selection, coordinate input,
 *       200-tick launch with countdown messages, entities within 5 blocks are
 *       carried, landing chest receives remaining fuel + rocket + cargo.</li>
 *   <li>{@code LaunchPadCore}: slot layout (fuel slot 33, cargo slots),
 *       per-tick fuel/cargo loading into the rocket block above.</li>
 *   <li>{@code Atmosphere}/{@code AtmosphericEffect}: cold damage + freeze,
 *       heat fire ticks, radiation wither, reduced by suit protection.</li>
 *   <li>{@code WorldManager#tickOxygen}: one oxygen per second per suit piece
 *       order, doubling suffocation damage when breathless.</li>
 *   <li>{@code Gravity}: jump-boost level derived from log(ratio)/log(1.45).</li>
 * </ul>
 * Deviations: distances are static
 * orbit values instead of live orbital positions; the launch armor-stand
 * animation, knowledge levels and protection hooks are not yet ported; the
 * fuel-type efficiencies and capacities match upstream exactly.
 */
public final class GalactifunSpace {

    private static final double KM_PER_FUEL = 2_000_000;

    public record AtmosphericGas(String itemId, double weight) {}

    public record Atmosphere(double pressure, List<AtmosphericGas> gases) {
        private static final Atmosphere VACUUM = new Atmosphere(0, List.of());

        boolean requiresOxygen() {
            return gases.stream().noneMatch(gas -> gas.itemId().equals("GF_ATMOSPHERIC_GAS_OXYGEN")
                    && gas.weight() >= 16.0);
        }
    }

    private static AtmosphericGas gas(String name, double weight) {
        return new AtmosphericGas("GF_ATMOSPHERIC_GAS_" + name, weight);
    }

    public static record Planet(String id, String dimension, String display, net.minecraft.world.item.Item icon,
            double gravityRatio, int cold, int heat, int radiation, Atmosphere atmosphere, long distKm,
            double orbitKm, double orbitDays, String parent) {
        public boolean oxygenRequired() {
            return atmosphere.requiresOxygen();
        }

        /** Upstream Orbit#position: angle advances in real time. */
        double orbitAngle(long nowMillis) {
            if (orbitDays == 0) {
                return 0;
            }
            long period = (long) (orbitDays * 35.0 / 365.25 * 1_200_000.0);
            if (period <= 0) {
                return 0;
            }
            return ((nowMillis % period) * Math.PI * 2) / period;
        }
    }

    /** Virtual system parents (upstream StarSystem/PlanetaryObject chain): not
     *  travel destinations, only anchors for moon orbits. */

    static final List<Planet> PLANETS = new ArrayList<>();
    private static final Map<String, Planet> BY_DIM = new HashMap<>();

    static {
        register(new Planet("earth", "minecraft:overworld", "Earth", Items.GRASS_BLOCK,
                1.0, 0, 0, 0, new Atmosphere(1.0, List.of(gas("NITROGEN", 77.084), gas("OXYGEN", 20.946),
                        gas("WATER", 0.95), gas("ARGON", 0.934), gas("CARBON_DIOXIDE", 0.0415))),
                0, 149_600_000, 365.25, "sun"));
        register(new Planet("earth_orbit", "slimefun:earth_orbit", "Earth Orbit", Items.END_CRYSTAL,
                0, 0, 0, 3, Atmosphere.VACUUM, 40_000, 24_000, 1, "earth"));
        register(new Planet("the_moon", "slimefun:the_moon", "The Moon", Items.ANDESITE,
                1.62 / 9.81, 1, 0, 0, new Atmosphere(1.0, List.of()), 382_500, 382_500, 27, "earth"));
        register(new Planet("mars", "slimefun:mars", "Mars", Items.RED_SAND,
                3.711 / 9.81, 2, 0, 0, new Atmosphere(0.006,
                        List.of(gas("CARBON_DIOXIDE", 94.9), gas("NITROGEN", 2.6), gas("ARGON", 1.9))),
                227_943_824, 227_943_824, 687, "sun"));
        register(new Planet("venus", "slimefun:venus", "Venus", Items.DYED_TERRACOTTA.black(),
                8.87 / 9.81, 0, 10, 0, new Atmosphere(93.0, List.of(gas("CARBON_DIOXIDE", 96.5), gas("NITROGEN", 3.5))),
                108_860_000, 108_860_000, 225, "sun"));
        register(new Planet("io", "slimefun:io", "Io", Items.LAVA_BUCKET,
                1.796 / 9.81, 0, 2, 1, Atmosphere.VACUUM, 778_762_621L, 421_800, 2, "jupiter"));
        register(new Planet("europa", "slimefun:europa", "Europa", Items.ICE,
                1.315 / 9.81, 4, 0, 2, Atmosphere.VACUUM, 778_340_821L + 670_900, 671_100, 3, "jupiter"));
        register(new Planet("titan", "slimefun:titan", "Titan", Items.SAND,
                1.352 / 9.81, 6, 0, 0, new Atmosphere(1.5, List.of(gas("NITROGEN", 97.0), gas("METHANE", 2.7),
                        gas("HYDROCARBONS", 0.2), gas("HYDROGEN", 0.1))),
                1_428_200_000L, 1_200_000, 16, "saturn"));
        register(new Planet("enceladus", "slimefun:enceladus", "Enceladus", Items.SNOW_BLOCK,
                0.0113, 3, 0, 0, Atmosphere.VACUUM, 1_427_237_948L, 237_948, 1.4, "saturn"));
    }

    private static void register(Planet planet) {
        PLANETS.add(planet);
        BY_DIM.put(planet.dimension(), planet);
    }

    // ---------------- aliens (upstream base/aliens + Alien#attemptSpawn) ----------------

    /** Upstream alien stats: entity type, display name, max health, per-chunk spawn
     *  chance percent, light rule (0 = dark <=7 default, 1 = any, 2 = bright >7). */
    private record AlienSpecies(net.minecraft.world.entity.EntityType<?> type, String id, String display,
            double health, double chance, int lightRule) {}

    private static AlienSpecies species(net.minecraft.world.entity.EntityType<?> type, String id,
            String display, double health, double chance, int lightRule) {
        return new AlienSpecies(type, id, display, health, chance, lightRule);
    }

    private static final Map<String, List<AlienSpecies>> SPECIES = Map.of(
            // upstream BaseUniverse: VENUS firestorm+skywhale, MARS martian,
            // THE_MOON mutant creeper, TITAN leech+titan+titan king+skywhale
            "slimefun:venus", List.of(
                    species(net.minecraft.world.entity.EntityTypes.BLAZE, "FIRESTORM", "Firestorm", 40, 10, 1),
                    species(net.minecraft.world.entity.EntityTypes.PHANTOM, "SKYWHALE", "Skywhale", 100, 3, 2)),
            "slimefun:mars", List.of(
                    species(net.minecraft.world.entity.EntityTypes.ZOMBIE_VILLAGER, "MARTIAN", "Martian", 32, 1, 1)),
            "slimefun:the_moon", List.of(
                    species(net.minecraft.world.entity.EntityTypes.CREEPER, "MUTANT_CREEPER", "Mutant Creeper", 40, 5, 0),
                    species(net.minecraft.world.entity.EntityTypes.COW, "MOON_COW", "Moon Cow", 20, 1, 1)),
            "slimefun:titan", List.of(
                    species(net.minecraft.world.entity.EntityTypes.SILVERFISH, "LEECH", "Leech", 10, 1, 0),
                    species(net.minecraft.world.entity.EntityTypes.ILLUSIONER, "TITAN", "Titan", 32, 5, 0),
                    species(net.minecraft.world.entity.EntityTypes.EVOKER, "TITAN_KING", "Titan King", 300, 0.1, 0),
                    species(net.minecraft.world.entity.EntityTypes.PHANTOM, "SKYWHALE", "Skywhale", 100, 3, 2)));

    /** Upstream AlienWorld#tickWorld mob spawning: cap = players x 8 (config default
     *  max-per-player), species shuffled, per position chance% roll, spawn at the
     *  highest block if air and the light rule passes. Deviation: spawn positions are
     *  sampled around random players instead of iterating every loaded chunk (chunk
     *  iteration is not exposed server-side); the per-chunk chance is preserved as a
     *  per-sample chance at equivalent density. */
    private static void tickAliens(ServerLevel level) {
        List<AlienSpecies> species = SPECIES.get(level.dimension().identifier().toString());
        if (species == null || species.isEmpty()) {
            return;
        }
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return;
        }
        int cap = players.size() * 8;
        int aliens = 0;
        for (var entity : level.getAllEntities()) {
            if (entity instanceof net.minecraft.world.entity.Mob mob
                    && mob.getCustomName() != null && isAlienName(mob.getCustomName().getString())) {
                aliens++;
            }
        }
        if (aliens >= cap) {
            return;
        }
        List<AlienSpecies> shuffled = new ArrayList<>(species);
        java.util.Collections.shuffle(shuffled);
        var rand = level.getRandom();
        for (AlienSpecies alien : shuffled) {
            if (aliens >= cap) {
                break;
            }
            // ~one sample per player-chunk neighborhood per tick cycle
            for (int sample = 0; sample < 4; sample++) {
                if (rand.nextDouble() * 100 > alien.chance()) {
                    continue;
                }
                ServerPlayer anchor = players.get(rand.nextInt(players.size()));
                int x = anchor.getBlockX() + rand.nextInt(33) - 16;
                int z = anchor.getBlockZ() + rand.nextInt(33) - 16;
                var pos = level.getHeightmapPos(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                        new net.minecraft.core.BlockPos(x, 64, z));
                if (!level.getBlockState(pos).isAir()) {
                    continue;
                }
                int light = level.getMaxLocalRawBrightness(pos);
                boolean lightOk = switch (alien.lightRule()) {
                    case 1 -> true;
                    case 2 -> light > 7;
                    default -> light <= 7;
                };
                if (!lightOk) {
                    continue;
                }
                var entity = alien.type().create(level, net.minecraft.world.entity.EntitySpawnReason.NATURAL);
                if (entity instanceof net.minecraft.world.entity.Mob mob) {
                    mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    mob.setCustomName(net.minecraft.network.chat.Component.literal(alien.display()));
                    mob.setCustomNameVisible(true);
                    var attr = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                    if (attr != null) {
                        attr.setBaseValue(alien.health());
                        mob.setHealth((float) alien.health());
                    }
                    // upstream Martian spawn: full iron armor + iron sword, and a
                    // 1/64 chance of the red-named "The Zerix" variant
                    if ("MOON_COW".equals(alien.id())) {
                        // upstream MoonCow: drops moon cheese every 5 minutes
                        CHEESE_DUE.put(mob.getUUID(), System.currentTimeMillis() + 5 * 60 * 1000L);
                    }
                    if ("MARTIAN".equals(alien.id())) {
                        if (level.getRandom().nextDouble() <= 0.015625) {
                            mob.setCustomName(net.minecraft.network.chat.Component.literal("The Zerix")
                                    .withStyle(net.minecraft.ChatFormatting.RED));
                        }
                        if (mob instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
                            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
                            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,
                                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
                            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,
                                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
                            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                        }
                    }
                    level.addFreshEntity(mob);
                    aliens++;
                }
            }
        }
    }


    private record PendingTrade(java.util.UUID entity, long deliverTick, net.minecraft.world.item.ItemStack result) {}

    private static final java.util.Map<java.util.UUID, PendingTrade> PENDING_TRADES = new java.util.HashMap<>();

    private static void tickTrades(net.minecraft.server.MinecraftServer server) {
        if (PENDING_TRADES.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        for (PendingTrade trade : new java.util.ArrayList<>(PENDING_TRADES.values())) {
            if (trade.deliverTick() > now) {
                continue;
            }
            PENDING_TRADES.remove(trade.entity());
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                if (level.getEntity(trade.entity()) instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
                    zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
                    zv.removeEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
                    level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level,
                            zv.getX(), zv.getY() + 0.5, zv.getZ(), trade.result().copy()));
                    break;
                }
            }
        }
    }


    /** upstream TitanKing: blue boss bar with fog+darken-sky flags, health-scaled. */
    private static final java.util.Map<java.util.UUID, net.minecraft.server.level.ServerBossEvent> TITAN_KING_BARS = new java.util.HashMap<>();

    // upstream Firestorm: its fireballs are electrified — lightning strikes where they land.
    // No fabric projectile-impact event; track fireball positions per tick and strike when
    // one disappears (impact despawn).
    private static final java.util.Map<java.util.UUID, double[]> FIRESTORM_BALLS = new java.util.HashMap<>();

    private static void tickFirestormBalls(net.minecraft.server.MinecraftServer server) {
        // throttled + player-gated: getAllEntities() copies the whole entity index,
        // and running that per tick for a boss ability that exists only while a
        // player fights the firestorm is pure allocation churn
        if (server.getTickCount() % 5 != 0) {
            return;
        }
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            if (!"slimefun:io".equals(level.dimension().identifier().toString())) {
                continue;
            }
            if (level.players().isEmpty() && FIRESTORM_BALLS.isEmpty()) {
                continue;
            }
            for (net.minecraft.world.entity.Entity ent : level.getAllEntities()) {
                if (!(ent instanceof net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile ball)) {
                    continue;
                }
                var owner = ball.getOwner();
                if (owner != null && owner.getCustomName() != null
                        && "Firestorm".equals(owner.getCustomName().getString())) {
                    seen.add(ball.getUUID());
                    FIRESTORM_BALLS.put(ball.getUUID(), new double[]{ball.getX(), ball.getY(), ball.getZ()});
                }
            }
            for (var entry : new java.util.ArrayList<>(FIRESTORM_BALLS.entrySet())) {
                if (!seen.contains(entry.getKey())) {
                    double[] pos = entry.getValue();
                    var lightning = new net.minecraft.world.entity.LightningBolt(
                            net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
                    lightning.setPos(pos[0], pos[1], pos[2]);
                    level.addFreshEntity(lightning);
                    FIRESTORM_BALLS.remove(entry.getKey());
                }
            }
        }
    }

    private static void tickTitanKingBars(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        java.util.Set<java.util.UUID> alive = new java.util.HashSet<>();
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            if (!"slimefun:titan".equals(level.dimension().identifier().toString())) {
                continue;
            }
            for (net.minecraft.server.level.ServerPlayer player : level.players()) {
                for (net.minecraft.world.entity.Entity entity : level.getEntitiesOfClass(
                        net.minecraft.world.entity.monster.illager.Evoker.class,
                        player.getBoundingBox().inflate(96))) {
                    var name = entity.getCustomName();
                    if (name == null || !"Titan King".equals(name.getString())) {
                        continue;
                    }
                    java.util.UUID id = entity.getUUID();
                    alive.add(id);
                    net.minecraft.server.level.ServerBossEvent bar = TITAN_KING_BARS.computeIfAbsent(id, k -> {
                        var b = new net.minecraft.server.level.ServerBossEvent(
                                java.util.UUID.randomUUID(),
                                net.minecraft.network.chat.Component.literal("Titan King"),
                                net.minecraft.world.BossEvent.BossBarColor.BLUE,
                                net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS);
                        b.setCreateWorldFog(true);
                        b.setDarkenScreen(true);
                        return b;
                    });
                    if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                        bar.setProgress(Math.max(0f, Math.min(1f, living.getHealth() / living.getMaxHealth())));
                    }
                    bar.addPlayer(player);
                    // upstream TitanKing.onCastSpell: FANGS -> 100t invisibility,
                    // SUMMON_VEX -> 3 leeches at the caster target. 26.3 exposes only
                    // the casting boolean, so any cast start applies both.
                    boolean casting = ((net.minecraft.world.entity.monster.illager.Evoker) entity).isCastingSpell();
                    if (casting && CASTING_KINGS.add(id)) {
                        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                            living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.INVISIBILITY, 100, 0, false, false));
                        }
                        var target = ((net.minecraft.world.entity.monster.illager.Evoker) entity).getTarget();
                        for (int i = 0; i < 3; i++) {
                            var leech = new net.minecraft.world.entity.monster.zombie.Zombie(
                                    net.minecraft.world.entity.EntityTypes.ZOMBIE, level);
                            leech.setPos(entity.getX(), entity.getY(), entity.getZ());
                            leech.setCustomName(net.minecraft.network.chat.Component.literal("Leech"));
                            if (target != null) {
                                leech.setTarget(target);
                            }
                            level.addFreshEntity(leech);
                        }
                    } else if (!casting) {
                        CASTING_KINGS.remove(id);
                    }
                }
            }
        }
        for (var entry : new java.util.ArrayList<>(TITAN_KING_BARS.entrySet())) {
            if (!alive.contains(entry.getKey())) {
                entry.getValue().removeAllPlayers();
                TITAN_KING_BARS.remove(entry.getKey());
            }
        }
    }
    private static final java.util.Map<java.util.UUID, Long> CHEESE_DUE = new java.util.HashMap<>();

    private static void tickMoonCheese(net.minecraft.server.MinecraftServer server) {
        if (CHEESE_DUE.isEmpty() || server.getTickCount() % 100 != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        for (var entry : new java.util.ArrayList<>(CHEESE_DUE.entrySet())) {
            if (entry.getValue() > now) {
                continue;
            }
            boolean found = false;
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                if (level.getEntity(entry.getKey()) instanceof net.minecraft.world.entity.LivingEntity cow) {
                    found = true;
                    var cheese = SlimefunItems.stack("GF_MOON_CHEESE");
                    if (!cheese.isEmpty()) {
                        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level,
                                cow.getX(), cow.getY() + 0.5, cow.getZ(), cheese));
                    }
                    CHEESE_DUE.put(entry.getKey(), now + 5 * 60 * 1000L);
                    break;
                }
            }
            if (!found) {
                CHEESE_DUE.remove(entry.getKey());
            }
        }
    }

    /** Places {@code tries} compact ore veins in the chunk, size minSize..maxSize,
     * replacing stone, y 1-100. When sfId is non-null the blocks are registered as
     * that slimefun item so they drop correctly. */
    private static void injectVein(net.minecraft.server.level.ServerLevel level,
            net.minecraft.world.level.chunk.LevelChunk chunk, net.minecraft.util.RandomSource random,
            net.minecraft.server.MinecraftServer server, int tries, int minSize, int maxSize,
            net.minecraft.world.level.block.Block oreBlock, String sfId) {
        for (int t = 0; t < tries; t++) {
            int x = (chunk.getPos().x() << 4) + random.nextInt(16);
            int z = (chunk.getPos().z() << 4) + random.nextInt(16);
            int y = 1 + random.nextInt(100);
            int size = minSize + random.nextInt(maxSize - minSize + 1);
            int placed = 0;
            for (int i = 0; i < size * 3 && placed < size; i++) {
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(
                        x + random.nextInt(3) - 1,
                        Math.max(1, Math.min(100, y + random.nextInt(3) - 1)),
                        z + random.nextInt(3) - 1);
                if (isMoonHost(chunk, pos)) {
                    chunk.setBlockState(pos, oreBlock.defaultBlockState(),
                            0);
                    if (sfId != null) {
                        SlimefunStorage.get(server).putBlock(level.dimension().identifier().toString(),
                                pos.getX(), pos.getY(), pos.getZ(), sfId);
                    }
                    placed++;
                }
            }
        }
    }

    /** Shallow variant for kreep rock: y 21-30 (upstream MoonKreepPopulator). */
    private static void injectShallowVein(net.minecraft.server.level.ServerLevel level,
            net.minecraft.world.level.chunk.LevelChunk chunk, net.minecraft.util.RandomSource random,
            net.minecraft.server.MinecraftServer server, int tries, int minSize, int maxSize,
            net.minecraft.world.level.block.Block oreBlock, String sfId) {
        for (int t = 0; t < tries; t++) {
            int x = (chunk.getPos().x() << 4) + random.nextInt(16);
            int z = (chunk.getPos().z() << 4) + random.nextInt(16);
            int y = 30 - random.nextInt(9) - 1;
            int size = minSize + random.nextInt(maxSize - minSize + 1);
            int placed = 0;
            for (int i = 0; i < size * 3 && placed < size; i++) {
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(
                        x + random.nextInt(3) - 1,
                        Math.max(1, Math.min(30, y + random.nextInt(3) - 1)),
                        z + random.nextInt(3) - 1);
                if (isMoonHost(chunk, pos)) {
                    chunk.setBlockState(pos, oreBlock.defaultBlockState(),
                            0);
                    if (sfId != null) {
                        SlimefunStorage.get(server).putBlock(level.dimension().identifier().toString(),
                                pos.getX(), pos.getY(), pos.getZ(), sfId);
                    }
                    placed++;
                }
            }
        }
    }

    private static boolean isMoonHost(LevelChunk chunk, BlockPos pos) {
        if (chunk.getPos().pack() != ChunkPos.pack(pos)) return false;
        BlockState state = chunk.getBlockState(pos);
        return state.is(Blocks.ANDESITE) || state.is(Blocks.STONE);
    }

    /** upstream LakePopulator: every air block below maxY in the chunk becomes liquid.
     * Writes directly into the generating chunk — level.setBlock here triggers light
     * and neighbor cascades per block, which is minutes per chunk at this volume. */
    static void floodBelow(net.minecraft.world.level.chunk.LevelChunk chunk, int maxY,
            net.minecraft.world.level.block.Block liquid) {
        var state = liquid.defaultBlockState();
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().x() << 4;
        int baseZ = chunk.getPos().z() << 4;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = Math.max(0, chunk.getMinY()); y < maxY; y++) {
                    pos.set(baseX + x, y, baseZ + z);
                    if (chunk.getBlockState(pos).isAir()) {
                        chunk.setBlockState(pos, state, 0);
                    }
                }
            }
        }
    }

    /** upstream VolcanoPopulator: at the highest air column above minY in the chunk,
     * lava at the peak with a 7-deep magma core below. */
    private static void volcano(LevelChunk chunk, int minY) {
        BlockPos best = volcanoPosition(chunk, minY);
        if (best == null) return;
        for (int dy = 7; dy >= 1; dy--) {
            chunk.setBlockState(best.below(dy), Blocks.MAGMA_BLOCK.defaultBlockState(), 0);
        }
        chunk.setBlockState(best, Blocks.LAVA.defaultBlockState(), 0);
    }

    static BlockPos volcanoPosition(LevelChunk chunk, int minY) {
        int startX = chunk.getPos().x() << 4;
        int startZ = chunk.getPos().z() << 4;
        net.minecraft.core.BlockPos best = null;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1 < minY) continue;
                for (int y = 0; y <= chunk.getMaxY(); y++) {
                    pos.set(startX + x, y, startZ + z);
                    if (chunk.getBlockState(pos).isAir()) {
                        if (y >= minY && (best == null || y > best.getY())) {
                            best = pos.immutable();
                        }
                        break;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Surface scan that only reads the generating chunk itself — never use
     * level.getHeightmapPos inside CHUNK_GENERATE: it routes through getChunk
     * and deadlocks the server thread mid-generation.
     */
    private static net.minecraft.core.BlockPos chunkSurface(
            net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.server.level.ServerLevel level, int x, int z) {
        int top = Math.min(level.getMaxY() - 1, chunk.getHighestSectionPosition() + 15);
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos(x, top, z);
        for (int y = top; y > level.getMinY() + 1; y--) {
            pos.setY(y);
            var state = chunk.getBlockState(pos);
            if (!state.isAir() && !state.canBeReplaced()) {
                return new net.minecraft.core.BlockPos(x, y + 1, z);
            }
        }
        return new net.minecraft.core.BlockPos(x, level.getMinY() + 1, z);
    }

    /**
     * Deferred surface-feature placement. Nothing inside CHUNK_GENERATE may touch
     * level.getBlockState/setBlock/heightmaps: those route through getChunk and
     * deadlock the server thread mid-generation. Positions are computed with
     * chunk-local reads during generation, queued here, and written with normal
     * level access on a later tick once the chunk is fully in the world.
     */
    private record PendingFeature(String dim, int x, int y, int z, String sfId) {}

    /** Deferred lava/water flood+volcano work for alien-world chunks — never run
     *  inside the chunk-generate callback (liquid onPlace reenters generation). */
    private record PendingFlood(String dim, int chunkX, int chunkZ, int maxY, boolean lava, int volcanoMinY) {}
    private record TerrainBlock(BlockPos pos, BlockState state) {}
    private record PendingEnceladus(ResourceKey<net.minecraft.world.level.Level> dimension, ChunkPos chunk,
            List<TerrainBlock> blocks) {}
    record TitanFungus(BlockPos pos, boolean warped, long seed) {}

    private static final java.util.Queue<PendingFlood> PENDING_FLOODS =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static final Queue<PendingEnceladus> PENDING_ENCELADUS = new ArrayDeque<>();
    private static final Queue<TitanFungus> PENDING_FUNGI = new ArrayDeque<>();

    /** Deferred titan laserite vein placements — see PendingFlood for why. */
    private record PendingVein(String dim, java.util.List<net.minecraft.core.BlockPos> positions) {}

    private static final java.util.Queue<PendingVein> PENDING_VEINS =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    private static void drainPendingVeins(net.minecraft.server.MinecraftServer server) {
        int budget = 4;
        PendingVein v;
        while (budget-- > 0 && (v = PENDING_VEINS.poll()) != null) {
            var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(v.dim())));
            if (level == null) {
                continue;
            }
            for (net.minecraft.core.BlockPos pos : v.positions()) {
                if (!level.hasChunkAt(pos)) {
                    continue;
                }
                var bs = level.getBlockState(pos);
                if (bs.is(net.minecraft.world.level.block.Blocks.STONE)
                        || bs.is(net.minecraft.world.level.block.Blocks.COAL_ORE)) {
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.REDSTONE_ORE.defaultBlockState(), 3);
                    SlimefunStorage.get(server).putBlock(v.dim(),
                            pos.getX(), pos.getY(), pos.getZ(), "GF_LASERITE_ORE");
                }
            }
        }
    }

    private static void drainPendingFloods(net.minecraft.server.MinecraftServer server) {
        int budget = 2;
        PendingFlood f;
        while (budget-- > 0 && (f = PENDING_FLOODS.poll()) != null) {
            var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(f.dim())));
            if (level == null) {
                continue;
            }
            var chunk = level.getChunkSource().getChunkNow(f.chunkX(), f.chunkZ());
            if (chunk == null) {
                PENDING_FLOODS.offer(f);
                continue;
            }
            if (f.volcanoMinY() > 0) {
                volcano(chunk, f.volcanoMinY());
            }
            floodBelow(chunk, f.maxY(), f.lava() ? Blocks.LAVA : Blocks.WATER);
        }
    }

    static void queueEnceladus(ServerLevel level, ChunkPos chunk, Random random) {
        List<TerrainBlock> blocks = new ArrayList<>();
        GalactifunWorld.enceladus(chunk.x(), chunk.z(), random,
                (pos, state) -> blocks.add(new TerrainBlock(pos, state)));
        if (!blocks.isEmpty()) PENDING_ENCELADUS.offer(new PendingEnceladus(level.dimension(), chunk, blocks));
    }

    private static Random terrainRandom(ServerLevel level, LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        return new Random(GalactifunTerrain.chunkSeed(level.getSeed(), pos.x(), pos.z())
                ^ level.dimension().identifier().hashCode());
    }

    static void drainEnceladus(net.minecraft.server.MinecraftServer server) {
        if (PENDING_ENCELADUS.isEmpty()) return;
        for (int budget = Math.min(2, PENDING_ENCELADUS.size()); budget > 0; budget--) {
            PendingEnceladus pending = PENDING_ENCELADUS.remove();
            ServerLevel level = server.getLevel(pending.dimension());
            if (level == null) continue;
            if (level.getChunkSource().getChunkNow(pending.chunk().x(), pending.chunk().z()) == null) {
                PENDING_ENCELADUS.offer(pending);
                continue;
            }
            for (TerrainBlock block : pending.blocks()) level.setBlockAndUpdate(block.pos(), block.state());
        }
    }

    static List<BlockPos> titanVein(ChunkPos chunk, Random random) {
        if (random.nextInt(100) >= 50) return List.of();
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        int x = x0 + random.nextInt(16), y = 1 + random.nextInt(40), z = z0 + random.nextInt(16);
        int size = 2 + random.nextInt(5);
        List<BlockPos> vein = new ArrayList<>(size);
        vein.add(new BlockPos(x, y, z));
        List<Direction> steps = new ArrayList<>(List.of(Direction.values()));
        while (vein.size() < size) {
            int previousSize = vein.size();
            Collections.shuffle(steps, random);
            for (int i = vein.size() - 1; i >= 0; i--) {
                for (Direction direction : steps) {
                    BlockPos next = vein.get(i).relative(direction);
                    if (next.getY() < 1 || next.getY() > 40 || ChunkPos.pack(next) != chunk.pack()
                            || vein.contains(next)) continue;
                    vein.add(next);
                    break;
                }
                if (vein.size() > previousSize) break;
            }
        }
        return vein;
    }

    static List<TitanFungus> titanFungi(LevelChunk chunk, GalactifunTerrain terrain, Random random) {
        List<TitanFungus> fungi = new ArrayList<>();
        int count = 1 + random.nextInt(2);
        for (int i = 0; i < count; i++) {
            titanFungus(chunk, terrain, random, false, fungi);
        }
        if (random.nextDouble() < .25) titanFungus(chunk, terrain, random, true, fungi);
        return fungi;
    }

    private static void titanFungus(LevelChunk chunk, GalactifunTerrain terrain, Random random, boolean frozen,
            List<TitanFungus> fungi) {
        int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
        int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
        var climate = terrain.titanClimate(x, z);
        if (climate != (frozen ? GalactifunTerrain.TitanClimate.FROZEN_FOREST : GalactifunTerrain.TitanClimate.FOREST)) return;
        BlockPos ground = new BlockPos(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
        BlockState state = chunk.getBlockState(ground);
        if (frozen && !state.is(Blocks.WARPED_NYLIUM)) return;
        if (state.is(Blocks.WARPED_NYLIUM) || state.is(Blocks.CRIMSON_NYLIUM)) {
            fungi.add(new TitanFungus(ground.above(), state.is(Blocks.WARPED_NYLIUM), random.nextLong()));
        }
    }

    private static void drainTitanFungi(net.minecraft.server.MinecraftServer server) {
        if (PENDING_FUNGI.isEmpty()) return;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse("slimefun:titan")));
        if (level == null) return;
        for (int budget = Math.min(4, PENDING_FUNGI.size()); budget > 0; budget--) {
            TitanFungus fungus = PENDING_FUNGI.remove();
            BlockPos pos = fungus.pos();
            if (!level.hasChunkAt(pos.offset(-4, 0, -4)) || !level.hasChunkAt(pos.offset(4, 0, 4))
                    || !level.hasChunkAt(pos.offset(-4, 0, 4)) || !level.hasChunkAt(pos.offset(4, 0, -4))) {
                PENDING_FUNGI.offer(fungus);
                continue;
            }
            var feature = fungus.warped() ? TreeFeatures.WARPED_FUNGUS : TreeFeatures.CRIMSON_FUNGUS;
            level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(feature).value()
                    .place(level, level.getChunkSource().getGenerator(), RandomSource.create(fungus.seed()), pos);
        }
    }

    private static final java.util.Queue<PendingFeature> PENDING_FEATURES =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    private static void drainPendingFeatures(net.minecraft.server.MinecraftServer server) {
        PendingFeature f;
        int budget = 64;
        while (budget-- > 0 && (f = PENDING_FEATURES.poll()) != null) {
            var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(f.dim())));
            if (level == null) {
                continue;
            }
            var pos = new net.minecraft.core.BlockPos(f.x(), f.y(), f.z());
            if (!level.hasChunkAt(pos)) {
                PENDING_FEATURES.offer(f);
                continue;
            }
            var stack = SlimefunItems.stack(f.sfId());
            if (stack.isEmpty()) {
                continue;
            }
            var block = net.minecraft.world.level.block.Block.byItem(stack.getItem());
            if (block == net.minecraft.world.level.block.Blocks.AIR) {
                continue;
            }
            level.setBlock(pos, block.defaultBlockState(), 3);
            if (level.getBlockEntity(pos) != null) {
                level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
                level.getBlockEntity(pos).setChanged();
                level.sendBlockUpdated(pos, block.defaultBlockState(), block.defaultBlockState(), 3);
            }
            SlimefunStorage.get(server).putBlock(f.dim(), f.x(), f.y(), f.z(), f.sfId());
        }
    }

    private static void placeRelic(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.MinecraftServer server, net.minecraft.core.BlockPos pos, String sfId) {
        var stack = SlimefunItems.stack(sfId);
        if (stack.isEmpty()) {
            return;
        }
        var item = stack.getItem();
        var block = net.minecraft.world.level.block.Block.byItem(item);
        if (block == net.minecraft.world.level.block.Blocks.AIR) {
            return;
        }
        level.setBlock(pos, block.defaultBlockState(), 3);
        SlimefunStorage.get(server).putBlock(level.dimension().identifier().toString(),
                pos.getX(), pos.getY(), pos.getZ(), sfId);
    }
    private static final java.util.Set<java.util.UUID> CASTING_KINGS = new java.util.HashSet<>();
    // cap-count names derive from the species table itself — a hand-maintained list
    // omitted "Moon Cow" and the cap never engaged (1514 cows in the moon dimension)
    private static volatile java.util.Set<String> alienNames;

    static boolean isAlienName(String name) {
        if (name == null) {
            return false;
        }
        java.util.Set<String> names = alienNames;
        if (names == null) {
            java.util.Set<String> built = new java.util.HashSet<>();
            built.add("The Zerix");
            for (List<AlienSpecies> list : SPECIES.values()) {
                for (AlienSpecies s : list) {
                    built.add(s.display());
                }
            }
            alienNames = built;
            names = built;
        }
        return names.contains(name);
    }



    private static Planet planetOrNull(String id) {
        for (Planet planet : PLANETS) {
            if (planet.id().equals(id)) {
                return planet;
            }
        }
        return null;
    }

    /** Orbit node for distance math: planets and virtual parents share one chain. */
    private record OrbitNode(double orbitKm, double orbitDays, String parent) {
        double angle(long nowMillis) {
            if (orbitDays == 0) {
                return 0;
            }
            long period = (long) (orbitDays * 35.0 / 365.25 * 1_200_000.0);
            if (period <= 0) {
                return 0;
            }
            return ((nowMillis % period) * Math.PI * 2) / period;
        }
    }

    private static final Map<String, OrbitNode> ORBITS = new HashMap<>(Map.of(
            "sun", new OrbitNode(0, 0, null),
            "jupiter", new OrbitNode(778_340_821.0, 4333, "sun"),
            "saturn", new OrbitNode(1_490_500_000.0, 10_759, "sun")));

    private static OrbitNode node(Planet planet) {
        return ORBITS.computeIfAbsent(planet.id(),
                k -> new OrbitNode(planet.orbitKm(), planet.orbitDays(), planet.parent()));
    }

    private static OrbitNode nodeById(String id) {
        Planet planet = planetOrNull(id);
        if (planet != null) {
            return node(planet);
        }
        return ORBITS.get(id);
    }

    /** Upstream UniversalObject#distanceTo with live orbital positions: same parent
     *  uses the law of cosines on the current angles, otherwise the deeper object
     *  climbs its parent chain adding orbit radii. */
    public static double distanceBetween(Planet a, Planet b, long nowMillis) {
        return distanceNodes(node(a), node(b), nowMillis);
    }

    private static double distanceNodes(OrbitNode a, OrbitNode b, long nowMillis) {
        if (a == b) {
            return 0;
        }
        int da = depth(a);
        int db = depth(b);
        if (da < db) {
            return b.orbitKm() + distanceNodes(a, nodeById(b.parent()), nowMillis);
        }
        if (da > db) {
            return a.orbitKm() + distanceNodes(nodeById(a.parent()), b, nowMillis);
        }
        if (a.parent().equals(b.parent())) {
            double cosAngle = Math.cos(a.angle(nowMillis) - b.angle(nowMillis));
            return Math.sqrt(a.orbitKm() * a.orbitKm() + b.orbitKm() * b.orbitKm()
                    - 2 * a.orbitKm() * b.orbitKm() * cosAngle);
        }
        return a.orbitKm() + b.orbitKm()
                + distanceNodes(nodeById(a.parent()), nodeById(b.parent()), nowMillis);
    }

    private static int depth(OrbitNode node) {
        if (node == null || node.parent() == null) {
            return 0;
        }
        OrbitNode parent = nodeById(node.parent());
        if (parent == null || parent == node) {
            return 0;
        }
        return 1 + depth(parent);
    }

    /** Rocket tiers: fuel capacity / storage capacity / ion flag. */
    private record RocketSpec(int fuelCapacity, int storageCapacity, boolean ion) {}

    private static final Map<String, RocketSpec> ROCKETS = Map.of(
            "GF_ROCKET_TIER_ONE", new RocketSpec(10, 9, false),
            "GF_ROCKET_TIER_TWO", new RocketSpec(100, 18, false),
            "GF_ROCKET_TIER_THREE", new RocketSpec(500, 36, false),
            "GF_ION_ROCKET", new RocketSpec(500, 18, true));

    /** Upstream ChemicalRocket/IonRocket fuel efficiencies. */
    private static final Map<String, Double> CHEMICAL_FUELS = Map.of(
            "BUCKET_OF_OIL", 0.5,
            "GF_ATMOSPHERIC_GAS_HYDROCARBONS", 0.5,
            "BUCKET_OF_FUEL", 1.0,
            "GF_ATMOSPHERIC_GAS_HYDROGEN", 3.5,
            "GF_ATMOSPHERIC_GAS_AMMONIA", 4.0,
            "GF_ATMOSPHERIC_GAS_METHANE", 6.0);

    private static double fuelEfficiency(String fuelType, boolean ion) {
        if (ion) {
            return "GF_ATMOSPHERIC_GAS_ARGON".equals(fuelType) ? 18.0 : 0;
        }
        return CHEMICAL_FUELS.getOrDefault(fuelType, 0.0);
    }

    /** Pending launches keyed by rocket block key. */
    private static final List<Launch> LAUNCHES = new ArrayList<>();
    private static final Map<UUID, Long> SUFFOCATION = new HashMap<>();

    static final class Launch {
        final String rocketKey;
        final String rocketId;
        final ServerLevel destLevel;
        final BlockPos destPos;
        int ticks;
        final List<ItemStack> cargo;
        final ItemStack fuelLeft;

        Launch(String rocketKey, String rocketId, ServerLevel destLevel, BlockPos destPos,
                int ticks, List<ItemStack> cargo, ItemStack fuelLeft) {
            this.rocketKey = rocketKey;
            this.rocketId = rocketId;
            this.destLevel = destLevel;
            this.destPos = destPos;
            this.ticks = ticks;
            this.cargo = cargo;
            this.fuelLeft = fuelLeft;
        }
    }

    private GalactifunSpace() {}

    public static void register() {
        GalactifunKnowledge.load();
        // upstream alien death drops: martian drops 2 iron ingots + red sand
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            var name = entity.getCustomName();
            if (name == null || !isAlienName(name.getString())) {
                return;
            }
            if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel dropLevel)) {
                return;
            }
            // upstream MutantCreeper: drops 0-1 munpowder instead of normal drops
            if ("Mutant Creeper".equals(name.getString())) {
                var munpowder = SlimefunItems.stack("GF_MUNPOWDER");
                if (!munpowder.isEmpty() && dropLevel.getRandom().nextInt(2) == 1) {
                    dropLevel.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(dropLevel,
                            entity.getX(), entity.getY(), entity.getZ(), munpowder));
                }
                return;
            }
            // upstream Skywhale: 20 phantom membranes
            if ("Skywhale".equals(name.getString())) {
                dropLevel.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(dropLevel,
                        entity.getX(), entity.getY(), entity.getZ(),
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PHANTOM_MEMBRANE, 20)));
                return;
            }
            if ("Martian".equals(name.getString()) || "The Zerix".equals(name.getString())) {
                var level = entity.level();
                if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
                    return;
                }
                // clear vanilla zombie-villager drops is not possible here; upstream
                // replaces the drop list — spawn our items on top (documented deviation:
                // vanilla rotten flesh may also drop)
                serverLevel.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(serverLevel,
                        entity.getX(), entity.getY(), entity.getZ(),
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 2)));
                serverLevel.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(serverLevel,
                        entity.getX(), entity.getY(), entity.getZ(),
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RED_SAND)));
            }
        });
        // upstream Skywhale: right-clicking mounts the player as a passenger
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            var name = entity.getCustomName();
            if (name != null && "Skywhale".equals(name.getString())) {
                player.startRiding(entity);
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        // upstream TitanKing: projectile damage is cancelled entirely
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            var name = entity.getCustomName();
            if (name == null) {
                return true;
            }
            if ("Titan King".equals(name.getString())
                    && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile) {
                return false;
            }
            // upstream Firestorm: immune to lightning damage
            if ("Firestorm".equals(name.getString())
                    && source.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT)) {
                return false;
            }
            return true;
        });
        // upstream Leech: when it hits a player it eats one random inventory item
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (!(entity instanceof net.minecraft.server.level.ServerPlayer victim) || damageTaken <= 0) {
                return;
            }
            var attacker = source.getEntity();
            if (attacker == null) {
                return;
            }
            var name = attacker.getCustomName();
            if (name == null || !"Leech".equals(name.getString())) {
                return;
            }
            var inv = victim.getInventory();
            java.util.List<Integer> filled = new java.util.ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (!inv.getItem(i).isEmpty()) {
                    filled.add(i);
                }
            }
            if (filled.isEmpty()) {
                return;
            }
            int slot = filled.get(victim.getRandom().nextInt(filled.size()));
            inv.setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
        });
        // upstream Martian trades: right-click with a trade item, martian holds it
        // (offhand + slowness) and drops the result after 60 ticks
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() || !(entity instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            var name = zv.getCustomName();
            if (name == null || (!"Martian".equals(name.getString()) && !"The Zerix".equals(name.getString()))) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            var held = player.getItemInHand(hand);
            if (held.isEmpty()) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.world.item.ItemStack result = null;
            int cost = 1;
            String sf = SlimefunItems.idOf(held);
            if ("REINFORCED_PLATE".equals(sf)) {
                result = SlimefunItems.stack("TUNGSTEN_INGOT");
            } else if (held.is(net.minecraft.world.item.Items.IRON_SWORD)) {
                result = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
            } else if (held.is(net.minecraft.world.item.Items.IRON_ORE)) {
                result = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
            }
            if (result == null || result.isEmpty() || held.getCount() < cost) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            zv.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, held.copy());
            zv.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.SLOWNESS,
                    Integer.MAX_VALUE, 100, false, false));
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp)
                    || sp.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.CREATIVE) {
                held.shrink(cost);
            }
            PENDING_TRADES.put(zv.getUUID(), new PendingTrade(zv.getUUID(),
                    world.getServer().getTickCount() + 60, result.copy()));
            return net.minecraft.world.InteractionResult.SUCCESS;
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            String dimId = level.dimension().identifier().toString();
            // upstream LakePopulator: venus floods air below y75 with lava, io below
            // y75 lava, titan below y58 water — not decorative lakes but full low-fill
            // MC 26.3 deadlock: chunk.setBlockState fires onPlace even with flags 0,
            // and lava's onPlace spread-check reads neighbor positions through
            // level.getChunkAt — re-entering chunk generation from inside the chunk
            // generate callback deadlocks the server thread forever (venus freeze).
            // The flood+volcano therefore run deferred, on a later tick, when the
            // chunk is fully loaded and neighbor reads can complete.
            switch (dimId) {
                case "slimefun:venus", "slimefun:io" ->
                        PENDING_FLOODS.offer(new PendingFlood(dimId, chunk.getPos().x(), chunk.getPos().z(),
                                75, true, dimId.equals("slimefun:venus") ? 117 : 115));
                case "slimefun:enceladus" -> queueEnceladus(level, chunk.getPos(), terrainRandom(level, chunk));
                case "slimefun:titan" -> {
                    PENDING_FLOODS.offer(new PendingFlood(dimId, chunk.getPos().x(), chunk.getPos().z(), 58, false, 0));
                    Random random = terrainRandom(level, chunk);
                    if (level.getChunkSource().getGenerator() instanceof GalactifunChunkGenerator generator) {
                        PENDING_FUNGI.addAll(titanFungi(chunk, generator.terrain(level.getSeed()), random));
                    }
                    var vein = titanVein(chunk.getPos(), random);
                    if (!vein.isEmpty()) PENDING_VEINS.offer(new PendingVein(dimId, vein));
                }
                default -> { }
            }
            // upstream luckyblocks WorldGenerator: 2% of overworld chunks (config chance: 2,
            // nether/end blacklisted) spawn a lucky block at the surface when the spot is
            // air above a solid block
            if ("minecraft:overworld".equals(dimId) && level.getRandom().nextInt(100) < 2
                    && System.getProperty("slimefun.gametest") == null) {
                int lx = (chunk.getPos().x() << 4) + level.getRandom().nextInt(16);
                int lz = (chunk.getPos().z() << 4) + level.getRandom().nextInt(16);
                net.minecraft.core.BlockPos top = chunkSurface(chunk, level, lx, lz);
                var topState = chunk.getBlockState(top);
                var belowState = chunk.getBlockState(top.below());
                if (!topState.isSolidRender() && belowState.isSolidRender()) {
                    PENDING_FEATURES.offer(new PendingFeature(dimId, top.getX(), top.getY(), top.getZ(),
                            "LUCKY_BLOCK"));
                }
            }
            // claytech moon populators (merged-pack deviation: claytech's own moon world
            // is unified with galactifun's the_moon): veins of clay fusion ore (3-4 tries,
            // size 3-6), coal (8-10 tries, 12-18), copper (5-8 tries, 5-8), diamond (2-3
            // tries, 3-5) replacing andesite, y 1-100 — simplified compact veins
            if ("slimefun:the_moon".equals(dimId)) {
                var server2 = level.getServer();
                var random = RandomSource.create(terrainRandom(level, chunk).nextLong());
                injectVein(level, chunk, random, server2, 3 + random.nextInt(2), 3, 6,
                        net.minecraft.world.level.block.Blocks.IRON_BLOCK, "CT_CLAY_FUSION_ORE");
                injectVein(level, chunk, random, server2, 8 + random.nextInt(3), 12, 18,
                        net.minecraft.world.level.block.Blocks.COAL_ORE, null);
                injectVein(level, chunk, random, server2, 5 + random.nextInt(4), 5, 8,
                        net.minecraft.world.level.block.Blocks.GOLD_BLOCK, "CT_COPPER_ORE");
                injectVein(level, chunk, random, server2, 2 + random.nextInt(2), 3, 5,
                        net.minecraft.world.level.block.Blocks.DIAMOND_ORE, null);
                // upstream MoonKreepPopulator: shallow kreep rock veins (y 21-30, size 3-6)
                injectShallowVein(level, chunk, random, server2, 1, 3, 6,
                        net.minecraft.world.level.block.Blocks.GRANITE, "CT_KREEP_ROCK");
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            drainPendingFeatures(server);
            drainPendingFloods(server);
            drainPendingVeins(server);
            drainEnceladus(server);
            drainTitanFungi(server);
            tickLaunches(server);
            tickTrades(server);
            tickMoonCheese(server);
            tickTitanKingBars(server);
            tickFirestormBalls(server);
            GalactifunKnowledge.tick();
            for (ServerLevel level : server.getAllLevels()) {
                tickPads(level);
                // upstream: AlienWorld.tickWorld (gravity + atmospheric effects) runs every
                // 100 ticks; WorldManager.tickOxygen every 20 — the combined 20-tick cadence
                // here made cold/heat/radiation 5x too lethal (moon death in ~2s)
                if (server.getTickCount() % 100 == 0) {
                    tickAtmosphere(level);
                }
                if (server.getTickCount() % 100 != 0 && server.getTickCount() % 20 == 0) {
                    tickOxygenOnly(level);
                }
                if (server.getTickCount() % 60 == 0) {
                    tickAliens(level);
                }
            }
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                    || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id == null) {
                return InteractionResult.PASS;
            }
            if (("GF_LAUNCH_PAD_CORE".equals(id) || ROCKETS.containsKey(id))
                    && com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
            if ("GF_LAUNCH_PAD_CORE".equals(id)) {
                int padFloors = 0;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if ((dx != 0 || dz != 0) && "GF_LAUNCH_PAD_FLOOR".equals(
                                SlimefunBlocks.idAt(level, hit.getBlockPos().offset(dx, 0, dz)))) {
                            padFloors++;
                        }
                    }
                }
                if (padFloors < 8) {
                    serverPlayer.sendSystemMessage(Component.literal(
                            "Surround this block with 8 launch pad floors before attempting to use it"));
                    return InteractionResult.FAIL;
                }
                // upstream LaunchPadCore: clicking the pad while holding a rocket
                // places it on top of the core instead of opening the GUI
                String heldId = SlimefunItems.idOf(player.getItemInHand(hand));
                BlockPos above = hit.getBlockPos().above();
                if (heldId != null && ROCKETS.containsKey(heldId)
                        && level.getBlockState(above).canBeReplaced()
                        && SlimefunBlocks.idAt(level, above) == null) {
                    var rocketDef = SlimefunItems.get(heldId);
                    if (rocketDef != null
                            && rocketDef.base() instanceof net.minecraft.world.item.BlockItem rbi) {
                        level.setBlock(above, rbi.getBlock().defaultBlockState(), 3);
                        SlimefunBlocks.recordPlacement(level, above, heldId, player.getUUID());
                        if (!player.getAbilities().instabuild) {
                            player.getItemInHand(hand).shrink(1);
                        }
                        serverPlayer.sendSystemMessage(Component.literal(
                                "Rocket placed. Load fuel into the launch pad."));
                        return InteractionResult.SUCCESS;
                    }
                }
                openPad(serverPlayer, level, hit.getBlockPos());
                return InteractionResult.FAIL;
            }
            if (ROCKETS.containsKey(id)) {
                openRocketSelector(serverPlayer, level, hit.getBlockPos(), id);
                return InteractionResult.FAIL;
            }
            if ("GF_PLANETARY_ANALYZER".equals(id)) {
                Planet current = BY_DIM.get(level.dimension().identifier().toString());
                if (current == null) {
                    serverPlayer.sendSystemMessage(Component.literal("You must be on a planet to use this!"));
                    return InteractionResult.FAIL;
                }
                GalactifunKnowledge.analyze(serverPlayer, current);
                return InteractionResult.FAIL;
            }
            // upstream Observatory is a multiblock structure (MultiBlockMachine):
            // side columns iron_block/piston/iron_block, center piston/lunar-glass/piston —
            // clicking the observatory block only fires when the structure stands
            if ("GF_OBSERVATORY".equals(id)) {
                Planet current = BY_DIM.get(level.dimension().identifier().toString());
                if (current == null) {
                    serverPlayer.sendSystemMessage(Component.literal("You must be on a planet to use this!"));
                    return InteractionResult.FAIL;
                }
                if (!observatoryStructure(level, hit.getBlockPos())) {
                    serverPlayer.sendSystemMessage(Component.literal(
                            "The observatory requires its structure: piston columns capped with iron blocks."));
                    return InteractionResult.FAIL;
                }
                GalactifunKnowledge.observe(serverPlayer, current);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    /** Upstream Observatory multiblock: a 3-wide vertical wall — side columns
     *  iron_block/piston/iron_block, center column piston/(lunar glass)/piston.
     *  The clicked observatory block sits at the wall center; either horizontal
     *  axis is accepted. */
    private static boolean observatoryStructure(Level level, net.minecraft.core.BlockPos center) {
        for (net.minecraft.core.Direction axis : new net.minecraft.core.Direction[] {
                net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST}) {
            if (observatoryColumn(level, center.relative(axis))
                    && observatoryColumn(level, center.relative(axis.getOpposite()))
                    && level.getBlockState(center.above()).is(net.minecraft.world.level.block.Blocks.PISTON)
                    && level.getBlockState(center.below()).is(net.minecraft.world.level.block.Blocks.PISTON)) {
                return true;
            }
        }
        return false;
    }

    private static boolean observatoryColumn(Level level, net.minecraft.core.BlockPos mid) {
        return level.getBlockState(mid).is(net.minecraft.world.level.block.Blocks.PISTON)
                && level.getBlockState(mid.above()).is(net.minecraft.world.level.block.Blocks.IRON_BLOCK)
                && level.getBlockState(mid.below()).is(net.minecraft.world.level.block.Blocks.IRON_BLOCK);
    }

    // ---- rocket block state ----

    static CompoundTag rocketState(Level level, BlockPos pos) {
        String key = level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        return SlimefunStorage.get(level.getServer()).machineState(key);
    }

    private static String keyOf(Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    // ---- pad ticking: fuel + cargo loading (upstream LaunchPadCore#tick) ----

    private static void tickPads(ServerLevel level) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        for (String padKey : storage.keysWithId("GF_LAUNCH_PAD_CORE")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(level.getServer(), padKey)) continue;
            if (!padKey.startsWith(dim + ";")) {
                continue;
            }
            Map.Entry<String, String> entry = Map.entry(padKey, "GF_LAUNCH_PAD_CORE");
            BlockPos padPos = parsePos(entry.getKey());
            BlockPos rocketPos = padPos.above();
            String rocketId = SlimefunBlocks.idAt(level, rocketPos);
            if (rocketId == null || !ROCKETS.containsKey(rocketId)) {
                continue;
            }
            RocketSpec spec = ROCKETS.get(rocketId);
            CompoundTag state = rocketState(level, rocketPos);
            if (state.getBooleanOr("launching", false)) {
                continue;
            }
            CompoundTag padState = rocketState(level, padPos);

            // fuel loading: consume one fuel item per tick up to capacity
            int fuel = state.getIntOr("fuel", 0);
            String fuelType = state.getStringOr("fuelType", "");
            if (fuel < spec.fuelCapacity()) {
                ItemStack fuelItem = padSlot(padState, 33);
                String itemId = SlimefunItems.idOf(fuelItem);
                if (!fuelItem.isEmpty() && itemId != null
                        && (fuelType.isEmpty() || fuelType.equals(itemId))
                        && itemId != null && fuelEfficiency(itemId, spec.ion()) > 0) {
                    fuelItem.shrink(1);
                    writePadSlot(padState, 33, fuelItem);
                    state.putInt("fuel", fuel + 1);
                    if (fuelType.isEmpty()) {
                        state.putString("fuelType", itemId);
                    }
                    storage.touchMachines();
                }
            }

            // cargo loading: one item per tick up to storage capacity
            int[] cargoSlots = {27, 28, 29, 30, 36, 37, 38, 39, 45, 46, 47, 48};
            ListTag cargo = state.getListOrEmpty("cargo");
            if (cargo.size() < spec.storageCapacity()) {
                for (int slot : cargoSlots) {
                    ItemStack item = padSlot(padState, slot);
                    if (item.isEmpty()) {
                        continue;
                    }
                    ItemStack one = item.copyWithCount(1);
                    item.shrink(1);
                    writePadSlot(padState, slot, item);
                    cargo.add(Electric.encodeStack(one));
                    state.put("cargo", cargo);
                    storage.touchMachines();
                    break;
                }
            }
        }
    }

    private static BlockPos parsePos(String key) {
        String[] parts = key.split(";");
        return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
    }

    private static ItemStack padSlot(CompoundTag padState, int slot) {
        ListTag items = padState.getListOrEmpty("items");
        return slot < items.size() ? Electric.decodeStack(items.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void writePadSlot(CompoundTag padState, int slot, ItemStack stack) {
        ListTag items = padState.getListOrEmpty("items");
        while (items.size() <= slot) {
            items.add(new CompoundTag());
        }
        items.set(slot, Electric.encodeStack(stack));
        padState.put("items", items);
    }

    // ---- atmosphere / gravity / oxygen (upstream tickOxygen + AlienWorld#tickWorld) ----

    private static void tickAtmosphere(ServerLevel level) {
        tickAtmosphere(level, true);
    }

    private static void tickOxygenOnly(ServerLevel level) {
        tickAtmosphere(level, false);
    }

    private static void tickAtmosphere(ServerLevel level, boolean withAtmosphericEffects) {
        Planet planet = BY_DIM.get(level.dimension().identifier().toString());
        if (planet == null || "earth".equals(planet.id())) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
                continue;
            }
            tickPlayer(player, planet, withAtmosphericEffects);
        }
    }

    /** One 20-tick atmosphere step for a single player on a planet. Package-private
     *  for behavioral tests: the GameTest harness cannot create datapack dimensions,
     *  so tests exercise this directly (dimension wiring is verified on a real server,
     *  where world/dimensions/slimefun/* generates). */
    static void tickPlayer(ServerPlayer player, Planet planet) {
        tickPlayer(player, planet, true);
    }

    static void tickPlayer(ServerPlayer player, Planet planet, boolean withAtmosphericEffects) {
        // gravity: jump boost from log ratio, slow falling for zero gravity
        if (planet.gravityRatio() == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, false, false, false));
        } else if (planet.gravityRatio() != 1.0) {
            // upstream Gravity: amplifier unclamped — negative values on high-gravity
            // worlds are the intended jump-reduction effect
            int lvl = (int) (Math.log(planet.gravityRatio()) / Math.log(1.45)) * -1;
            player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 200, lvl - 1, false, false, false));
        }

        // atmospheric effects reduced by matching suit resistance stat and by
        // powered protection blocks in range (upstream ProtectingBlock/protectionManager)
        if (withAtmosphericEffects) {
            // protectionAt deducts machine energy per call — must only run on the
            // 100-tick atmospheric cadence, not the 20-tick oxygen-only pass
            int coldProtect = protectionAt(player, "COLD");
            int heatProtect = protectionAt(player, "HEAT");
            int radProtect = protectionAt(player, "RADIATION");
            applyAtmosphericEffect(player, planet.cold() - suitStat(player, "cold_resistance") - coldProtect, EffectKind.COLD);
            applyAtmosphericEffect(player, planet.heat() - suitStat(player, "heat_resistance") - heatProtect, EffectKind.HEAT);
            applyAtmosphericEffect(player, planet.radiation() - suitStat(player, "radiation_resistance") - radProtect, EffectKind.RADIATION);
        }

        // oxygen: one per second across the suit; doubling damage without.
        // upstream OxygenSealer: charged sealer within 1000 blocks supplies oxygen directly
        if (planet.oxygenRequired()) {
            boolean moon = "the_moon".equals(planet.id());
            if (oxygenSealed(player)) {
                if (moon) {
                    com.slimefun.fabric.addons.ClayTechOxygen.resetDrain(player);
                }
                SUFFOCATION.remove(player.getUUID());
                return;
            }
            if (moon && com.slimefun.fabric.addons.ClayTechOxygen.tickMoon(
                    player, player.level().getServer().getTickCount())) {
                SUFFOCATION.remove(player.getUUID());
                return;
            }
            if (!consumeOxygen(player)) {
                long damage = SUFFOCATION.merge(player.getUUID(), 2L, (a, b) -> a * b);
                player.sendSystemMessage(Component.literal("You have run out of oxygen!"));
                player.setHealth(Math.max(player.getHealth() - damage, 0));
            } else {
                SUFFOCATION.remove(player.getUUID());
            }
        }
    }

    /** Upstream ProtectingBlock: tier*2 protection within (tier-1)*500+1000 blocks when
     *  charged (energy = tier*256 per slimefun tick for heater/disperser, tier*512 cooling).
     *  Machines are tracked in SlimefunStorage reverse index; charge is deducted once per
     *  atmosphere step per machine (not per player). */
    private static final java.util.Map<String, String[]> PROTECTORS = java.util.Map.of(
            "COLD", new String[]{"GF_SPACE_HEATER_1", "GF_SPACE_HEATER_2", "GF_SPACE_HEATER_3"},
            "HEAT", new String[]{"GF_COOLING_UNIT_1", "GF_COOLING_UNIT_2", "GF_COOLING_UNIT_3"},
            "RADIATION", new String[]{"GF_ION_DISPERSER_1", "GF_ION_DISPERSER_2"});

    static int protectionAt(ServerPlayer player, String effect) {
        var storage = com.slimefun.fabric.SlimefunStorage.get(player.level().getServer());
        if (storage == null) return 0;
        String dim = player.level().dimension().identifier().toString();
        int total = 0;
        for (String id : PROTECTORS.getOrDefault(effect, new String[0])) {
            int tier = id.endsWith("_3") ? 3 : id.endsWith("_2") ? 2 : 1;
            int range = (tier - 1) * 500 + 1000;
            long rangeSq = (long) range * range;
            int perTickEnergy = tier * ("HEAT".equals(effect) ? 512 : 256);
            for (String key : storage.keysWithId(id)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(player.level().getServer(), key)) continue;
                String[] parts = key.split(";");
                if (parts.length != 4 || !parts[0].equals(dim)) continue;
                long dx = Long.parseLong(parts[1]) - player.getBlockX();
                long dy = Long.parseLong(parts[2]) - player.getBlockY();
                long dz = Long.parseLong(parts[3]) - player.getBlockZ();
                if (dx * dx + dy * dy + dz * dz > rangeSq) continue;
                var state = storage.machineState(key);
                long now = player.level().getServer().getTickCount();
                if (state.getLongOr("gf_prot_paid", -1L) == now) {
                    total += tier * 2;
                    continue;
                }
                int charge = storage.charge(key);
                if (charge >= perTickEnergy) {
                    storage.setCharge(key, charge - perTickEnergy);
                    state.putLong("gf_prot_paid", now);
                    total += tier * 2;
                }
            }
        }
        return total;
    }

    /** Upstream OxygenSealer: range 1000, energy 64 per slimefun tick, supplies oxygen
     *  to every player in range while charged. */
    static boolean oxygenSealed(ServerPlayer player) {
        return oxygenSealedAt(player.level().getServer(), player.level().dimension().identifier().toString(),
                player.getBlockX(), player.getBlockY(), player.getBlockZ());
    }

    public static Planet planetForDim(String dim) {
        return BY_DIM.get(dim);
    }

    public static boolean oxygenSealedAdjacentTo(net.minecraft.server.MinecraftServer server, String dim, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (oxygenSealedAt(server, dim, neighbor.getX(), neighbor.getY(), neighbor.getZ())) {
                return true;
            }
        }
        return false;
    }

    /** Position-based variant shared with machine logic (oxygen filler lockout). */
    public static boolean oxygenSealedAt(net.minecraft.server.MinecraftServer server, String dim, long x, long y, long z) {
        var storage = com.slimefun.fabric.SlimefunStorage.get(server);
        if (storage == null) return false;
        for (String key : storage.keysWithId("GF_OXYGEN_SEALER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
            String[] parts = key.split(";");
            if (parts.length != 4 || !parts[0].equals(dim)) continue;
            long dx = Long.parseLong(parts[1]) - x;
            long dy = Long.parseLong(parts[2]) - y;
            long dz = Long.parseLong(parts[3]) - z;
            if (dx * dx + dy * dy + dz * dz > 1000L * 1000L) continue;
            var state = storage.machineState(key);
            long now = server.getTickCount();
            if (state.getLongOr("gf_prot_paid", -1L) == now) return true;
            int charge = storage.charge(key);
            if (charge >= 64) {
                storage.setCharge(key, charge - 64);
                state.putLong("gf_prot_paid", now);
                return true;
            }
        }
        return false;
    }

    static Planet planetById(String id) {
        for (Planet planet : PLANETS) {
            if (planet.id().equals(id)) {
                return planet;
            }
        }
        return null;
    }

    private enum EffectKind { COLD, HEAT, RADIATION }

    private static void applyAtmosphericEffect(ServerPlayer player, int level, EffectKind kind) {
        if (level <= 0) {
            return;
        }
        switch (kind) {
            case COLD -> {
                player.hurtServer((ServerLevel) player.level(), player.damageSources().freeze(), level * 2.0f);
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, Math.min(200, level), false, false, false));
                player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 150 * level, 400));
            }
            case HEAT -> {
                player.igniteForTicks(Math.min(240 * level, 1000));
                if (level > 3) {
                    player.removeEffect(MobEffects.FIRE_RESISTANCE);
                }
            }
            case RADIATION -> player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200, Math.min(200, level - 1), false, false, false));
        }
    }

    /** Upstream SpaceSuitProfile#getStat: summed per-stat upgrade values across
     *  all four worn pieces. */
    private static int suitStat(ServerPlayer player, String stat) {
        int total = 0;
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            total += GalactifunMechanics.stat(player.getItemBySlot(slot), stat);
        }
        return total;
    }

    /** Upstream SpaceSuitProfile#consumeOxygen: one oxygen per 20-tick breath,
     *  stored on the chestplate's visible lore. */
    private static boolean consumeOxygen(ServerPlayer player) {
        ItemStack chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        String id = SlimefunItems.idOf(chest);
        if (id == null || !id.startsWith("GF_SPACE_SUIT")) {
            return false;
        }
        return GalactifunMechanics.consumeOxygen(chest, 1);
    }

    // ---- pad + selector GUIs ----

    private static void openPad(ServerPlayer player, Level level, BlockPos pos) {
        CompoundTag padState = rocketState(level, pos);
        player.openMenu(new SimpleMenuProvider((containerId, inventory, p) -> new ChestMenu(
                net.minecraft.world.inventory.MenuType.GENERIC_9x6, containerId, inventory,
                new PadContainer(padState, SlimefunStorage.get(level.getServer())), 6) {
            @Override
            public void clicked(int slotId, int button, ContainerInput type, net.minecraft.world.entity.player.Player clicker) {
                if (slotId >= 0 && slotId < 54 && !isPadInputSlot(slotId)) {
                    return; // decoration slots are inert
                }
                super.clicked(slotId, button, type, clicker);
            }
        }, com.slimefun.fabric.ComputerGui.windowTitle("Launch Pad", "crafter")));
    }

    private static boolean isPadInputSlot(int slot) {
        if (slot == 33) {
            return true;
        }
        for (int s : new int[]{27, 28, 29, 30, 36, 37, 38, 39, 45, 46, 47, 48}) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    /** Container mirroring pad slots into machine state (visible contents persist). */
    private static final class PadContainer implements net.minecraft.world.Container {
        private final CompoundTag state;
        private final SlimefunStorage storage;

        PadContainer(CompoundTag state, SlimefunStorage storage) {
            this.state = state;
            this.storage = storage;
        }

        @Override
        public int getContainerSize() {
            return 54;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        private static final ItemStack BEZEL = com.slimefun.fabric.ComputerGui.bezel();

        @Override
        public ItemStack getItem(int slot) {
            if (!isPadInputSlot(slot)) {
                return BEZEL.copy();
            }
            return padSlot(state, slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack stack = padSlot(state, slot);
            ItemStack split = stack.split(amount);
            writePadSlot(state, slot, stack);
            storage.touchMachines();
            return split;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack stack = padSlot(state, slot);
            writePadSlot(state, slot, ItemStack.EMPTY);
            storage.touchMachines();
            return stack;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            writePadSlot(state, slot, stack);
            storage.touchMachines();
        }

        @Override
        public void setChanged() {
            storage.touchMachines();
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return true;
        }

        @Override
        public void clearContent() {}
    }

    private static void openRocketSelector(ServerPlayer player, Level level, BlockPos pos, String rocketId) {
        CompoundTag state = rocketState(level, pos);
        if (state.getBooleanOr("launching", false)) {
            player.sendSystemMessage(Component.literal("The rocket is already launching!"));
            return;
        }
        Planet current = BY_DIM.get(level.dimension().identifier().toString());
        if (current == null) {
            player.sendSystemMessage(Component.literal("You cannot travel to space from this world!"));
            return;
        }
        int fuel = state.getIntOr("fuel", 0);
        if (fuel == 0) {
            player.sendSystemMessage(Component.literal("The rocket has no fuel!"));
            return;
        }
        String fuelType = state.getStringOr("fuelType", "");
        double eff = fuelEfficiency(fuelType, ROCKETS.get(rocketId).ion());
        if (eff <= 0) {
            return;
        }
        double maxKm = fuel * KM_PER_FUEL * eff;

        var menu = new SimpleMenuProvider((containerId, inventory, p) -> {
            net.minecraft.world.SimpleContainer icons = new net.minecraft.world.SimpleContainer(27);
            int slot = 0;
            List<Planet> entries = new ArrayList<>();
            for (Planet planet : PLANETS) {
                if (planet.id().equals(current.id())) {
                    continue;
                }
                long dist = (long) distanceBetween(planet, current, System.currentTimeMillis());
                if (dist > maxKm) {
                    continue;
                }
                entries.add(planet);
                int cost = (int) Math.ceil(dist / (KM_PER_FUEL * eff));
                ItemStack icon = new ItemStack(planet.icon());
                icon.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal(planet.display()));
                List<Component> loreLines = new ArrayList<>();
                loreLines.add(Component.literal("Fuel: " + cost));
                // upstream: planet details are gated by the player's knowledge level
                String knowledge = GalactifunKnowledge.levelOf(player.getUUID(), planet.id());
                if (!"NONE".equals(knowledge)) {
                    loreLines.add(Component.literal("Gravity ratio: " + planet.gravityRatio()));
                    StringBuilder env = new StringBuilder();
                    if (planet.cold() > 0) {
                        env.append("Cold ").append(planet.cold()).append(' ');
                    }
                    if (planet.heat() > 0) {
                        env.append("Heat ").append(planet.heat()).append(' ');
                    }
                    if (planet.radiation() > 0) {
                        env.append("Radiation ").append(planet.radiation()).append(' ');
                    }
                    if (planet.oxygenRequired()) {
                        env.append("No oxygen");
                    }
                    if (!env.isEmpty()) {
                        loreLines.add(Component.literal(env.toString().trim()));
                    }
                } else {
                    loreLines.add(Component.literal("Unknown world — visit or observe to learn more"));
                }
                icon.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(loreLines));
                icons.setItem(slot++, icon);
                if (slot >= 27) {
                    break;
                }
            }
            return new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x3, containerId,
                    inventory, icons, 3) {
                @Override
                public void clicked(int slotId, int button, ContainerInput type, net.minecraft.world.entity.player.Player clicker) {
                    if (slotId >= 0 && slotId < entries.size() && clicker instanceof ServerPlayer sp) {
                        Planet destination = entries.get(slotId);
                        sp.closeContainer();
                        beginCoordinatePrompt(sp, level, pos, rocketId, destination, eff, fuel);
                        return;
                    }
                    if (slotId < 27) {
                        return;
                    }
                    super.clicked(slotId, button, type, clicker);
                }
            };
        }, com.slimefun.fabric.ComputerGui.windowTitle("Select Destination", "crafter", 3));
        player.openMenu(menu);
    }

    private static void beginCoordinatePrompt(ServerPlayer player, Level level, BlockPos pos,
            String rocketId, Planet destination, double eff, int fuel) {
        player.sendSystemMessage(Component.literal(
                "Please enter destination coordinates in the form of <x> <z> (i.e. -123 456) or type in anything else to cancel:"));
        Planet current = BY_DIM.get(level.dimension().identifier().toString());
        ChatInput.await(player, text -> {
            if (!text.trim().matches("-?\\d+ -?\\d+")) {
                player.sendSystemMessage(Component.literal("Launch cancelled"));
                return;
            }
            String[] coords = text.trim().split(" ");
            int x = Integer.parseInt(coords[0]);
            int z = Integer.parseInt(coords[1]);
            var server = player.level().getServer();
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION,
                    Identifier.parse(destination.dimension()));
            ServerLevel destLevel = server.getLevel(dimKey);
            if (destLevel == null) {
                player.sendSystemMessage(Component.literal("Destination world unavailable"));
                return;
            }
            int usedFuel = (int) Math.ceil(distanceBetween(destination, current, System.currentTimeMillis()) / (KM_PER_FUEL * eff));
            scheduleLaunch(player, level, pos, rocketId, destLevel, x, z, usedFuel);
        });
    }

    private static void scheduleLaunch(ServerPlayer player, Level level, BlockPos pos, String rocketId,
            ServerLevel destLevel, int x, int z, int usedFuel) {
        CompoundTag state = rocketState(level, pos);
        state.putBoolean("launching", true);
        SlimefunStorage.get(level.getServer()).touchMachines();

        int fuel = state.getIntOr("fuel", 0);
        String fuelType = state.getStringOr("fuelType", "");
        ItemStack fuelLeft = SlimefunItems.stack(fuelType);
        fuelLeft.setCount(Math.max(0, fuel - usedFuel));
        List<ItemStack> cargo = new ArrayList<>();
        for (var tag : state.getListOrEmpty("cargo")) {
            if (tag instanceof CompoundTag compound) {
                cargo.add(Electric.decodeStack(compound));
            }
        }

        // countdown messages (upstream launch-msgs at 40-tick intervals)
        String key = keyOf(level, pos);
        // landing height is resolved at execution time (executeLaunch scans the
        // actual column) — measuring here races chunk generation in the target
        // dimension and embeds the landing chest underground
        BlockPos destPos = new BlockPos(x, destLevel.getMinY(), z);
        LAUNCHES.add(new Launch(key, rocketId, destLevel, destPos, 200, cargo, fuelLeft));
        for (int delay : new int[]{40, 80, 120, 160}) {
            final int d = delay;
            serverLater(level.getServer(), delay, () -> player.sendSystemMessage(
                    Component.literal("Launching in " + (200 - d) / 20 + "...")));
        }
        player.sendSystemMessage(Component.literal("Initiating launch sequence..."));
    }

    /** Simple server-tick scheduler for countdown steps. */
    private static final List<long[]> TASKS = new ArrayList<>();
    private static final List<Runnable> TASK_RUNNABLES = new ArrayList<>();

    private static void serverLater(net.minecraft.server.MinecraftServer server, int delayTicks, Runnable runnable) {
        TASKS.add(new long[]{server.getTickCount() + delayTicks});
        TASK_RUNNABLES.add(runnable);
    }

    private static void tickLaunches(net.minecraft.server.MinecraftServer server) {
        long now = server.getTickCount();
        for (int i = TASKS.size() - 1; i >= 0; i--) {
            if (TASKS.get(i)[0] <= now) {
                TASK_RUNNABLES.get(i).run();
                TASKS.remove(i);
                TASK_RUNNABLES.remove(i);
            }
        }
        List<Launch> done = new ArrayList<>();
        for (int i = LAUNCHES.size() - 1; i >= 0; i--) {
            Launch launch = LAUNCHES.get(i);
            if (--launch.ticks > 0) {
                continue;
            }
            done.add(launch);
            LAUNCHES.remove(i);
        }
        for (Launch launch : done) {
            executeLaunch(server, launch);
        }
    }

    static void executeLaunch(net.minecraft.server.MinecraftServer server, Launch launch) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        String[] parts = launch.rocketKey.split(";");
        ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0]));
        ServerLevel origin = server.getLevel(dimKey);
        if (origin == null) {
            return;
        }
        BlockPos rocketPos = new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));

        // resolve the true surface now: the destination chunk must exist, then
        // scan top-down for the first solid block with air above it
        launch.destLevel.getChunkAt(launch.destPos);
        int scanX = launch.destPos.getX();
        int scanZ = launch.destPos.getZ();
        int topY = launch.destLevel.getMaxY() - 1;
        int surfaceY = launch.destLevel.getMinY() + 4;
        for (int y = topY; y > launch.destLevel.getMinY() + 4; y--) {
            BlockPos probe = new BlockPos(scanX, y, scanZ);
            var bs = launch.destLevel.getBlockState(probe);
            if (!bs.isAir() && bs.isSolidRender()
                    && launch.destLevel.getBlockState(probe.above()).isAir()) {
                surfaceY = y + 1;
                break;
            }
        }
        BlockPos chestPos = new BlockPos(scanX, surfaceY, scanZ);
        if (!launch.destLevel.getBlockState(chestPos).is(Blocks.CHEST)) {
            launch.destLevel.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        }
        var chestEntity = launch.destLevel.getBlockEntity(chestPos);
        if (chestEntity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            if (!launch.fuelLeft.isEmpty() && launch.fuelLeft.getCount() > 0) {
                chest.setItem(0, launch.fuelLeft);
            }
            chest.setItem(1, SlimefunItems.stack(launch.rocketId));
            int slot = 2;
            for (ItemStack item : launch.cargo) {
                if (slot < 27) {
                    chest.setItem(slot++, item);
                }
            }
        }

        // carry entities within 5 blocks of the rocket (upstream radius^2 = 25)
        for (Entity entity : origin.getEntities((Entity) null,
                new net.minecraft.world.phys.AABB(rocketPos).inflate(5))) {
            if (!(entity instanceof LivingEntity) && !(entity instanceof net.minecraft.world.entity.item.ItemEntity)) {
                continue;
            }
            if (entity instanceof ServerPlayer sp) {
                sp.teleportTo(launch.destLevel, chestPos.getX() + 0.5, chestPos.getY() + 1, chestPos.getZ() + 0.5,
                        java.util.Set.of(), sp.getYRot(), sp.getXRot(), true);
                Planet landed = BY_DIM.get(launch.destLevel.dimension().identifier().toString());
                if (landed != null) {
                    GalactifunKnowledge.bumpBasic(sp.getUUID(), landed.id());
                }
            } else {
                Entity copy = entity;
                copy.teleportTo(launch.destLevel, chestPos.getX() + 0.5, chestPos.getY() + 1, chestPos.getZ() + 0.5,
                        java.util.Set.of(), entity.getYRot(), entity.getXRot(), true);
            }
        }

        // the rocket block is consumed by the launch
        origin.setBlockAndUpdate(rocketPos, Blocks.AIR.defaultBlockState());
        storage.removeBlock(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        storage.clearMachineState(launch.rocketKey);
    }
}
