package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic layer for the rank-13 Quiet Sun (design 9.1): while a keeper's
 * five-minute sun is up, a three-block halo of twenty-four small full-bright
 * display motes circles them in two counter-rotating rings — one gold-nugget
 * ring, one cherry-leaf ring — with a full-bright sun-disc substitute standing
 * behind the keeper, sparse cherry and gold motes drifting in the sixteen-block
 * sharing sphere, and a quiet sustained chord of bell and chime tones.
 *
 * <p>There is no round sun-disc art for a vanilla client, so the disc is the
 * closest honest stand-in: a large full-bright {@code SUNFLOWER} item display
 * billboarding at head height behind the keeper. The deviation is documented
 * in the pack description.
 *
 * <p>Lifecycle follows the sun itself: {@link #poll} runs inside StillPath's
 * END_SERVER_TICK beside the other Still cosmetic pollers, so expiry,
 * logout, death, spectator mode, dimension change, calm loss and rank loss
 * all reap through the same per-tick pass. The presentation belongs to the
 * source keeper only — guests inside the radius share the passive boons and
 * their own small motes ({@code StillPresence.tickQuietSun}), never the halo.
 * Every display overrides {@code shouldBeSaved()} to false, carries the
 * {@link #TAG} and owner tags, writes no blocks, and has no collision.
 *
 * <p>The persisted siddhi visual switch gates only this presentation; the
 * Quiet Sun's cooldown, duration and shared passives are never switched.
 */
final class StillQuietSun {

    private StillQuietSun() {}

    static final String TAG = "sf_still_quiet_sun";
    static final String OWNER_TAG = "sf_still_quiet_sun_owner;";
    /** twelve motes per ring, two rings — the design's 24-display halo */
    private static final int RING_MOTES = 12;
    private static final double HALO_RADIUS = 3.0;
    /** one chord breath roughly every four seconds — sustained, not spammed */
    private static final int CHORD_INTERVAL = 80;
    /** sparse drifting motes inside the sharing sphere */
    private static final int MOTE_INTERVAL = 5;
    private static final int MOTES_PER_BURST = 3;
    private static final double MOTE_RADIUS = 16.0;
    /** hard cap on simultaneous presentations; normally there is at most one */
    private static final int MAX_SUNS = 8;
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(0xFFD75E, 0.8f);

    private static final class Sun {
        String dim;
        final List<Display.ItemDisplay> ringA = new ArrayList<>(RING_MOTES);
        final List<Display.ItemDisplay> ringB = new ArrayList<>(RING_MOTES);
        Display.ItemDisplay disc;
        int age;
    }

    private static final Map<UUID, Sun> ACTIVE = new HashMap<>();

    /** Per-tick pass, wired from StillPath's END_SERVER_TICK next to
     *  {@code StillLantern.tick} — the same per-player Still tick, not a
     *  parallel timer. */
    static void poll(MinecraftServer server) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
        }
        var it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!online.contains(entry.getKey())) {
                end(entry.getValue());
                it.remove();
            }
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickPlayer(player, storage);
        }
    }

    private static void tickPlayer(ServerPlayer player, SlimefunStorage storage) {
        UUID id = player.getUUID();
        if (!eligible(player, storage)) {
            end(id);
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        Sun sun = ACTIVE.get(id);
        if (sun != null && !dim.equals(sun.dim)) {
            // dimension change: the displays live in the old level — reap them
            // there and let the sun rise fresh in the new one
            end(id);
            sun = null;
        }
        if (sun == null) {
            if (ACTIVE.size() >= MAX_SUNS) {
                return; // bounded budget: the rare crowded sky keeps earlier suns
            }
            sun = spawn(player, level, dim);
            ACTIVE.put(id, sun);
        }
        sun.age++;
        move(player, level, sun);
        emit(player, level, sun);
    }

    /** The presentation rides exactly the Quiet Sun window of the source
     *  keeper: {@link StillSiddhi#quietSunActive} already gates on rank 13,
     *  calm above 50 and the five-minute deadline; we add alive/non-spectator
     *  and the persisted visual switch. Never the borrowed effective rank —
     *  guests share passives, not the halo. */
    private static boolean eligible(ServerPlayer player, SlimefunStorage storage) {
        return StillSiddhi.quietSunActive(player, storage)
                && player.isAlive()
                && !player.isSpectator()
                && StillVisuals.on(player, StillVisuals.Visual.QUIET_SUN);
    }

    private static Sun spawn(ServerPlayer player, ServerLevel level, String dim) {
        Sun sun = new Sun();
        sun.dim = dim;
        double cy = player.getY() + 2.5;
        for (int i = 0; i < RING_MOTES; i++) {
            sun.ringA.add(mote(level, player, Items.GOLD_NUGGET));
            sun.ringB.add(mote(level, player, Items.CHERRY_LEAVES));
        }
        sun.disc = newDisplay(level, new ItemStack(Items.SUNFLOWER), 1.9f);
        sun.disc.snapTo(player.getX(), player.getY() + 1.9, player.getZ());
        sun.disc.addTag(TAG);
        sun.disc.addTag(OWNER_TAG + player.getUUID());
        level.addFreshEntity(sun.disc);
        move(player, level, sun);
        chord(player, level);
        return sun;
    }

    private static Display.ItemDisplay mote(ServerLevel level, ServerPlayer player,
            net.minecraft.world.item.Item item) {
        Display.ItemDisplay display = newDisplay(level, new ItemStack(item), 0.3f);
        // positioned before the spawn packet so a fresh halo never blinks at
        // the world origin for one tick
        display.snapTo(player.getX(), player.getY() + 2.5, player.getZ());
        display.addTag(TAG);
        display.addTag(OWNER_TAG + player.getUUID());
        level.addFreshEntity(display);
        return display;
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newDisplay(ServerLevel level, ItemStack stack, float scale) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(stack);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.6f);
        display.setTransformation(new Transformation(new Vector3f(0.0f, 0.0f, 0.0f),
                new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
        return display;
    }

    /** Repositions the halo and the disc every tick so they track the keeper:
     *  ring A turns clockwise at head halo height, ring B counter-rotates on
     *  an inclined orbit, and the disc stands just behind the keeper's back. */
    private static void move(ServerPlayer player, ServerLevel level, Sun sun) {
        double cx = player.getX();
        double cy = player.getY() + 2.5;
        double cz = player.getZ();
        double angleA = sun.age * 0.05;
        double angleB = -sun.age * 0.075;
        for (int i = 0; i < RING_MOTES; i++) {
            double a = angleA + i * Math.PI / (RING_MOTES / 2.0);
            place(level, player, sun.ringA, i, Items.GOLD_NUGGET,
                    cx + Math.cos(a) * HALO_RADIUS, cy, cz + Math.sin(a) * HALO_RADIUS);
            double b = angleB + i * Math.PI / (RING_MOTES / 2.0) + Math.PI / RING_MOTES;
            place(level, player, sun.ringB, i, Items.CHERRY_LEAVES,
                    cx + Math.cos(b) * HALO_RADIUS, cy + 0.35 + Math.sin(b) * 0.45,
                    cz + Math.sin(b) * HALO_RADIUS);
        }
        Display.ItemDisplay disc = ensure(level, sun.disc, player, Items.SUNFLOWER, 1.9f);
        sun.disc = disc;
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        disc.snapTo(cx - fx * 1.6, player.getY() + 1.9, cz - fz * 1.6);
    }

    private static void place(ServerLevel level, ServerPlayer player,
            List<Display.ItemDisplay> ring, int i, net.minecraft.world.item.Item item,
            double x, double y, double z) {
        Display.ItemDisplay display = ring.get(i);
        if (display == null || !display.isAlive()) {
            display = newDisplay(level, new ItemStack(item), 0.3f);
            display.addTag(TAG);
            display.addTag(OWNER_TAG + player.getUUID());
            level.addFreshEntity(display);
            ring.set(i, display);
        }
        display.snapTo(x, y, z);
    }

    private static Display.ItemDisplay ensure(ServerLevel level, Display.ItemDisplay display,
            ServerPlayer player, net.minecraft.world.item.Item item, float scale) {
        if (display != null && display.isAlive()) {
            return display;
        }
        Display.ItemDisplay spawned = newDisplay(level, new ItemStack(item), scale);
        spawned.addTag(TAG);
        spawned.addTag(OWNER_TAG + player.getUUID());
        level.addFreshEntity(spawned);
        return spawned;
    }

    /** Rate-limited particles and the sustained chord. The chord layers a low
     *  bell with two amethyst chimes every CHORD_INTERVAL ticks; the drifting
     *  cherry/gold motes fill the sixteen-block sphere a few at a time. */
    private static void emit(ServerPlayer player, ServerLevel level, Sun sun) {
        if (sun.age % CHORD_INTERVAL == 0) {
            chord(player, level);
        }
        if (sun.age % MOTE_INTERVAL != 0 || Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        var rng = player.getRandom();
        for (int i = 0; i < MOTES_PER_BURST; i++) {
            level.sendParticles(rng.nextBoolean() ? ParticleTypes.CHERRY_LEAVES : GOLD_DUST,
                    player.getX() + (rng.nextDouble() - 0.5) * MOTE_RADIUS,
                    player.getY() + rng.nextDouble() * 4.0 - 1.0,
                    player.getZ() + (rng.nextDouble() - 0.5) * MOTE_RADIUS,
                    1, 0, 0.01, 0, 0);
        }
    }

    private static void chord(ServerPlayer player, ServerLevel level) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        var pos = player.blockPosition();
        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.45f, 0.55f);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35f, 0.85f);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.2f, 1.2f);
    }

    private static void end(UUID player) {
        Sun sun = ACTIVE.remove(player);
        if (sun != null) {
            end(sun);
        }
    }

    private static void end(Sun sun) {
        for (Display.ItemDisplay display : sun.ringA) {
            if (display != null) {
                display.discard();
            }
        }
        for (Display.ItemDisplay display : sun.ringB) {
            if (display != null) {
                display.discard();
            }
        }
        if (sun.disc != null) {
            sun.disc.discard();
        }
        sun.ringA.clear();
        sun.ringB.clear();
        sun.disc = null;
    }

    /** Promptly removes the live cosmetics when their persisted siddhi
     *  switch is turned off. The sun window, cooldown and lent passives are
     *  unaffected. */
    static void clearForSwitch(ServerPlayer player) {
        end(player.getUUID());
    }

    /** Test hook: discard every cosmetic entity and wipe all tracked state. */
    static void resetForTests() {
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            end(id);
        }
    }

    /** Live halo display count for one keeper — 24 motes plus the sun disc;
     *  package-visible for tests. */
    static int displayCount(UUID player) {
        Sun sun = ACTIVE.get(player);
        if (sun == null) {
            return 0;
        }
        int count = sun.disc != null && sun.disc.isAlive() ? 1 : 0;
        for (Display.ItemDisplay display : sun.ringA) {
            if (display != null && display.isAlive()) {
                count++;
            }
        }
        for (Display.ItemDisplay display : sun.ringB) {
            if (display != null && display.isAlive()) {
                count++;
            }
        }
        return count;
    }

    /** The sun's age in poll ticks, or -1 with no active presentation. */
    static int age(UUID player) {
        Sun sun = ACTIVE.get(player);
        return sun == null ? -1 : sun.age;
    }
}
