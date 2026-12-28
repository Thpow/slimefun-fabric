package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic layer for the rank-9 Still Path bloom (design 9.1): a lotus opens
 * under the keeper's feet at every stop — scaling in, holding briefly and
 * gone after about two seconds — while walking leaves a thin trail of pink
 * petals.
 *
 * <p>The lotus is a small cluster of vanilla item displays: a pink-petal
 * centre blossom ringed by four cherry-leaf petals, approximating a lotus
 * without resource-pack art. Vanilla item displays cannot fade their alpha,
 * so the disappearance is a scale-out shrink over the last half-second
 * followed by discard rather than a true transparency fade — the honest
 * deviation, documented in the pack description.
 *
 * <p>Rank rule: this is a passive cosmetic, so it follows the same
 * {@link StillSiddhi#effectiveRank} gate as the other rank 1-9 passives
 * (calm auras, Bloom, water walking) — a Quiet Sun lends it to a guest.
 * Active abilities like cloud-step keep reading the actual rank; this never
 * does, because nothing here changes what the keeper can do.
 *
 * <p>Lifecycle is derived from {@link #poll}, which runs inside StillPath's
 * END_SERVER_TICK beside {@code StillCloudStep.poll}: movement is detected
 * from per-tick position deltas, a moving-to-still transition spawns the
 * lotus, and its two-second life is aged in poll ticks — never a parallel
 * timer. At most one lotus exists per keeper; resuming motion discards it,
 * and the next stop replaces it. Displays override {@code shouldBeSaved()}
 * to false, and logout, dimension change, death and rank loss all discard
 * them. {@link #resetForTests} wipes the state for the GameTest suite.
 */
final class StillLotus {

    private StillLotus() {}

    static final String TAG = "sf_still_lotus";
    static final String OWNER_TAG = "sf_still_lotus_owner;";
    /** about two seconds, per the design */
    private static final int LIFETIME_TICKS = 40;
    /** the scale-out shrink occupies the last half second */
    private static final int FADE_TICKS = 10;
    /** scale-in duration in client interpolation ticks */
    private static final int GROW_TICKS = 12;
    /** one petal puff every quarter second while walking */
    private static final int PETAL_INTERVAL = 5;
    /** per-tick displacement below this reads as standing still */
    private static final double STILL_EPSILON_SQR = 1.0E-4;

    /** One display of the lotus cluster with its full-open scale. */
    private record Part(Display.ItemDisplay display, float openScale) {}

    private static final class Lotus {
        final List<Part> parts = new ArrayList<>();
        int age;
        boolean fading;
    }

    private static final class Tracker {
        String dim;
        double x;
        double y;
        double z;
        /** true when the previous poll saw the keeper in motion — the
         *  moving-to-still transition is what opens a lotus */
        boolean wasMoving;
        Lotus lotus;
        int movingTicks;
        int trailBursts;
    }

    private static final Map<UUID, Tracker> TRACKERS = new HashMap<>();

    /** Per-tick pass, wired from StillPath's END_SERVER_TICK next to
     *  StillCloudStep.poll — the same per-player Still tick, not a parallel
     *  timer. */
    static void poll(MinecraftServer server) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
        }
        // logout cleanup: the client view dies with the connection; the
        // cosmetic displays are real server entities and must be discarded
        TRACKERS.keySet().removeIf(id -> {
            if (online.contains(id)) {
                return false;
            }
            Tracker gone = TRACKERS.get(id);
            if (gone != null) {
                endLotus(gone);
            }
            return true;
        });
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickPlayer(player, storage);
        }
    }

    private static void tickPlayer(ServerPlayer player, SlimefunStorage storage) {
        UUID id = player.getUUID();
        if (!player.isAlive()) {
            // death: drop the tracker entirely so the respawn starts clean
            Tracker dead = TRACKERS.remove(id);
            if (dead != null) {
                endLotus(dead);
            }
            return;
        }
        int rank = StillSiddhi.effectiveRank(player, storage);
        Tracker tracker = TRACKERS.get(id);
        if (rank < 9) {
            if (tracker != null) {
                endLotus(tracker);
                TRACKERS.remove(id);
            }
            return;
        }
        // Hidden presentation still tracks the moving/still rhythm underneath:
        // the switch is cosmetic, and re-showing it must not make the keeper
        // walk a throwaway baseline step before Bloom can flower again.
        boolean shown = StillVisuals.on(storage, id, StillVisuals.Visual.LOTUS);
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        if (tracker == null) {
            // first sighting only records the baseline: standing still is not
            // a "stop", so no lotus blooms until the keeper has moved first
            tracker = new Tracker();
            tracker.dim = dim;
            tracker.x = player.getX();
            tracker.y = player.getY();
            tracker.z = player.getZ();
            TRACKERS.put(id, tracker);
            return;
        }
        if (!dim.equals(tracker.dim)) {
            // dimension change: the lotus entity lives in the old level;
            // discard it and re-baseline so no stale position comparison
            // across dimensions can fake a stop
            endLotus(tracker);
            tracker.dim = dim;
            tracker.wasMoving = false;
            tracker.x = player.getX();
            tracker.y = player.getY();
            tracker.z = player.getZ();
            return;
        }
        double dx = player.getX() - tracker.x;
        double dy = player.getY() - tracker.y;
        double dz = player.getZ() - tracker.z;
        boolean moved = dx * dx + dy * dy + dz * dz > STILL_EPSILON_SQR;
        if (moved) {
            tracker.wasMoving = true;
            // walking away dismisses the bloom under the feet — the next
            // stop opens a fresh one, so duplicates can never accumulate
            endLotus(tracker);
            if (shown) {
                emitPetal(level, player, tracker);
            }
        } else {
            // the moving-to-still transition is the stop that opens the lotus;
            // a keeper who was never seen moving gets none
            if (tracker.wasMoving && shown) {
                spawnLotus(player, level, tracker);
            } else if (!shown) {
                endLotus(tracker);
            }
            tracker.wasMoving = false;
        }
        tracker.x = player.getX();
        tracker.y = player.getY();
        tracker.z = player.getZ();
        tickLotus(tracker);
    }

    /** One bounded petal puff every PETAL_INTERVAL moving ticks. The burst
     *  counter is the test-visible trail signal: it counts the puffs that
     *  were decided, so tests observe the trail even though production
     *  suppresses particle packets under {@code slimefun.gametest}. */
    private static void emitPetal(ServerLevel level, ServerPlayer player, Tracker tracker) {
        if (++tracker.movingTicks % PETAL_INTERVAL != 0) {
            return;
        }
        tracker.trailBursts++;
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        var rng = player.getRandom();
        level.sendParticles(ParticleTypes.CHERRY_LEAVES,
                player.getX() + (rng.nextDouble() - 0.5) * 0.5,
                player.getY() + 0.15 + rng.nextDouble() * 0.3,
                player.getZ() + (rng.nextDouble() - 0.5) * 0.5,
                1, 0.05, 0.02, 0.05, 0.01);
    }

    /** The stop: one lotus cluster under the feet, tagged to its keeper. */
    private static void spawnLotus(ServerPlayer player, ServerLevel level, Tracker tracker) {
        endLotus(tracker);
        Lotus lotus = new Lotus();
        double x = player.getX();
        double y = player.getY() + 0.06;
        double z = player.getZ();
        for (int i = 0; i < 5; i++) {
            Display.ItemDisplay display = newDisplay(level, x, y, z, i);
            display.addTag(TAG);
            display.addTag(OWNER_TAG + player.getUUID());
            level.addFreshEntity(display);
            lotus.parts.add(new Part(display, openScale(i)));
        }
        // client-side scale-in: spawn near-invisible, then interpolate open
        for (Part part : lotus.parts) {
            part.display().setTransformationInterpolationDelay(0);
            part.display().setTransformationInterpolationDuration(GROW_TICKS);
            part.display().setTransformation(transformation(part.openScale()));
        }
        tracker.lotus = lotus;
    }

    /** Ages the lotus in poll ticks: hold, then scale out over the last
     *  FADE_TICKS and discard at the two-second mark. */
    private static void tickLotus(Tracker tracker) {
        Lotus lotus = tracker.lotus;
        if (lotus == null) {
            return;
        }
        lotus.age++;
        if (!lotus.fading && lotus.age >= LIFETIME_TICKS - FADE_TICKS) {
            lotus.fading = true;
            for (Part part : lotus.parts) {
                if (part.display().isAlive()) {
                    part.display().setTransformationInterpolationDelay(0);
                    part.display().setTransformationInterpolationDuration(FADE_TICKS);
                    part.display().setTransformation(transformation(0.02f));
                }
            }
        }
        if (lotus.age >= LIFETIME_TICKS) {
            endLotus(tracker);
        }
    }

    private static void endLotus(Tracker tracker) {
        Lotus lotus = tracker.lotus;
        tracker.lotus = null;
        if (lotus == null) {
            return;
        }
        for (Part part : lotus.parts) {
            part.display().discard();
        }
        lotus.parts.clear();
    }

    /** part 0 is the centre blossom; parts 1-4 are the ring petals */
    private static float openScale(int index) {
        return index == 0 ? 0.62f : 0.34f;
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newDisplay(ServerLevel level,
            double x, double y, double z, int index) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(index == 0 ? Items.PINK_PETALS : Items.CHERRY_LEAVES));
        double angle = index == 0 ? 0.0 : (index - 1) * Math.PI / 2.0 + Math.PI / 4.0;
        double radius = index == 0 ? 0.0 : 0.17;
        display.snapTo(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
        display.setYRot((float) Math.toDegrees(angle));
        display.setNoGravity(true);
        // A lotus lies on the ground rather than billboarding into the camera;
        // the same flat rotation cultivation uses for cross-crop sticks keeps
        // the pink-petal centre horizontal under the keeper's feet.
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.5f);
        display.setTransformation(transformation(0.02f));
        return display;
    }

    private static Transformation transformation(float scale) {
        Quaternionf flat = new Quaternionf().rotateX((float) Math.toRadians(90));
        return new Transformation(new Vector3f(0.0f, 0.0f, 0.0f), flat,
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** Switch-off teardown: discard the keeper's live bloom immediately; the
     *  hidden gate removes the tracker on the next poll. */
    static void clearForSwitch(ServerPlayer player) {
        Tracker tracker = TRACKERS.get(player.getUUID());
        if (tracker != null) {
            endLotus(tracker);
        }
    }

    /** Test hook: discard every cosmetic entity and wipe tracking state. */
    static void resetForTests() {
        for (Tracker tracker : TRACKERS.values()) {
            endLotus(tracker);
        }
        TRACKERS.clear();
    }

    /** test-visible live lotus parts for one keeper, never another player's */
    static List<Display.ItemDisplay> lotusForTest(UUID player) {
        Tracker tracker = TRACKERS.get(player);
        List<Display.ItemDisplay> out = new ArrayList<>();
        if (tracker == null || tracker.lotus == null) {
            return out;
        }
        for (Part part : tracker.lotus.parts) {
            if (part.display().isAlive()) {
                out.add(part.display());
            }
        }
        return out;
    }

    /** test-visible live lotus part count for one keeper */
    static int lotusCount(UUID player) {
        return lotusForTest(player).size();
    }

    /** test-visible count of walking-petal puffs decided for one keeper */
    static int trailBursts(UUID player) {
        Tracker tracker = TRACKERS.get(player);
        return tracker == null ? 0 : tracker.trailBursts;
    }
}
