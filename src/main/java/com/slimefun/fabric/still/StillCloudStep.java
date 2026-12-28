package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Rank 7 — cloud-step: true air-walking for a vanilla client (design 9.1).
 *
 * <p>After leaving a ledge, a rank-7+ keeper walks on air for up to six
 * seconds. The vanilla client runs its own movement physics locally, so a
 * foothold can be given to it honestly: barrier blocks that exist only in
 * packets sent to that one player. Barriers are invisible to a survival
 * client and fully solid to its local collision, so the keeper simply stands
 * and walks where nothing real exists. No client mod, no server-side flight,
 * no physics invention.
 *
 * <p>Safety invariants, all enforced here:
 * <ul>
 *   <li>the world is never written — ghosts are per-player packets only, and
 *       a ghost is only ever painted where the real block is air, so nothing
 *       real is ever hidden;
 *   <li>every ghost is restored to its real state when it is no longer
 *       needed, on cancel, on timeout or on landing; logout and dimension
 *       change reset the client view themselves, so their bookkeeping is
 *       dropped without sending stale cross-dimensional corrections. Active
 *       ghosts are re-sent every half second so a chunk resend cannot strand
 *       the illusion;
 *   <li>the plane is fixed at the height where the keeper left the ground —
 *       it can never rise, so repeated jumping cannot staircase upward;
 *   <li>the window is hard-capped at six seconds, landing on real ground
 *       ends it, a double-sneak within one second ends it early, and there is
 *       no benefit while flying, gliding, swimming or outside survival-like
 *       play;
 *   <li>this is an active ability: it reads the keeper's actual rank through
 *       {@link StillPath#rank}, never the aura-borrowed effective rank.
 * </ul>
 *
 * <p>Server-authoritative movement is unaffected: the server continues to
 * integrate real gravity in its own bookkeeping and the client reports
 * standing on what it honestly believes is solid ground, so nothing here
 * resembles fly-hack flight.
 */
public final class StillCloudStep {

    private StillCloudStep() {}

    /** hard cap: six seconds of air-walking after leaving the ground */
    static final int MAX_TICKS = 120;
    /** double-sneak cancel window, matching the unbind press timing */
    static final long DOUBLE_SNEAK_MS = 1000;
    /** active ghosts are repainted this often to survive chunk resends */
    private static final int RESEND_INTERVAL = 10;

    private static final class Session {
        final String dim;
        final int planeY;
        int ticksLeft = MAX_TICKS;
        int sinceSend = 0;
        final Set<BlockPos> ghosts = new HashSet<>();

        Session(String dim, int planeY) {
            this.dim = dim;
            this.planeY = planeY;
        }
    }

    private static final Map<UUID, Session> sessions = new HashMap<>();
    private static final Map<UUID, String> lastEndReason = new HashMap<>();
    private static final Map<UUID, Boolean> wasSupported = new HashMap<>();
    private static final Map<UUID, Double> lastSupportY = new HashMap<>();
    private static final Map<UUID, Boolean> wasSneaking = new HashMap<>();
    private static final Map<UUID, long[]> sneakPresses = new HashMap<>();

    /** true while a cloud-step session is active for the player — consulted by
     *  StillPresence so the same double-sneak cannot both end the step and slip
     *  a rank-12 keeper into the unbind light form. */
    public static boolean isActive(UUID player) {
        return sessions.containsKey(player);
    }

    /** test-visible count of live ghost positions for the player */
    public static int ghostCount(UUID player) {
        Session s = sessions.get(player);
        return s == null ? 0 : s.ghosts.size();
    }

    /** test-visible copy of the live ghost positions */
    public static Set<BlockPos> ghostPositions(UUID player) {
        Session s = sessions.get(player);
        return s == null ? Set.of() : new HashSet<>(s.ghosts);
    }

    /** test-visible remaining ticks, -1 when no session is active */
    public static int ticksLeft(UUID player) {
        Session s = sessions.get(player);
        return s == null ? -1 : s.ticksLeft;
    }

    /** Per-tick state machine, wired from StillPath's END_SERVER_TICK next to
     *  StillPresence.pollSneakEdges. Movement timing is tick-local, so this
     *  cannot live in the once-per-second presence pass. */
    public static void poll(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
        }
        // logout cleanup: the client state vanishes with the connection, so
        // only the server-side bookkeeping needs dropping. The cosmetic pair
        // is still a real server entity pair and must be discarded explicitly.
        sessions.keySet().removeIf(id -> {
            boolean offline = !online.contains(id);
            if (offline) {
                StillCloudVisuals.end(id);
            }
            return offline;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickPlayer(player, storage);
        }
    }

    private static void tickPlayer(ServerPlayer player, SlimefunStorage storage) {
        UUID id = player.getUUID();
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Session session = sessions.get(id);
        if (session == null && !eligible(player, storage)) {
            // Most players can never cloud-step. Do not pay eighteen collision
            // lookups per player per tick just to maintain a baseline that only
            // rank-7 keepers can use; the first eligible tick establishes it.
            tickSneakCancel(player);
            return;
        }
        boolean supported = hasRealSupport(player, level, null);
        if (supported) {
            lastSupportY.put(id, player.getY());
        }
        if (session == null) {
            boolean was = wasSupported.getOrDefault(id, false);
            // the plane can never exceed the height the keeper stepped off at:
            // rising past it — a jump — is never the start of a cloud-step
            boolean atOrBelowDeparture = player.getY()
                    <= lastSupportY.getOrDefault(id, Double.NEGATIVE_INFINITY) + 0.08;
            if (was && !supported && atOrBelowDeparture && eligible(player, storage)) {
                int feetY = player.blockPosition().getY();
                BlockPos belowFeet = new BlockPos(player.blockPosition().getX(),
                        feetY - 1, player.blockPosition().getZ());
                // stepping off a ledge leaves air directly below; jumping from
                // flat ground does not, and never starts a session
                if (level.getBlockState(belowFeet).isAir()) {
                    Session fresh = new Session(
                            level.dimension().identifier().toString(), feetY - 1);
                    sessions.put(id, fresh);
                    StillCloudVisuals.begin(player, level);
                    if (!Boolean.getBoolean("slimefun.gametest")) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§8A cloud gathers beneath your step."), true);
                    }
                }
            }
            wasSupported.put(id, supported);
        } else {
            tickSession(player, level, session);
            wasSupported.put(id, supported);
        }
        tickSneakCancel(player);
    }

    /** an active session must end on any of the honest exits: timeout, real
     *  ground, water, flight, gliding, falling below the fixed plane or a
     *  dimension change. Whatever remains afterwards is repainted. */
    private static void tickSession(ServerPlayer player, ServerLevel level, Session session) {
        UUID id = player.getUUID();
        session.ticksLeft--;
        String dim = level.dimension().identifier().toString();
        boolean wrongDim = !dim.equals(session.dim);
        boolean timedOut = session.ticksLeft <= 0;
        boolean landed = hasRealSupport(player, level, session.ghosts);
        boolean inWater = player.isInWater();
        boolean noLongerEligible = player.getAbilities().flying || player.isFallFlying()
                || isNonSurvivalLike(player);
        boolean fellBelow = player.blockPosition().getY() < session.planeY;
        if (wrongDim || timedOut || landed || inWater || noLongerEligible || fellBelow) {
            lastEndReason.put(id, "wrongDim=" + wrongDim + " timedOut=" + timedOut
                    + " landed=" + landed + " inWater=" + inWater
                    + " noLongerEligible=" + noLongerEligible + " fellBelow=" + fellBelow);
            end(player, level, session, timedOut, !wrongDim);
            return;
        }
        maintain(player, level, session);
    }

    private static void maintain(ServerPlayer player, ServerLevel level, Session session) {
        Set<BlockPos> wanted = wantedPositions(player, level, session.planeY);
        // restore ghosts the keeper has walked away from
        List<BlockPos> stale = new ArrayList<>();
        for (BlockPos ghost : session.ghosts) {
            if (!wanted.contains(ghost)) {
                stale.add(ghost);
            }
        }
        for (BlockPos pos : stale) {
            restore(player, level, pos);
            session.ghosts.remove(pos);
        }
        session.sinceSend++;
        boolean resend = session.sinceSend >= RESEND_INTERVAL;
        if (resend) {
            session.sinceSend = 0;
        }
        for (BlockPos pos : wanted) {
            if (session.ghosts.add(pos) || resend) {
                player.connection.send(new ClientboundBlockUpdatePacket(
                        pos, Blocks.BARRIER.defaultBlockState()));
            }
        }
        StillCloudVisuals.tick(player, level, MAX_TICKS - session.ticksLeft);
    }

    /** the foothold set: the plane row under the keeper's current position and
     *  under the position one step of momentum ahead, so a fast stride never
     *  outruns the paint. Only positions whose real block is air can ever
     *  become ghosts — even non-colliding vegetation must never be hidden. */
    private static Set<BlockPos> wantedPositions(ServerPlayer player, ServerLevel level, int planeY) {
        Set<BlockPos> out = new HashSet<>();
        var v = player.getDeltaMovement();
        addRing(out, level, planeY, player.getX(), player.getZ());
        addRing(out, level, planeY, player.getX() + v.x * 2, player.getZ() + v.z * 2);
        return out;
    }

    private static void addRing(Set<BlockPos> out, ServerLevel level, int planeY,
            double x, double z) {
        int cx = net.minecraft.util.Mth.floor(x);
        int cz = net.minecraft.util.Mth.floor(z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos pos = new BlockPos(cx + dx, planeY, cz + dz);
                if (level.getBlockState(pos).isAir()) {
                    out.add(pos);
                }
            }
        }
    }

    /** end the session and, while still in the session's dimension, restore
     *  every ghost to the real block state. A dimension change resets the
     *  client's loaded world; resending old coordinates there would corrupt
     *  the new dimension's view, so those ghosts are only forgotten server-side. */
    private static void end(ServerPlayer player, ServerLevel level, Session session,
            boolean timedOut, boolean restoreGhosts) {
        if (restoreGhosts) {
            for (BlockPos pos : new ArrayList<>(session.ghosts)) {
                restore(player, level, pos);
            }
        }
        session.ghosts.clear();
        sessions.remove(player.getUUID());
        StillCloudVisuals.end(player.getUUID());
        if (timedOut && !Boolean.getBoolean("slimefun.gametest")) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The cloud thins and is gone."), true);
        }
    }

    private static void restore(ServerPlayer player, ServerLevel level, BlockPos pos) {
        // the (level, pos) constructor resends the world's real state — never
        // a write, only a correction of the one client's view
        player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
    }

    /** double-sneak within one second ends the step early. Only tracked while
     *  a session is live, so ordinary sneaking is never consumed. */
    private static void tickSneakCancel(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean sneaking = player.isShiftKeyDown();
        boolean was = wasSneaking.getOrDefault(id, false);
        if (sneaking && !was && sessions.containsKey(id)) {
            long now = System.currentTimeMillis();
            long[] presses = sneakPresses.computeIfAbsent(id, k -> new long[2]);
            presses[0] = presses[1];
            presses[1] = now;
            if (presses[0] != 0 && presses[1] - presses[0] < DOUBLE_SNEAK_MS) {
                Session session = sessions.get(id);
                if (session != null && player.level() instanceof ServerLevel level) {
                    end(player, level, session, false, true);
                    if (!Boolean.getBoolean("slimefun.gametest")) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§8You step down off the cloud."), true);
                    }
                }
                presses[0] = 0;
                presses[1] = 0;
            }
        }
        wasSneaking.put(id, sneaking);
    }

    /** the real world only: true when any block beneath the keeper's footprint
     *  has collision, ignoring the keeper's own ghost positions. The scan uses
     *  the four corners of the body slightly shrunk inside itself, so it stops
     *  reporting support within a tick or two of a real step-off instead of a
     *  full block later. It never reads the client-reported ground flag, so
     *  ghost-standing can never masquerade as a landing and the scan stays
     *  honest under test. */
    private static boolean hasRealSupport(ServerPlayer player, ServerLevel level,
            Set<BlockPos> ignore) {
        // two rows: the one below the feet and the feet row itself, so partial
        // blocks the feet rest inside (slabs, paths, farmland) still count
        int feetRow = net.minecraft.util.Mth.floor(player.getY());
        double hw = 0.29;
        double x = player.getX();
        double z = player.getZ();
        for (int scanRow = feetRow - 1; scanRow <= feetRow; scanRow++) {
            for (double sx : new double[]{x - hw, x + hw, x}) {
                for (double sz : new double[]{z - hw, z + hw, z}) {
                    BlockPos pos = new BlockPos(net.minecraft.util.Mth.floor(sx), scanRow,
                            net.minecraft.util.Mth.floor(sz));
                    if (ignore != null && ignore.contains(pos)) {
                        continue;
                    }
                    if (!collisionEmpty(level, pos)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean collisionEmpty(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** active-ability rank gate: the keeper's actual rank, never the
     *  aura-borrowed effective rank, and only outside creative/spectator play. */
    private static boolean eligible(ServerPlayer player, SlimefunStorage storage) {
        if (isNonSurvivalLike(player) || player.getAbilities().flying || player.isFallFlying()
                || player.isInWater()) {
            return false;
        }
        return StillPath.rank(storage, player.getUUID()) >= 7;
    }

    private static boolean isNonSurvivalLike(ServerPlayer player) {
        GameType mode = player.gameMode();
        return mode == GameType.CREATIVE || mode == GameType.SPECTATOR;
    }

    /** player-quit hook for symmetry with StillPresence.drop — the poll loop
     *  already reaps offline sessions, this only clears the edge trackers. */
    public static void drop(UUID player) {
        sessions.remove(player);
        StillCloudVisuals.end(player);
        lastEndReason.remove(player);
        wasSupported.remove(player);
        lastSupportY.remove(player);
        wasSneaking.remove(player);
        sneakPresses.remove(player);
    }

    /** test-visible diagnostic snapshot of the activation inputs */
    public static String debugState(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!(player.level() instanceof ServerLevel level)) {
            return "no-server-level";
        }
        BlockPos below = player.blockPosition().below();
        return "endReason=" + lastEndReason.getOrDefault(id, "none")
                + " pos=" + player.position() + " supported=" + hasRealSupport(player, level, null)
                + " wasSupported=" + wasSupported.getOrDefault(id, false)
                + " lastSupportY=" + lastSupportY.getOrDefault(id, -999.0)
                + " belowFeet=" + below + "=" + level.getBlockState(below).getBlock()
                + " belowEmpty=" + collisionEmpty(level, below)
                + " active=" + sessions.containsKey(id);
    }

    /** test hook: wipe all state so tests are independent of poll history. */
    public static void resetForTests() {
        StillCloudVisuals.resetForTests();
        sessions.clear();
        lastEndReason.clear();
        wasSupported.clear();
        lastSupportY.clear();
        wasSneaking.clear();
        sneakPresses.clear();
    }
}
