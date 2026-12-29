package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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
 * <p>Practice starters are contextual (design 4.3): the cushion starts
 * {@code breath}, a stone lantern starts {@code walk}, raking a sand court
 * block with {@code STILL_RAKE} starts {@code rake}, the tea table starts
 * {@code tea}. While a session is live, related clicks route into it.
 *
 * Wiring (reported to the integrator, per AGENTS.md rule 5): one line in
 * {@code SlimefunMod.onInitialize}: {@code new com.slimefun.fabric.still.StillPath().onInitialize();}
 */
public final class StillPath implements ModInitializer {
    /** early use-block phase, ordered before the fabric default phase */
    public static final net.minecraft.resources.Identifier STILL_PHASE =
            net.minecraft.resources.Identifier.parse("slimefun:still_use_block");

    /** Live sessions; a restart ends them with no payout, which is the safe direction. */
    public static final Map<UUID, Session> SESSIONS = new HashMap<>();

    /** A practice in progress: world-aware tick logic with its own prompt state. */
    public interface Practice {
        boolean finished();
        double progress();
        double quality();
        void tick(ServerPlayer player, Session session);
        String title();
        /** flat extra base units (offer: the destroyed offering's value) */
        default double bonusBase() {
            return 0;
        }
        /** true when 20 s without any input change ends the session unpaid —
         *  only the breath sitting uses this: doing nothing there matches the
         *  exhale half of every cycle, so the no-input timeout is its anti-AFK
         *  lever. Court practices self-grade AFK to zero and end at length. */
        default boolean idleEnds() {
            return false;
        }
    }

    /** Adapter keeping the pure-logic breath ring behind the practice interface. */
    private static final class BreathPractice implements Practice {
        private final StillPractice.Breath breath;

        BreathPractice(StillPractice.Breath breath) {
            this.breath = breath;
        }

        @Override
        public boolean idleEnds() {
            return true;
        }

        @Override
        public boolean finished() {
            return breath.finished();
        }

        @Override
        public double progress() {
            return breath.progress();
        }

        @Override
        public double quality() {
            return breath.quality();
        }

        @Override
        public void tick(ServerPlayer player, Session session) {
            breath.advance(player.isShiftKeyDown());
        }

        @Override
        public String title() {
            return "Sitting";
        }
    }

    public static final class Session {
        public final UUID playerId;
        public final String practiceId;
        public final String dim;
        public final BlockPos seat;
        /** non-null for breath sittings (the GameTest drives the ring through it) */
        public final StillPractice.Breath breath;
        public final Practice logic;
        public final ServerBossEvent bar;
        public boolean lastSneak;
        public int idleTicks;
        public long seed;
        public BlockPos lastPos;

        Session(UUID playerId, String practiceId, String dim, BlockPos seat,
                StillPractice.Breath breath, Practice logic, ServerBossEvent bar) {
            this.playerId = playerId;
            this.practiceId = practiceId;
            this.dim = dim;
            this.seat = seat;
            this.breath = breath;
            this.logic = logic;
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
        StillSiddhi.registerEvents();
        StillWonders.registerOnce();
        StillLedger.registerOnce();
        StillWisps.registerOnce();

        // still blocks are unknown to every other mechanic — routing the clicks
        // here first stops generic FAIL guards (item-use defenses in other
        // systems) from eating bowl/bell/lantern interactions before they arrive
        UseBlockCallback.EVENT.addPhaseOrdering(STILL_PHASE, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(STILL_PHASE, (player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            if (SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
            if (!(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);

            // clicks inside a live session route into it first
            Session active = SESSIONS.get(sp.getUUID());
            if (active != null && id != null) {
                if (active.logic instanceof StillRake rake && "STILL_SAND_COURT".equals(id)) {
                    String held = SlimefunItems.idOf(player.getItemInHand(hand));
                    if ("STILL_RAKE".equals(held) && rake.onRakeClick(sp, pos)) {
                        active.idleTicks = 0;
                        return InteractionResult.SUCCESS;
                    }
                }
                if (active.logic instanceof StillTea tea && "STILL_TEA_TABLE".equals(id)) {
                    if (tea.onTableUse(sp, player.getItemInHand(hand))) {
                        active.idleTicks = 0;
                        return InteractionResult.SUCCESS;
                    }
                }
                if (active.logic instanceof StillOffer offer) {
                    if ("STILL_INCENSE_BURNER".equals(id)
                            && offer.onIncense(sp, player.getItemInHand(hand))) {
                        active.idleTicks = 0;
                        return InteractionResult.SUCCESS;
                    }
                    if ("STILL_ALMS_BOWL".equals(id)
                            && offer.onOffering(sp, player.getItemInHand(hand))) {
                        active.idleTicks = 0;
                        return InteractionResult.SUCCESS;
                    }
                }
                if (active.logic instanceof StillChant chant && id != null && id.startsWith("STILL_BELL_")) {
                    chant.onBellStrike(sp, pos);
                    active.idleTicks = 0;
                    return InteractionResult.SUCCESS;
                }
            }

            if (id == null) {
                return InteractionResult.PASS;
            }
            switch (id) {
                case "STILL_CUSHION" -> {
                    // the cushion is the tier-1 core: a survey scroll surveys, anything else sits
                    String heldCushion = SlimefunItems.idOf(player.getItemInHand(hand));
                    if ("STILL_SURVEY_SCROLL".equals(heldCushion)) {
                        StillHarmony.surveyOnUse(sp, pos, id);
                    } else if (!tryConsecrateWithSeal(sp, pos, heldCushion)) {
                        trySit(sp, pos);
                    }
                    return InteractionResult.SUCCESS;
                }
                case "STILL_STONE_LANTERN" -> {
                    if (sp.isShiftKeyDown()) {
                        tryGaze(sp, pos);
                    } else {
                        tryWalk(sp, pos);
                    }
                    return InteractionResult.SUCCESS;
                }
                case "STILL_INCENSE_BURNER" -> {
                    String heldIncense = SlimefunItems.idOf(player.getItemInHand(hand));
                    if (heldIncense != null && heldIncense.startsWith("STILL_INCENSE_")
                            && !"STILL_INCENSE_BURNER".equals(heldIncense)) {
                        tryOffer(sp, pos);
                        return InteractionResult.SUCCESS;
                    }
                    return InteractionResult.PASS;
                }
                case "STILL_SAND_COURT" -> {
                    String held = SlimefunItems.idOf(player.getItemInHand(hand));
                    if ("STILL_RAKE".equals(held)) {
                        tryRake(sp, pos);
                        return InteractionResult.SUCCESS;
                    }
                    return InteractionResult.PASS;
                }
                case "STILL_MIRROR" -> {
                    tryStill(sp, pos);
                    return InteractionResult.SUCCESS;
                }
                case "STILL_TEA_TABLE" -> {
                    tryTea(sp, pos);
                    return InteractionResult.SUCCESS;
                }
                case "STILL_ALMS_BOWL" -> {
                    var heldStack = player.getItemInHand(hand);
                    if (heldStack.isEmpty()) {
                        StillRituals.insertOffering(sp, pos, heldStack); // reports contents only
                    } else if ("STILL_SURVEY_SCROLL".equals(SlimefunItems.idOf(heldStack))) {
                        StillHarmony.surveyOnUse(sp, pos, id);
                    } else if (StillRituals.tryRelease(sp, pos, heldStack)) {
                        // a soul jar or captured mob was freed at the bowl
                    } else {
                        StillRituals.insertOffering(sp, pos, heldStack);
                    }
                    return InteractionResult.SUCCESS;
                }
                case "STILL_EMPTY_SEAT" -> {
                    var held = SlimefunItems.idOf(player.getItemInHand(hand));
                    if (tryConsecrateWithSeal(sp, pos, held)) {
                        // the seal named its tier
                    } else if ("STILL_SURVEY_SCROLL".equals(held)) {
                        StillHarmony.surveyOnUse(sp, pos, id);
                    } else if (sp.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()
                            && StillSiddhi.tryQuietSun(sp, pos)) {
                        // the Quiet Sun took the touch
                    } else {
                        StillMenu.openVows(sp);
                    }
                    return InteractionResult.SUCCESS;
                }
                case "STILL_BELL_BRONZE", "STILL_BELL_SILVER", "STILL_BELL_VOID" -> {
                    // survey scroll surveys; striker starts the bell round; a sneaking
                    // ringer attempts the Toll; anything else opens the vow menu
                    var held = SlimefunItems.idOf(player.getItemInHand(hand));
                    if (tryConsecrateWithSeal(sp, pos, held)) {
                        // the seal named its tier
                    } else if ("STILL_SURVEY_SCROLL".equals(held)) {
                        StillHarmony.surveyOnUse(sp, pos, id);
                    } else if ("STILL_STRIKER".equals(held)) {
                        tryChant(sp, pos);
                    } else if (sp.isShiftKeyDown() && StillSiddhi.tryToll(sp, pos)) {
                        // the Toll took the ring
                    } else {
                        StillMenu.openVows(sp);
                    }
                    return InteractionResult.SUCCESS;
                }
                default -> {
                }
            }
            var held = SlimefunItems.idOf(player.getItemInHand(hand));
            if ("STILL_SURVEY_SCROLL".equals(held)) {
                StillHarmony.surveyOnUse(sp, pos, id);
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
            StillPresence.pollSneakEdges(server);
            StillLantern.tick(server);
            StillCloudStep.poll(server);
            StillLotus.poll(server);
            StillLean.poll(server);
            StillQuietSun.poll(server);
            StillPracticeFx.poll(server);
            tickSessions(server);
            StillSiddhi.tickPassives(server);
        });
    }

    /** Server-local epoch day for budget rollover. */
    public static int dayOf(Level level) {
        return (int) (level.getOverworldClockTime() / 24000L);
    }

    /** Shared session start: rank gate, budget rollover, disturbance guard, vows check. */
    private static Session begin(ServerPlayer player, String practiceId, BlockPos anchor,
            Practice logic, StillPractice.Breath breath) {
        if (SESSIONS.containsKey(player.getUUID())) {
            player.sendSystemMessage(Component.literal("§7You are already practising."), true);
            return null;
        }
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get(practiceId);
        if (def == null) {
            return null;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        int rank = storage.still(player.getUUID()).getIntOr("rank", 0);
        if (rank < def.unlockRank()) {
            player.sendSystemMessage(Component.literal("§8This practice asks for rank "
                    + def.unlockRank() + " first."), true);
            return null;
        }
        if (logic == null) {
            return null; // practice refused its own preconditions (lanterns, court, ...)
        }
        storage.stillUpdate(player.getUUID(),
                still -> StillBudget.rollover(still, dayOf(player.level())));
        if (player.level() instanceof ServerLevel sl) {
            String key = StillSanctuary.keyOf(sl.dimension().identifier().toString(), anchor);
            StillHarmony.checkDisturbed(sl, anchor, key, storage);
        }
        StillVows.checkAtPracticeStart(player, storage);
        ServerBossEvent bar = new ServerBossEvent(
                java.util.UUID.randomUUID(),
                Component.literal(logic.title()), BossEvent.BossBarColor.WHITE,
                BossEvent.BossBarOverlay.PROGRESS);
        bar.addPlayer(player);
        Session session = new Session(player.getUUID(), practiceId,
                player.level().dimension().identifier().toString(), anchor.immutable(),
                breath, logic, bar);
        session.lastSneak = player.isShiftKeyDown();
        session.lastPos = player.blockPosition();
        SESSIONS.put(player.getUUID(), session);
        return session;
    }

    /** Rolling response-time listener shared by every practice. */
    private static StillPractice.Breath.Listener statsListener(ServerPlayer player,
            SlimefunStorage storage) {
        return new StillPractice.Breath.Listener() {
            @Override
            public void onResponse(double millis, boolean correct) {
                storage.stillUpdate(player.getUUID(),
                        still -> StillBudget.recordResponse(still, millis, correct));
            }

            @Override
            public void onPhase(boolean swelling, int phaseTicks) {
            }
        };
    }

    /** Right-clicking a cushion begins a sitting. Returns true when a session started. */
    public static boolean trySit(ServerPlayer player, BlockPos cushion) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("breath");
        if (def == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        StillPractice.Breath breath = new StillPractice.Breath(seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "breath", cushion, new BreathPractice(breath), breath);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8The ring swells. Breathe with it."), true);
        }
        return session != null;
    }

    /** Right-clicking a stone lantern begins the walking meditation. */
    public static boolean tryWalk(ServerPlayer player, BlockPos lantern) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("walk");
        if (def == null || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        List<BlockPos> lanterns = StillWalk.lanternsNear(sl, lantern, 16);
        if (lanterns.size() < StillWalk.MIN_LANTERNS) {
            player.sendSystemMessage(Component.literal("§8The walk needs at least "
                    + StillWalk.MIN_LANTERNS + " stone lanterns in the garden."), true);
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        StillWalk walk = new StillWalk(lanterns, seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "walk", lantern, walk, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8The first lantern glows. Walk to it."), true);
        }
        return session != null;
    }

    /** Raking a court block with the garden rake begins the raking practice. */
    public static boolean tryRake(ServerPlayer player, BlockPos court) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("rake");
        if (def == null || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        List<BlockPos> blocks = StillRake.courtNear(sl, court, 8);
        if (blocks.size() < 4) {
            player.sendSystemMessage(Component.literal("§8The court is too small to rake."), true);
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        StillRake rake = new StillRake(blocks, sl.dimension().identifier().toString(),
                seed, def.lengthTicks(), statsListener(player, storage));
        Session session = begin(player, "rake", court, rake, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8Lines appear in the sand. Follow them."), true);
        }
        return session != null;
    }

    /** Right-clicking the tea table begins the ceremony. */
    public static boolean tryTea(ServerPlayer player, BlockPos table) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("tea");
        if (def == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        StillTea tea = new StillTea(table, seed, def.lengthTicks(), statsListener(player, storage));
        Session session = begin(player, "tea", table, tea, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8The table is set. Place the leaf."), true);
        }
        return session != null;
    }

    /** Incense at the burner begins the offering practice (rank 4). The nearest
     *  alms bowl within 8 blocks is the practice's bowl. */
    /**
     * Consecration by seal (design 11.3): right-clicking a sanctuary core with
     * STILL_SEAL_N consecrates tier N — the only way to tell tiers 2-4 apart,
     * since they share the bronze bell core. Returns true when the held item
     * was a seal (the attempt is player-facing either way).
     */
    public static boolean tryConsecrateWithSeal(ServerPlayer player, BlockPos pos, String heldId) {
        if (heldId == null || !heldId.startsWith("STILL_SEAL_")) {
            return false;
        }
        int tier;
        try {
            tier = Integer.parseInt(heldId.substring("STILL_SEAL_".length()));
        } catch (NumberFormatException e) {
            return false;
        }
        StillData.load();
        var def = StillData.sanctuaries.get(tier);
        if (def == null) {
            return false;
        }
        // the seal only takes on its own tier's core — a tier-7 seal waved at a
        // cushion is wasted devotion, not a consecration
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = player.level().dimension().identifier().toString();
        String clickedId = storage.idAt(dim, pos.getX(), pos.getY(), pos.getZ());
        if (!def.core().equals(clickedId)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§7This seal is not for this seat."), true);
            return true;
        }
        String result = StillSanctuary.consecrate(player, pos, def);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(result));
        return true;
    }

    public static boolean tryOffer(ServerPlayer player, BlockPos burner) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("offer");
        if (def == null || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = sl.dimension().identifier().toString();
        BlockPos bowl = null;
        for (String key : storage.keysWithId("STILL_ALMS_BOWL")) {
            BlockPos pos = StillSanctuary.parseKey(key, dim);
            if (pos != null && pos.distSqr(burner) <= 64) {
                bowl = pos;
                break;
            }
        }
        if (bowl == null) {
            player.sendSystemMessage(Component.literal("§8The offering needs an alms bowl nearby."), true);
            return false;
        }
        long seed = player.level().getRandom().nextLong();
        StillOffer offer = new StillOffer(burner, bowl, seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "offer", burner, offer, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8Light the incense, then make your offering."), true);
        }
        return session != null;
    }

    /** Sneak-clicking a stone lantern begins the mote gaze (rank 6). */
    public static boolean tryGaze(ServerPlayer player, BlockPos lantern) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("gaze");
        if (def == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        net.minecraft.world.phys.Vec3 centre = net.minecraft.world.phys.Vec3.atCenterOf(lantern);
        StillGaze gaze = new StillGaze(centre, 7.0, seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "gaze", lantern, gaze, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8A mote drifts. Hold it in your gaze."), true);
        }
        return session != null;
    }

    /** Striking a sanctuary bell with the striker begins the bell round (rank 8).
     *  Needs at least three tracked bells within 16 blocks. */
    public static boolean tryChant(ServerPlayer player, BlockPos bell) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("chant");
        if (def == null || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String dim = sl.dimension().identifier().toString();
        List<BlockPos> bells = new ArrayList<>();
        for (String bellId : new String[]{"STILL_BELL_BRONZE", "STILL_BELL_SILVER", "STILL_BELL_VOID"}) {
            for (String key : storage.keysWithId(bellId)) {
                BlockPos pos = StillSanctuary.parseKey(key, dim);
                if (pos != null && pos.distSqr(bell) <= 256 && !bells.contains(pos)) {
                    bells.add(pos);
                }
            }
        }
        if (bells.size() < 3) {
            player.sendSystemMessage(Component.literal("§8The round needs at least three bells."), true);
            return false;
        }
        long seed = player.level().getRandom().nextLong();
        StillChant chant = new StillChant(bells, seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "chant", bell, chant, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8The bells speak. Answer them."), true);
        }
        return session != null;
    }

    /** Right-clicking the court mirror begins the emptiness practice (rank 10).
     *  The mirror is the tier-5 centre fixture — emptiness is a mirror-mind
     *  practice, documented starter choice since the design leaves it open. */
    public static boolean tryStill(ServerPlayer player, BlockPos mirror) {
        StillData.load();
        StillData.PracticeDef def = StillData.practices.get("still");
        if (def == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        long seed = player.level().getRandom().nextLong();
        StillEmptiness emptiness = new StillEmptiness(seed, def.lengthTicks(),
                statsListener(player, storage));
        Session session = begin(player, "still", mirror, emptiness, null);
        if (session != null) {
            player.sendSystemMessage(Component.literal("§8The opening bell sounds. Do nothing."), true);
        }
        return session != null;
    }

    /** One server tick of every active session. Public so GameTests can drive the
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
            // the leash is garden-scale for court practices, tight for the cushion
            double leashSqr = "breath".equals(session.practiceId) ? 9 : 400;
            if (!player.level().dimension().identifier().toString().equals(session.dim)
                    || player.blockPosition().distSqr(session.seat) > leashSqr) {
                endSession(player, session, it, "§8The practice is broken.");
                continue;
            }
            boolean sneak = player.isShiftKeyDown();
            BlockPos pos = player.blockPosition();
            if (sneak != session.lastSneak || !pos.equals(session.lastPos)) {
                session.idleTicks = 0;
                session.lastSneak = sneak;
                session.lastPos = pos;
            } else {
                session.idleTicks++;
            }
            if (session.idleTicks > 400 && session.logic.idleEnds()) {
                endSession(player, session, it, "§8The mind wanders. The practice ends.");
                continue;
            }
            session.logic.tick(player, session);
            session.bar.setProgress((float) session.logic.progress());
            double quality = session.logic.quality();
            session.bar.setColor(quality >= 0.6 ? BossEvent.BossBarColor.YELLOW
                    : BossEvent.BossBarColor.WHITE);
            if (session.breath != null && (session.breath.tick() % 10) == 0
                    && player.level() instanceof ServerLevel sl) {
                ringFx(sl, session);
            }
            if ("breath".equals(session.practiceId)) {
                StillPracticeFx.sitMotes(player);
            }
            if (session.logic.finished()) {
                completeSession(player, session, it);
                if ("breath".equals(session.practiceId)) {
                    StillSiddhi.completeGaze(player);
                }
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
        final double baseQuality = session.logic.quality();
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
            double gain = (def.base() + session.logic.bonusBase()) * quality * budgetFactor * noveltyFactor * multiplier;
            long rounded = Math.round(gain);
            if (rounded > 0) {
                still.putLong("insight", still.getLongOr("insight", 0) + rounded);
                still.putLong("insightTotal", still.getLongOr("insightTotal", 0) + rounded);
            }
            StillBudget.recordPractice(still, session.practiceId, def.base() * quality);
            player.sendSystemMessage(Component.literal("§7The practice ends. §f" + rounded
                    + " Insight §7(quality " + (int) (quality * 100) + "%)"), true);
        });
        // a completed sitting may resolve a renunciation waiting in the alms bowl
        if ("breath".equals(session.practiceId)) {
            StillRituals.tryRenunciation(player, session.seat);
        }
    }

    /**
     * sanctuaryTier x harmony x clarity x vows x sangha. Without a consecrated seat
     * in range the multiplier is clarity x vows alone.
     */
    public static double multiplier(ServerPlayer player, net.minecraft.nbt.CompoundTag still,
            SlimefunStorage storage) {
        int rank = still.getIntOr("rank", 0);
        double clarity = 1.0 + StillData.clarityPerRank * rank;
        double vows = StillVows.vowFactor(player, still, storage);
        String seatKey = still.getStringOr("seat", "");
        if (seatKey.isEmpty()) {
            return clarity * vows;
        }
        BlockPos core = StillSanctuary.parseKey(seatKey, player.level().dimension().identifier().toString());
        if (core == null) {
            return clarity * vows;
        }
        var state = storage.machineStateOrNull(seatKey);
        if (state == null || !state.getBooleanOr("consecrated", false)) {
            return clarity * vows;
        }
        int tier = state.getIntOr("tier", 1);
        int score = StillHarmony.effectiveHarmony(state);
        // a tier only holds while the garden keeps its minimum harmony; below
        // it the sanctuary pays as a stone seat until the next survey recovers
        StillData.load();
        var tierDef = StillData.sanctuaries.get(tier);
        if (tierDef != null && tierDef.minHarmony() > 0 && score < tierDef.minHarmony()) {
            tier = 1;
        }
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
            return clarity * vows; // practising away from the seat: no sanctuary multiplier
        }
        return StillData.tierMultiplier(tier) * harmony * clarity * vows * (1.0 + sangha);
    }

    /** Insight balance helpers for menu and tests. */
    public static long insight(SlimefunStorage storage, UUID player) {
        return storage.still(player).getLongOr("insight", 0);
    }

    public static int rank(SlimefunStorage storage, UUID player) {
        return storage.hasStillState(player) ? storage.still(player).getIntOr("rank", 0) : 0;
    }
}
