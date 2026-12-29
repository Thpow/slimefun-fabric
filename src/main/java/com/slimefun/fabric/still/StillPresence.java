package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The per-player packet layer of the high siddhis (design 9.1): everything here
 * is cosmetic or personal — no items, no energy, no machine throughput, and
 * nothing that other players' clients must agree on.
 *
 * Rank 5 — personal light: a moving light block exists only in packets sent to
 *   the keeper; the world itself never changes.
 * Rank 8 — Mirror: while calm, the first hostile projectile every thirty
 *   seconds is turned back on its shooter.
 * Rank 10 — Sky-seat personal sky: while seated in mid-air the player is sent
 *   a personal dawn and clear sky; the world's real time is untouched.
 * Rank 12 — Unbind: a double-sneak slips the player into a ten-second
 *   spectator-like light form on a ten-minute cooldown; while the body is
 *   set down a bounded column of mote displays stands in its place
 *   (StillUnbindVisuals), and the return is a white FLASH and one deep bell.
 * Ranks 10/13 — the halo and the golden motes, visible particles bounded to a
 *   few dozen per second per player.
 */
public final class StillPresence {

    private StillPresence() {}

    private static final Map<UUID, BlockPos> lightPositions = new HashMap<>();
    private static final Map<UUID, Long> mirrorCooldown = new HashMap<>();
    private static final Map<UUID, Long> unbindCooldown = new HashMap<>();
    private static final Map<UUID, Integer> unbindUntil = new HashMap<>();
    private static final Map<UUID, long[]> sneakPresses = new HashMap<>();
    private static final Map<UUID, Boolean> wasSneaking = new HashMap<>();
    private static final Map<UUID, Boolean> skySeated = new HashMap<>();
    private static final Map<UUID, Boolean> quietSky = new HashMap<>();
    private static int haloTick = 0;

    /** A particle motif unlocked onto the high-rank halo. The visible pattern
     *  budget stays fixed: after the first eight, newer unlocks rotate through
     *  the halo instead of stacking without bound. */
    record HaloMotif(String id, net.minecraft.core.particles.SimpleParticleType particle,
            MotifShape shape, double radius, double speed, int phase) {
    }

    enum MotifShape {
        ORBIT,
        TWIN_ORBIT,
        TRAIL,
        CROWN,
        VERTICAL_RING,
        PULSE
    }

    private static final int MAX_ACTIVE_MOTIFS = 8;
    private static final net.minecraft.core.particles.SimpleParticleType[] PROCEDURAL_PARTICLES = {
            ParticleTypes.END_ROD, ParticleTypes.CHERRY_LEAVES, ParticleTypes.SOUL,
            ParticleTypes.ENCHANT, ParticleTypes.ELECTRIC_SPARK, ParticleTypes.SNOWFLAKE,
            ParticleTypes.SPORE_BLOSSOM_AIR, ParticleTypes.REVERSE_PORTAL
    };
    private static final MotifShape[] PROCEDURAL_SHAPES = MotifShape.values();

    /** Authored opening of the long halo unlock list; later Kalpas derive
     *  deterministic `aeon` variants from the same particles, shapes, radii and
     *  phases so the axis remains open-ended without a hard-coded cap. */
    private static final List<HaloMotif> AUTHORED_MOTIFS = List.of(
            new HaloMotif("gilded-comet", ParticleTypes.END_ROD, MotifShape.TRAIL, 0.92, 1.20, 0),
            new HaloMotif("cherry-petals", ParticleTypes.CHERRY_LEAVES, MotifShape.TWIN_ORBIT, 0.82, 0.75, 1),
            new HaloMotif("soul-lantern", ParticleTypes.SOUL, MotifShape.ORBIT, 0.72, 1.45, 2),
            new HaloMotif("enchanted-script", ParticleTypes.ENCHANT, MotifShape.VERTICAL_RING, 0.76, 0.65, 3),
            new HaloMotif("bell-note", ParticleTypes.NOTE, MotifShape.ORBIT, 0.96, 1.05, 4),
            new HaloMotif("banked-ember", ParticleTypes.FLAME, MotifShape.TRAIL, 0.68, 1.30, 5),
            new HaloMotif("mercy-heart", ParticleTypes.HEART, MotifShape.PULSE, 0.42, 1.00, 6),
            new HaloMotif("quick-spark", ParticleTypes.ELECTRIC_SPARK, MotifShape.TWIN_ORBIT, 0.88, 1.65, 7),
            new HaloMotif("wax-seal", ParticleTypes.WAX_OFF, MotifShape.ORBIT, 0.64, 0.85, 8),
            new HaloMotif("deep-echo", ParticleTypes.SCULK_SOUL, MotifShape.VERTICAL_RING, 0.82, 0.55, 9),
            new HaloMotif("verdant-step", ParticleTypes.HAPPY_VILLAGER, MotifShape.TRAIL, 0.78, 1.10, 10),
            new HaloMotif("snow-meditation", ParticleTypes.SNOWFLAKE, MotifShape.TWIN_ORBIT, 0.70, 0.95, 11),
            new HaloMotif("falling-nectar", ParticleTypes.FALLING_NECTAR, MotifShape.ORBIT, 0.90, 0.70, 12),
            new HaloMotif("honeyed-breath", ParticleTypes.DRIPPING_HONEY, MotifShape.PULSE, 0.38, 0.80, 13),
            new HaloMotif("spore-bloom", ParticleTypes.SPORE_BLOSSOM_AIR, MotifShape.CROWN, 0.62, 1.00, 14),
            new HaloMotif("reverse-horizon", ParticleTypes.REVERSE_PORTAL, MotifShape.VERTICAL_RING, 0.86, 0.60, 15));

    /** One-second pass for a player, driven from StillSiddhi.tickPassives. */
    public static void tick(ServerPlayer player, SlimefunStorage storage, int rank) {
        if (rank >= 5) {
            tickLight(player);
        }
        tickSkySeat(player, rank);
        tickUnbind(player, rank);
        tickQuietSun(player, storage);
        if (rank >= 10) {
            tickHalo(player, rank);
        }
    }

    /** Player-quit cleanup so dead entries never accumulate. */
    public static void drop(UUID player) {
        lightPositions.remove(player);
        mirrorCooldown.remove(player);
        unbindCooldown.remove(player);
        unbindUntil.remove(player);
        sneakPresses.remove(player);
        wasSneaking.remove(player);
        skySeated.remove(player);
        quietSky.remove(player);
        StillMirrorFx.drop(player);
        StillUnbindVisuals.end(player);
    }

    // ---------- rank 5: personal light ----------

    private static void tickLight(ServerPlayer player) {
        if (Boolean.getBoolean("slimefun.gametest") || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        UUID id = player.getUUID();
        BlockPos now = player.blockPosition().above();
        BlockPos last = lightPositions.get(id);
        if (now.equals(last)) {
            return;
        }
        // restore the real block where the light was, then paint the new one —
        // only ever over air, so nothing real is ever hidden for long
        if (last != null) {
            player.connection.send(new ClientboundBlockUpdatePacket(
                    level, last));
        }
        if (level.getBlockState(now).isAir()) {
            player.connection.send(new ClientboundBlockUpdatePacket(
                    now, Blocks.LIGHT.defaultBlockState()));
        }
        lightPositions.put(id, now.immutable());
    }

    // ---------- rank 8: mirror reflect ----------

    /**
     * Projectile damage hook (ALLOW_DAMAGE): reflect the hit back at the
     * shooter. Returns true when the damage was reflected — the event must be
     * cancelled. Interpretation documented in the pack description: the mirror
     * is always polished while the keeper is calm rather than armed for a
     * two-second window.
     */
    public static boolean tryMirrorReflect(ServerPlayer player,
            net.minecraft.world.damagesource.DamageSource source) {
        var direct = source.getDirectEntity();
        if (!(direct instanceof net.minecraft.world.entity.projectile.Projectile projectile)) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        int rank = StillPath.rank(SlimefunStorage.get(level.getServer()), player.getUUID());
        if (rank < 8 || StillSiddhi.calm(player.getUUID()) <= 50) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - mirrorCooldown.getOrDefault(player.getUUID(), 0L) < 30_000) {
            return false;
        }
        mirrorCooldown.put(player.getUUID(), now);
        var v = projectile.getDeltaMovement();
        // impact handlers (GunBullet, arrows) discard the original no matter how
        // the damage event ends — the reflection is a rebounded copy
        // shot-carrying projectiles (gun bullets, energy bolts) are vanilla
        // entity types whose behavior lives outside NBT — they need their own copy
        net.minecraft.world.entity.Entity copy =
                com.slimefun.fabric.ShotProjectiles.copy(projectile, level);
        boolean shotCopy = copy != null;
        if (copy == null) {
            var type = ((net.minecraft.world.entity.Entity) projectile).getType();
            copy = type.create(level, net.minecraft.world.entity.EntitySpawnReason.NATURAL);
        }
        if (copy != null) {
            if (!shotCopy) {
                // clone the original's NBT so a thrown trident keeps its item,
                // enchantments and name — the default instance carries nothing
                var nbt = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                        net.minecraft.util.ProblemReporter.DISCARDING,
                        ((net.minecraft.world.entity.Entity) projectile).registryAccess());
                ((net.minecraft.world.entity.Entity) projectile).saveWithoutId(nbt);
                var tag = nbt.buildResult();
                tag.remove("UUID");
                copy.load(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, copy.registryAccess(), tag));
            }
            copy.snapTo(((net.minecraft.world.entity.Entity) projectile).getX(),
                    ((net.minecraft.world.entity.Entity) projectile).getY(),
                    ((net.minecraft.world.entity.Entity) projectile).getZ());
            copy.setDeltaMovement(-v.x * 1.2, -v.y * 1.2 + 0.05, -v.z * 1.2);
            if (copy instanceof net.minecraft.world.entity.projectile.Projectile copyProj) {
                copyProj.setOwner(player);
            }
            level.addFreshEntity(copy);
        }
        ((net.minecraft.world.entity.Entity) projectile).discard();
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§7The mirror catches it."), true);
        // the rank-8 flash: a thin disc between keeper and shot plus two
        // brief eye motes — cosmetic only, once per real reflection
        StillMirrorFx.flash(player, level, (net.minecraft.world.entity.Entity) projectile);
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(
                            ParticleTypes.FLASH, 0xFFFFFF),
                    player.getX(), player.getY() + 1.2, player.getZ(), 1, 0, 0, 0, 0);
        }
        return true;
    }

    // ---------- rank 10: sky-seat personal sky ----------

    private static void tickSkySeat(ServerPlayer player, int rank) {
        UUID id = player.getUUID();
        boolean seated = rank >= 10 && player.isShiftKeyDown() && !player.onGround()
                && !player.getAbilities().flying;
        boolean was = skySeated.getOrDefault(id, false);
        if (seated == was) {
            if (seated && player.tickCount % 100 == 0 && player.level() instanceof ServerLevel level) {
                sendDawn(player, level);
            }
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (seated) {
            sendDawn(player, level);
        } else {
            sendRealSky(player, level);
        }
        skySeated.put(id, seated);
    }

    /** true while the personal-sky layer holds this player sky-seated;
     *  package-visible for tests. */
    static boolean isSkySeated(UUID player) {
        return skySeated.getOrDefault(player, false);
    }

    private static void sendRealSky(ServerPlayer player, ServerLevel level) {
        // restore the real sky: the overworld clock's actual state
        var clockKey = net.minecraft.world.clock.WorldClocks.OVERWORLD;
        var holder = level.getServer().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                .getOrThrow(clockKey);
        var inst = level.getServer().overworld().clockManager().getInstance(holder);
        if (inst != null) {
            player.connection.send(new ClientboundSetTimePacket(level.getGameTime(),
                    java.util.Map.of(holder, new net.minecraft.world.clock.ClockNetworkState(
                            inst.totalTicks(), inst.partialTick(), inst.rate()))));
        }
    }

    private static void sendDawn(ServerPlayer player, ServerLevel level) {
        // dawn at 23000 ticks advancing at the normal rate, plus a clear sky.
        // Both packets are per-player — the world itself never changes.
        var clockKey = net.minecraft.world.clock.WorldClocks.OVERWORLD;
        var holder = level.getServer().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                .getOrThrow(clockKey);
        player.connection.send(new ClientboundSetTimePacket(level.getGameTime(),
                java.util.Map.of(holder, new net.minecraft.world.clock.ClockNetworkState(
                        23000, 0.0f, 1.0f))));
        player.connection.send(new ClientboundGameEventPacket(
                ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 0.0f));
        player.connection.send(new ClientboundGameEventPacket(
                ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 0.0f));
    }

    // ---------- rank 13: Quiet Sun shared sky ----------

    private static void tickQuietSun(ServerPlayer player, SlimefunStorage storage) {
        UUID id = player.getUUID();
        boolean affected = StillSiddhi.quietSunAffected(player, storage);
        boolean was = quietSky.getOrDefault(id, false);
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        boolean seated = skySeated.getOrDefault(id, false);
        if (affected) {
            if (!seated && player.tickCount % 100 == 0) {
                sendGoldenHour(player, level);
            }
            if (!Boolean.getBoolean("slimefun.gametest")) {
                // a quiet edge of gold around everyone sharing the sun — two motes
                // per second per beneficiary, deliberately below the source halo
                var rng = player.getRandom();
                for (int i = 0; i < 2; i++) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            player.getX() + (rng.nextDouble() - 0.5) * 2.0,
                            player.getY() + 0.5 + rng.nextDouble() * 1.5,
                            player.getZ() + (rng.nextDouble() - 0.5) * 2.0,
                            1, 0, 0.01, 0, 0);
                }
            }
        } else if (was && !seated) {
            sendRealSky(player, level);
        }
        quietSky.put(id, affected);
    }

    private static void sendGoldenHour(ServerPlayer player, ServerLevel level) {
        // fixed low sun at sunset, still advancing at the normal rate, with rain
        // and thunder hidden for that player only — never a world-time change
        var clockKey = net.minecraft.world.clock.WorldClocks.OVERWORLD;
        var holder = level.getServer().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                .getOrThrow(clockKey);
        player.connection.send(new ClientboundSetTimePacket(level.getGameTime(),
                java.util.Map.of(holder, new net.minecraft.world.clock.ClockNetworkState(
                        12000, 0.0f, 1.0f))));
        player.connection.send(new ClientboundGameEventPacket(
                ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 0.0f));
        player.connection.send(new ClientboundGameEventPacket(
                ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 0.0f));
    }

    // ---------- rank 12: unbind ----------

    private static void tickUnbind(ServerPlayer player, int rank) {
        UUID id = player.getUUID();
        // end an active unbind: back to survival exactly where the form drifted.
        // the deadline is wall-clock in the player's persistent state so a
        // relog (which resets tickCount) or a restart (which clears memory)
        // can never strand anyone in the light form
        long deadline = storage0(player).still(id).getLongOr("unbindUntil", 0);
        if (deadline > 0 && System.currentTimeMillis() >= deadline) {
            long finalDeadline = deadline;
            storage0(player).stillUpdate(id, still -> still.remove("unbindUntil"));
            unbindUntil.remove(id);
            StillUnbindVisuals.end(id);
            if (player.gameMode() == GameType.SPECTATOR) {
                player.setGameMode(GameType.SURVIVAL);
            }
            if (!Boolean.getBoolean("slimefun.gametest") && player.level() instanceof ServerLevel level) {
                level.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(
                                ParticleTypes.FLASH, 0xFFFFFF),
                        player.getX(), player.getY() + 1.0, player.getZ(), 1, 0, 0, 0, 0);
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                        net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvents.BELL_BLOCK),
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        player.getX(), player.getY(), player.getZ(),
                        1.0f, 0.5f, player.getRandom().nextLong()));
            }
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The light returns to the body."), true);
            return;
        }
        if (deadline > 0) {
            // relog/restart safety net: the persistent deadline is the source
            // of truth, so a fresh login restores the in-memory flag that
            // drives the mote column in pollSneakEdges
            unbindUntil.putIfAbsent(id, player.tickCount + 200);
        }
    }

    /**
     * Per-tick sneak-edge poll (wired from StillPath's END_SERVER_TICK): a
     * human double-tap spans only a few ticks, so this cannot live in the
     * once-per-second presence tick without missing almost every attempt.
     */
    public static void pollSneakEdges(net.minecraft.server.MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        StillSeatHalo.tick(server);
        java.util.Set<UUID> online = new java.util.HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
        }
        // logout reaping: the persistent deadline still stands, but the
        // cosmetic entities are real server entities and must be discarded
        unbindUntil.keySet().removeIf(id -> {
            if (online.contains(id)) {
                return false;
            }
            StillUnbindVisuals.end(id);
            return true;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (unbindUntil.containsKey(id)) {
                StillUnbindVisuals.tick(player);
            }
            boolean sneaking = player.isShiftKeyDown();
            boolean was = wasSneaking.getOrDefault(id, false);
            if (sneaking && !was && storage.hasStillState(id)
                    && StillPath.rank(storage, id) >= 12 && !unbindUntil.containsKey(id)
                        && !StillCloudStep.isActive(id)) {
                long now = System.currentTimeMillis();
                long[] presses = sneakPresses.computeIfAbsent(id, k -> new long[2]);
                presses[0] = presses[1];
                presses[1] = now;
                if (presses[0] != 0 && presses[1] - presses[0] < 1000
                        && now - unbindCooldown.getOrDefault(id, 0L) >= 600_000
                        && player.gameMode() == GameType.SURVIVAL) {
                    unbindCooldown.put(id, now);
                    unbindUntil.put(id, player.tickCount + 200);
                    SlimefunStorage.get(server).stillUpdate(id, still ->
                            still.putLong("unbindUntil", now + 10_000));
                    player.setGameMode(GameType.SPECTATOR);
                    if (player.level() instanceof ServerLevel level) {
                        StillUnbindVisuals.begin(player, level);
                    }
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "§8The body is set down. Ten breaths of light."), true);
                }
            }
            wasSneaking.put(id, sneaking);
        }
    }

    // ---------- ranks 10/13: halos and motes ----------

    private static void tickHalo(ServerPlayer player, int rank) {
        if (Boolean.getBoolean("slimefun.gametest") || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        // the siddhi switch hides the halo and motes only — calm and the
        // rank powers underneath are untouched
        if (!StillVisuals.on(storage0(player), player.getUUID(), StillVisuals.Visual.HALO)) {
            return;
        }
        if (StillSiddhi.calm(player.getUUID()) <= 50) {
            return;
        }
        haloTick++;
        double cx = player.getX();
        double cy = player.getY() + 2.1;
        double cz = player.getZ();
        // a slow-rotating halo: the first ring belongs to rank 10; every
        // completed Kalpa adds another ring or counter-phase motif. The count
        // is capped so a high-Kalpa keeper still costs only a few dozen
        // particles per second (design 9.3).
        double angle0 = (haloTick % 360) * Math.PI / 180.0;
        int kalpa = storage0(player).still(player.getUUID()).getIntOr("kalpa", 0);
        int rings = haloRings(kalpa);
        for (int ring = 0; ring < rings; ring++) {
            double radius = 0.5 + ring * 0.11;
            double offset = ring % 2 == 0 ? ring * 0.35 : -ring * 0.55;
            for (int i = 0; i < 6; i++) {
                double a = angle0 + offset + i * Math.PI / 3;
                level.sendParticles(ring % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CHERRY_LEAVES,
                        cx + Math.cos(a) * radius, cy + ring * 0.03, cz + Math.sin(a) * radius,
                        1, 0, 0, 0, 0);
            }
        }
        List<HaloMotif> motifs = activeHaloMotifs(kalpa, haloTick);
        for (int i = 0; i < motifs.size(); i++) {
            emitHaloMotif(level, motifs.get(i), i, angle0, cx, cy, cz);
        }
        if (rank >= 13) {
            // quiet sun: cherry and gold motes drifting in a wide sphere
            var rng = player.getRandom();
            for (int i = 0; i < 8; i++) {
                level.sendParticles(rng.nextBoolean() ? ParticleTypes.CHERRY_LEAVES
                                : ParticleTypes.END_ROD,
                        cx + (rng.nextDouble() - 0.5) * 16,
                        cy + rng.nextDouble() * 3 - 1,
                        cz + (rng.nextDouble() - 0.5) * 16,
                        1, 0, 0.01, 0, 0);
            }
            if (StillSiddhi.quietSunActive(player, storage0(player))) {
                // active sun disc: a second wider counter-rotating ring
                double sunAngle = -angle0 * 1.7;
                for (int i = 0; i < 12; i++) {
                    double a = sunAngle + i * Math.PI / 6;
                    level.sendParticles(ParticleTypes.END_ROD,
                            cx + Math.cos(a) * 1.1, cy + 0.15, cz + Math.sin(a) * 1.1,
                            1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** Halo ring count visible to tests. One base ring plus one per early
     *  Kalpa, capped at five distinct rings before motif variation takes over. */
    public static int haloRings(int kalpaCount) {
        return Math.min(5, 1 + Math.max(0, kalpaCount));
    }

    /** Number of motif unlocks for a Kalpa count. The first four Kalpas add
     *  rings; every later Kalpa adds a colour/motif to the rotating halo list. */
    static int unlockedHaloMotifs(int kalpaCount) {
        return Math.max(0, kalpaCount - 4);
    }

    /** Active motif window for a halo tick. At most eight motifs emit at once;
     *  beyond that the unlocked list rotates circularly so high-Kalpa keepers
     *  keep changing without unbounded particle cost. Package-visible for tests. */
    static List<HaloMotif> activeHaloMotifs(int kalpaCount, long tick) {
        int unlocked = unlockedHaloMotifs(kalpaCount);
        int active = Math.min(MAX_ACTIVE_MOTIFS, unlocked);
        List<HaloMotif> result = new ArrayList<>(active);
        if (active == 0) {
            return result;
        }
        int start = unlocked <= MAX_ACTIVE_MOTIFS ? 0
                : (int) Math.floorMod(tick / 5, unlocked);
        for (int i = 0; i < active; i++) {
            result.add(haloMotif((start + i) % unlocked));
        }
        return result;
    }

    /** Motif by unlock index. Zero-based because Kalpa unlock counts are too. */
    static HaloMotif haloMotif(int index) {
        if (index < AUTHORED_MOTIFS.size()) {
            return AUTHORED_MOTIFS.get(index);
        }
        int derived = index - AUTHORED_MOTIFS.size();
        var particle = PROCEDURAL_PARTICLES[Math.floorMod(index * 5 + derived, PROCEDURAL_PARTICLES.length)];
        MotifShape shape = PROCEDURAL_SHAPES[Math.floorMod(index * 3 + 1, PROCEDURAL_SHAPES.length)];
        double radius = 0.54 + Math.floorMod(index * 7, 9) * 0.045;
        double speed = 0.55 + Math.floorMod(index * 11, 12) * 0.1;
        return new HaloMotif("aeon-" + (index + 1), particle, shape, radius, speed, index);
    }

    private static void emitHaloMotif(ServerLevel level, HaloMotif motif, int index,
            double angle0, double cx, double cy, double cz) {
        double base = angle0 * motif.speed() + motif.phase() * 0.71 + index * 0.37;
        switch (motif.shape()) {
            case ORBIT -> emitParticle(level, motif, cx + Math.cos(base) * motif.radius(),
                    cy + 0.05 * Math.sin(base * 1.7), cz + Math.sin(base) * motif.radius());
            case TWIN_ORBIT -> {
                emitParticle(level, motif, cx + Math.cos(base) * motif.radius(), cy,
                        cz + Math.sin(base) * motif.radius());
                emitParticle(level, motif, cx - Math.cos(base) * motif.radius(), cy + 0.04,
                        cz - Math.sin(base) * motif.radius());
            }
            case TRAIL -> {
                for (int trail = 0; trail < 2; trail++) {
                    double a = base - trail * 0.28;
                    emitParticle(level, motif, cx + Math.cos(a) * motif.radius(),
                            cy - trail * 0.035, cz + Math.sin(a) * motif.radius());
                }
            }
            case CROWN -> {
                double sideX = Math.cos(base) * 0.34;
                double sideZ = Math.sin(base) * 0.34;
                emitParticle(level, motif, cx + sideX, cy + 0.24, cz + sideZ);
                emitParticle(level, motif, cx - sideX, cy + 0.18, cz - sideZ);
            }
            case VERTICAL_RING -> {
                double plane = motif.phase() * 0.43 + angle0 * 0.2;
                double axisX = Math.cos(plane);
                double axisZ = Math.sin(plane);
                for (int sign = -1; sign <= 1; sign += 2) {
                    double a = base + (sign < 0 ? Math.PI : 0);
                    double horizontal = Math.cos(a) * motif.radius();
                    double vertical = Math.sin(a) * motif.radius() * 0.45;
                    emitParticle(level, motif, cx + axisX * horizontal, cy + vertical,
                            cz + axisZ * horizontal);
                }
            }
            case PULSE -> {
                if (Math.floorMod(haloTick + motif.phase(), 4) == 0) {
                    emitParticle(level, motif, cx, cy + 0.12, cz);
                }
            }
        }
    }

    private static void emitParticle(ServerLevel level, HaloMotif motif,
            double x, double y, double z) {
        level.sendParticles(motif.particle(), x, y, z, 1, 0, 0, 0, 0);
    }

    private static SlimefunStorage storage0(ServerPlayer player) {
        return SlimefunStorage.get(player.level().getServer());
    }

    /** test-visible mirror cooldown setter */
    public static void clearMirrorCooldown(UUID player) {
        mirrorCooldown.remove(player);
    }
}
