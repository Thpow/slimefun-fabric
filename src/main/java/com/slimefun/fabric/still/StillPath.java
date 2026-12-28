package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.SlimefunStorage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;

/**
 * The Still Path core loop: owns the live practice sessions, the daily budget
 * payout path and the per-player boss bar. Nothing here accrues with time —
 * Insight is granted only when a practice completes.
 *
 * Wiring (reported to the integrator, per AGENTS.md rule 5): one line in
 * {@code SlimefunMod.onInitialize}: {@code new com.slimefun.fabric.still.StillPath().onInitialize();}
 */
public final class StillPath implements ModInitializer {

    /** Live sittings; a restart ends them with no payout, which is the safe direction. */
    public static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public static final class Session {
        public final UUID playerId;
        public final String practiceId;
        public final String dim;
        public final BlockPos seat;
        public final StillPractice.Breath breath;
        public final ServerBossEvent bar;
        public boolean lastSneak;
        public int idleTicks;
        public long seed;

        Session(UUID playerId, String practiceId, String dim, BlockPos seat,
                StillPractice.Breath breath, ServerBossEvent bar) {
            this.playerId = playerId;
            this.practiceId = practiceId;
            this.dim = dim;
            this.seat = seat;
            this.breath = breath;
            this.bar = bar;
        }
    }

    private static boolean initialized = false;

    @Override
    public void onInitialize() {
        ensureInitialized();
    }

    /** Idempotent registration — the gametest suite calls this directly because the
     *  mod entrypoint wiring is a one-line integrator edit. */
    public static synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        StillData.load();

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            if (SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id == null) {
                return InteractionResult.PASS;
            }
            if ("STILL_CUSHION".equals(id) && player instanceof ServerPlayer sp) {
                trySit(sp, hit.getBlockPos());
                return InteractionResult.SUCCESS;
            }
            // survey scroll on a sanctuary core runs the harmony survey
            var held = SlimefunItems.idOf(player.getItemInHand(hand));
            if ("STILL_SURVEY_SCROLL".equals(held) && player instanceof ServerPlayer sp2) {
                StillHarmony.surveyOnUse(sp2, hit.getBlockPos(), id);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String held = SlimefunItems.idOf(player.getItemInHand(hand));
            if ("STILL_SURVEY_SCROLL".equals(held) && player instanceof ServerPlayer sp) {
                StillMenu.open(sp);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickSessions(server);
            StillSiddhi.tickPassives(server);
        });
    }

    /** Server-local epoch day for budget rollover. */
    public static int dayOf(Level level) {
        return (int) (level.getOverworldClockTime() / 24000L);
    }

    /** Right-clicking a cushion begins a sitting. Returns true when a session started. */
    public static boolean trySit(ServerPlayer player, BlockPos cushion) {
        if (SESSIONS.containsKey(player.getUUID())) {
            player.sendSystemMessage(Component.literal("§7You are already practising."), true);
            return false;
        }
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("breath");
        if (def == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        storage.stillUpdate(player.getUUID(),
                still -> StillBudget.rollover(still, dayOf(player.level())));
        // staleness guard: a disturbed sanctuary drops to the harmony floor
        if (player.level() instanceof ServerLevel sl) {
            String key = StillSanctuary.keyOf(sl.dimension().identifier().toString(), cushion);
            StillHarmony.checkDisturbed(sl, cushion, key, storage);
        }
        long seed = player.level().getRandom().nextLong();
        Session[] box = new Session[1];
        ServerBossEvent bar = new ServerBossEvent(
                java.util.UUID.randomUUID(),
                Component.literal("Sitting"), BossEvent.BossBarColor.WHITE,
                BossEvent.BossBarOverlay.PROGRESS);
        bar.addPlayer(player);
        StillPractice.Breath breath = new StillPractice.Breath(seed, def.lengthTicks(),
                new StillPractice.Breath.Listener() {
                    @Override
                    public void onResponse(double millis, boolean correct) {
                        storage.stillUpdate(player.getUUID(),
                                still -> StillBudget.recordResponse(still, millis, correct));
                    }

                    @Override
                    public void onPhase(boolean swelling, int phaseTicks) {
                    }
                });
        Session session = new Session(player.getUUID(), "breath",
                player.level().dimension().identifier().toString(), cushion.immutable(), breath, bar);
        session.lastSneak = player.isShiftKeyDown();
        box[0] = session;
        SESSIONS.put(player.getUUID(), session);
        player.sendSystemMessage(Component.literal("§8The ring swells. Breathe with it."), true);
        return true;
    }

    /** One server tick of every active sitting. Public so GameTests can drive the
     *  real payout path without waiting real minutes. */
    public static void tickSessions(net.minecraft.server.MinecraftServer server) {
        Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Session> entry = it.next();
            Session session = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                session.bar.removeAllPlayers();
                it.remove();
                continue;
            }
            if (!player.level().dimension().identifier().toString().equals(session.dim)
                    || player.blockPosition().distSqr(session.seat) > 9) {
                endSession(player, session, it, "§8The sitting is broken.");
                continue;
            }
            boolean sneak = player.isShiftKeyDown();
            if (sneak != session.lastSneak) {
                session.idleTicks = 0;
                session.lastSneak = sneak;
            } else {
                session.idleTicks++;
            }
            if (session.idleTicks > 400) {
                endSession(player, session, it, "§8The mind wanders. The sitting ends.");
                continue;
            }
            session.breath.advance(sneak);
            session.bar.setProgress((float) session.breath.progress());
            double quality = session.breath.quality();
            session.bar.setColor(quality >= 0.6 ? BossEvent.BossBarColor.YELLOW
                    : BossEvent.BossBarColor.WHITE);
            if ((session.breath.tick() % 10) == 0 && player.level() instanceof ServerLevel sl) {
                ringFx(sl, session);
            }
            if (session.breath.finished()) {
                completeSession(player, session, it);
            }
        }
    }

    private static void ringFx(ServerLevel level, Session session) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        boolean swelling = session.breath.swelling();
        double radius = swelling ? 0.4 + 0.5 * session.breath.progress() : 0.9 - 0.5 * session.breath.progress();
        double cx = session.seat.getX() + 0.5;
        double cy = session.seat.getY() + 1.1;
        double cz = session.seat.getZ() + 0.5;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            level.sendParticles(ParticleTypes.END_ROD,
                    cx + Math.cos(angle) * radius, cy, cz + Math.sin(angle) * radius,
                    1, 0, 0.01, 0, 0);
        }
    }

    private static void endSession(ServerPlayer player, Session session,
            Iterator<Map.Entry<UUID, Session>> it, String message) {
        session.bar.removeAllPlayers();
        player.sendSystemMessage(Component.literal(message), true);
        it.remove();
    }

    /** Practice completion: the only place Insight is ever granted. */
    private static void completeSession(ServerPlayer player, Session session,
            Iterator<Map.Entry<UUID, Session>> it) {
        it.remove();
        session.bar.removeAllPlayers();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        StillData.PracticeDef def = StillData.practices.get(session.practiceId);
        if (def == null) {
            return;
        }
        final double baseQuality = session.breath.quality();
        storage.stillUpdate(player.getUUID(), still -> {
            StillBudget.rollover(still, dayOf(player.level()));
            double quality = baseQuality;
            if (StillBudget.grasping(still)) {
                quality *= 0.25;
                player.sendSystemMessage(Component.literal("§8The mind is grasping."), true);
            }
            double budgetFactor = StillBudget.budgetFactor(still);
            double noveltyFactor = StillBudget.noveltyFactor(still, session.practiceId);
            double multiplier = multiplier(player, still, storage);
            double gain = def.base() * quality * budgetFactor * noveltyFactor * multiplier;
            long rounded = (long) Math.floor(gain);
            if (rounded > 0) {
                still.putLong("insight", still.getLongOr("insight", 0) + rounded);
                still.putLong("insightTotal", still.getLongOr("insightTotal", 0) + rounded);
            }
            StillBudget.recordPractice(still, session.practiceId, def.base() * quality);
            player.sendSystemMessage(Component.literal("§7The sitting ends. §f" + rounded
                    + " Insight §7(quality " + (int) (quality * 100) + "%)"), true);
        });
    }

    /**
     * sanctuaryTier x harmony x clarity x vows x sangha. Without a consecrated seat
     * in range the multiplier is a flat 1.0 (documented interpretation for slice 1).
     */
    public static double multiplier(ServerPlayer player, net.minecraft.nbt.CompoundTag still,
            SlimefunStorage storage) {
        int rank = still.getIntOr("rank", 0);
        double clarity = 1.0 + StillData.clarityPerRank * rank;
        String seatKey = still.getStringOr("seat", "");
        if (seatKey.isEmpty()) {
            return clarity;
        }
        BlockPos core = StillSanctuary.parseKey(seatKey, player.level().dimension().identifier().toString());
        if (core == null) {
            return clarity;
        }
        var state = storage.machineStateOrNull(seatKey);
        if (state == null || !state.getBooleanOr("consecrated", false)) {
            return clarity;
        }
        int tier = state.getIntOr("tier", 1);
        int score = StillHarmony.effectiveHarmony(state);
        double harmony = 0.25 + 0.75 * score / 1000.0;
        // guests practise at half the host's harmony (owner decision 4)
        String owner = storage.blockOwner(
                player.level().dimension().identifier().toString(), core.getX(), core.getY(), core.getZ());
        if (!owner.isEmpty() && !owner.equals(player.getUUID().toString())) {
            harmony *= StillData.guestHarmony;
        }
        double sangha = 0;
        for (Map.Entry<UUID, Session> e : SESSIONS.entrySet()) {
            if (!e.getKey().equals(player.getUUID())) {
                ServerPlayer other = player.level().getServer().getPlayerList().getPlayer(e.getKey());
                if (other != null && other.blockPosition().distSqr(core) <= 48.0 * 48.0) {
                    sangha += StillData.sanghaPerPlayer;
                }
            }
        }
        sangha = Math.min(sangha, StillData.sanghaCap);
        if (player.blockPosition().distSqr(core) > 48.0 * 48.0) {
            return clarity; // practising away from the seat: no sanctuary multiplier
        }
        return StillData.tierMultiplier(tier) * harmony * clarity * (1.0 + sangha);
    }

    /** Insight balance helpers for menu and tests. */
    public static long insight(SlimefunStorage storage, UUID player) {
        return storage.still(player).getLongOr("insight", 0);
    }

    public static int rank(SlimefunStorage storage, UUID player) {
        return storage.still(player).getIntOr("rank", 0);
    }

    /**
     * Rank-up through the path menu: spends Insight and consumes the renunciation
     * offering set from the inventory (owner decision 3 — a chosen set of comparable
     * value). Returns null on success, or a player-facing reason.
     */
    public static String tryAscend(ServerPlayer player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var view = storage.still(player.getUUID());
        int current = view.getIntOr("rank", 0);
        StillData.RankDef next = StillData.rank(current + 1);
        if (next == null) {
            return "The path ends here for now.";
        }
        if (view.getLongOr("insight", 0) < next.cost()) {
            return "Not enough Insight — " + next.cost() + " needed.";
        }
        // seat requirement: a consecrated sanctuary of the required tier
        String seatKey = view.getStringOr("seat", "");
        var state = seatKey.isEmpty() ? null : storage.machineStateOrNull(seatKey);
        int seatTier = state != null && state.getBooleanOr("consecrated", false)
                ? state.getIntOr("tier", 0) : 0;
        if (seatTier < next.seat()) {
            return "This rank needs a consecrated tier " + next.seat() + " sanctuary.";
        }
        for (StillData.RenounceItem cost : next.renunciation()) {
            if (countInInventory(player, cost.sfId()) < cost.count()) {
                var def = SlimefunItems.get(cost.sfId());
                return "The offering is incomplete: " + cost.count() + "x "
                        + (def != null ? def.name().getString() : cost.sfId()) + ".";
            }
        }
        for (StillData.RenounceItem cost : next.renunciation()) {
            removeFromInventory(player, cost.sfId(), cost.count());
        }
        storage.stillUpdate(player.getUUID(), still -> {
            still.putLong("insight", still.getLongOr("insight", 0) - next.cost());
            still.putInt("rank", current + 1);
        });
        player.sendSystemMessage(Component.literal("§6The offering is gone. §fYou are now "
                + next.name() + "§6, rank " + next.rank() + "."));
        return null;
    }

    private static int countInInventory(ServerPlayer player, String sfId) {
        int count = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (sfId.equals(SlimefunItems.idOf(stack))) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void removeFromInventory(ServerPlayer player, String sfId, int count) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
            var stack = inv.getItem(i);
            if (sfId.equals(SlimefunItems.idOf(stack))) {
                int take = Math.min(stack.getCount(), count);
                stack.shrink(take);
                count -= take;
                inv.setItem(i, stack);
            }
        }
    }

}
