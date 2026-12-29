package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
 * Low-rank practice feedback visuals (design: the rank-1 and rank-2 cosmetic
 * unlocks). Purely cosmetic — no block writes, no items, no gameplay state:
 *
 * <p>Rank 1 — faint END_ROD motes at the feet while sitting. Emitted from the
 *  live breath session's own tick, so they can only ever appear during a real
 *  sitting: crouching outside a session produces none, and they stop the tick
 *  the session ends or breaks. One mote per second, single particle, faint.
 *
 * <p>Rank 2 — raked lines glow briefly behind the rake. A vanilla client
 *  cannot brighten a block, so the honest approximation is a set of small,
 *  non-persistent item displays carrying a vanilla end rod, laid flat over
 *  the correctly raked court cell at the same stroke offsets the target
 *  motes sketch. The strokes live about a second and a half, then discard;
 *  the design's per-block brightness change is impossible server-side and
 *  this deviation is documented in the pack description.
 *
 * <p>Rank rule: these are the keeper's own earned-rank feedback, so they read
 * the actual rank ({@link StillPath#rank}) like the rank-1 Listen effect —
 * not the Quiet-Sun-shared {@link StillSiddhi#effectiveRank} that governs the
 * passive auras. Nothing here changes what the keeper can do, so borrowing
 * the glow would only be misleading devotion.
 *
 * <p>Glow displays override {@code shouldBeSaved()} to false and are aged
 * inside {@link #poll}, which StillPath's END_SERVER_TICK drives, so logout,
 * dimension change and restarts can never leave cosmetic clutter.
 * The persisted siddhi visual switches gate these cosmetics only; sessions,
 * raking progress and payouts are never switched.
 */
final class StillPracticeFx {

    private StillPracticeFx() {}

    static final String TAG = "sf_still_rake_glow";
    static final String OWNER_TAG = "sf_still_rake_glow_owner;";

    /** one foot mote per second while sitting — sparse on purpose */
    private static final int MOTE_INTERVAL = 20;
    /** a raked stroke holds its glow for about a second and a half */
    private static final int GLOW_TICKS = 30;
    /** live glow strokes a single keeper may hold at once */
    private static final int MAX_GLOWS_PER_PLAYER = 24;

    /** One glow stroke: the display entity plus its age in poll ticks. */
    private static final class Glow {
        final UUID owner;
        final BlockPos cell;
        final Display.ItemDisplay display;
        int age;

        Glow(UUID owner, BlockPos cell, Display.ItemDisplay display) {
            this.owner = owner;
            this.cell = cell;
            this.display = display;
        }
    }

    private static final List<Glow> GLOWS = new ArrayList<>();
    private static final Map<UUID, Integer> sitTicks = new HashMap<>();
    private static final Map<UUID, Integer> motePulses = new HashMap<>();
    private static int glowBursts;

    // ---------- rank 1: sitting foot motes ----------

    /** Called from the session tick for every live breath sitting. The
     *  session is the practice state: no session means no motes, whatever the
     *  player does with the sneak key. */
    static void sitMotes(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!StillVisuals.on(player, StillVisuals.Visual.SITTING_MOTES)) {
            return;
        }
        int tick = sitTicks.merge(id, 1, Integer::sum);
        if (tick % MOTE_INTERVAL != 0) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        var storage = SlimefunStorage.get(level.getServer());
        if (StillPath.rank(storage, id) < 1) {
            return;
        }
        motePulses.merge(id, 1, Integer::sum);
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        var rng = player.getRandom();
        level.sendParticles(ParticleTypes.END_ROD,
                player.getX() + (rng.nextDouble() - 0.5) * 0.5,
                player.getY() + 0.08,
                player.getZ() + (rng.nextDouble() - 0.5) * 0.5,
                1, 0, 0.01, 0, 0.004);
    }

    // ---------- rank 2: raked-line glow ----------

    /** A correct rake stroke on one court cell: small end-rod displays laid
     *  flat at the cell's motif stroke offsets, gone after {@link #GLOW_TICKS}.
     *  Called only from {@link StillRake#onRakeClick} on a landing click, so
     *  the glow follows the raked cell, never the player. */
    static void rakeGlow(ServerPlayer player, ServerLevel level, BlockPos pos, int pattern) {
        if (pattern <= 0 || !StillVisuals.on(player, StillVisuals.Visual.RAKE_GLOW)) {
            return;
        }
        var storage = SlimefunStorage.get(level.getServer());
        if (StillPath.rank(storage, player.getUUID()) < 2) {
            return;
        }
        double[][] offsets = StillRake.moteOffsets(pattern);
        while (liveGlows(player.getUUID()) + offsets.length > MAX_GLOWS_PER_PLAYER
                && dropOldestGlow(player.getUUID())) {
            // bounded: the oldest stroke of this keeper makes room
        }
        glowBursts++;
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.04;
        double cz = pos.getZ() + 0.5;
        for (double[] offset : offsets) {
            Display.ItemDisplay display = newStroke(level,
                    cx + offset[0], cy, cz + offset[1]);
            display.addTag(TAG);
            display.addTag(OWNER_TAG + player.getUUID());
            level.addFreshEntity(display);
            GLOWS.add(new Glow(player.getUUID(), pos.immutable(), display));
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(ParticleTypes.END_ROD, cx, cy + 0.05, cz,
                    3, 0.18, 0.02, 0.18, 0.004);
        }
    }

    private static int liveGlows(UUID owner) {
        int count = 0;
        for (Glow glow : GLOWS) {
            if (glow.owner.equals(owner) && glow.display.isAlive()) {
                count++;
            }
        }
        return count;
    }

    private static boolean dropOldestGlow(UUID owner) {
        for (int i = 0; i < GLOWS.size(); i++) {
            Glow glow = GLOWS.get(i);
            if (glow.owner.equals(owner)) {
                glow.display.discard();
                GLOWS.remove(i);
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newStroke(ServerLevel level, double x, double y, double z) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(Items.END_ROD));
        display.snapTo(x, y, z);
        display.setNoGravity(true);
        // a rake stroke lies in the sand like the lotus lies under the keeper
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.4f);
        Quaternionf flat = new Quaternionf().rotateX((float) Math.toRadians(90));
        display.setTransformation(new Transformation(new Vector3f(0, 0, 0), flat,
                new Vector3f(0.30f, 0.30f, 0.30f), new Quaternionf()));
        return display;
    }

    // ---------- tick pass and toggle hooks ----------

    /** Per-tick pass wired beside {@code StillLotus.poll} in StillPath's
     *  END_SERVER_TICK: ages the glow strokes out and reaps per-player mote
     *  state when its sitting or its player is gone. */
    static void poll(MinecraftServer server) {
        for (int i = GLOWS.size() - 1; i >= 0; i--) {
            Glow glow = GLOWS.get(i);
            glow.age++;
            if (glow.age >= GLOW_TICKS || !glow.display.isAlive()) {
                glow.display.discard();
                GLOWS.remove(i);
            }
        }
        sitTicks.keySet().removeIf(id -> {
            var session = StillPath.SESSIONS.get(id);
            return session == null || !"breath".equals(session.practiceId)
                    || server.getPlayerList().getPlayer(id) == null;
        });
        motePulses.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    /** Discards every live glow stroke without touching session, insight or
     *  counter state. */
    static void clear() {
        for (Glow glow : GLOWS) {
            glow.display.discard();
        }
        GLOWS.clear();
    }

    /** Promptly removes this keeper's live glow strokes when their persisted
     *  switch is turned off. Sitting motes are transient particles and need
     *  no teardown. */
    static void clearForSwitch(ServerPlayer player) {
        UUID id = player.getUUID();
        for (int i = GLOWS.size() - 1; i >= 0; i--) {
            Glow glow = GLOWS.get(i);
            if (glow.owner.equals(id)) {
                glow.display.discard();
                GLOWS.remove(i);
            }
        }
    }

    /** Test hook: drop every cosmetic and wipe all tracking state. */
    static void resetForTests() {
        clear();
        sitTicks.clear();
        motePulses.clear();
        glowBursts = 0;
    }

    /** test-visible count of foot-mote pulses decided for one keeper */
    static int moteCount(UUID player) {
        return motePulses.getOrDefault(player, 0);
    }

    /** test-visible count of glow-stroke sets spawned since reset */
    static int glowBurstCount() {
        return glowBursts;
    }

    /** test-visible live glow positions for one keeper, never another's */
    static List<BlockPos> glowPositions(UUID player) {
        List<BlockPos> out = new ArrayList<>();
        for (Glow glow : GLOWS) {
            if (glow.owner.equals(player) && glow.display.isAlive()) {
                out.add(glow.cell);
            }
        }
        return out;
    }
}
