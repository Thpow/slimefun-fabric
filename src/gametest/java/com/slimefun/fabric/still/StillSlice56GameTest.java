package com.slimefun.fabric.still;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for Still Path slices 5-6: the offer/gaze/chant/still
 * practices, the release ritual, the Toll, the calm-gated lantern aura, the
 * tier-6 sky gate — all through the real interaction and payout paths.
 */
public final class StillSlice56GameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    private static String placePhysical(GameTestHelper helper, SlimefunStorage storage,
            String dim, int x, int y, int z, String id) {
        BlockPos abs = helper.absolutePos(new BlockPos(x, y, z));
        var def = SlimefunItems.get(id);
        if (def != null && def.base() instanceof net.minecraft.world.item.BlockItem bi) {
            helper.getLevel().setBlockAndUpdate(abs, bi.getBlock().defaultBlockState());
        }
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), id);
        return dim + ";" + abs.getX() + ";" + abs.getY() + ";" + abs.getZ();
    }

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "still-mock"), false);
        var player = new net.minecraft.server.level.ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static ServerPlayer playerNear(GameTestHelper helper, BlockPos absPos) {
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        player.setPos(absPos.getX() + 0.5, absPos.getY() + 1.0, absPos.getZ() + 1.5);
        return player;
    }

    private static InteractionResult click(GameTestHelper helper, ServerPlayer player,
            BlockPos absPos, InteractionHand hand) {
        var hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        return UseBlockCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), hand, hit);
    }

    private static void give(ServerPlayer player, String sfId, int count) {
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                SlimefunItems.stack(sfId, count));
    }

    /** drive sessions with a per-tick callback; insight delta measured from call time */
    private static long drive(GameTestHelper helper, ServerPlayer player, Runnable perTick) {
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        var server = helper.getLevel().getServer();
        int guard = 0;
        while (StillPath.SESSIONS.containsKey(player.getUUID()) && guard++ < 9000) {
            if (perTick != null) {
                perTick.run();
            }
            StillPath.tickSessions(server);
        }
        StillPath.SESSIONS.remove(player.getUUID());
        return storage.still(player.getUUID()).getLongOr("insight", 0) - before;
    }

    /** Offer practice: incense, offering, three bows — pays out and destroys the offering. */
    @GameTest(maxTicks = 120)
    public void stillOfferPaysAndConsumes(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos burner = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos bowl = helper.absolutePos(new BlockPos(4, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_INCENSE_BURNER");
        placePhysical(helper, storage, dim, 4, 1, 2, "STILL_ALMS_BOWL");
        ServerPlayer player = playerNear(helper, burner);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 4));

        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        give(player, "STILL_INCENSE_JASMINE", 1);
        var start = click(helper, player, burner, InteractionHand.MAIN_HAND);
        helper.assertTrue(start == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "incense at the burner must start the offering");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillOffer, "an offer session must be live");
        StillOffer offer = (StillOffer) session.logic;

        // step 1: the incense click routes into the session
        click(helper, player, burner, InteractionHand.MAIN_HAND);
        helper.assertTrue(offer.step() == StillOffer.Step.OFFERING,
                "the incense must light, step was " + offer.step());
        // step 2: the offering — 4 gold ingots
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 4));
        click(helper, player, bowl, InteractionHand.MAIN_HAND);
        helper.assertTrue(offer.step() == StillOffer.Step.BOWS, "the offering must be placed");
        var heldAfterOffer = player.getInventory().getItem(player.getInventory().getSelectedSlot());
        helper.assertTrue(heldAfterOffer.isEmpty() || !heldAfterOffer.is(net.minecraft.world.item.Items.GOLD_INGOT),
                "the offering must leave the hand");
        // step 3: bows driven by the visible phase machine
        var server = level.getServer();
        var jitter = new java.util.Random(System.nanoTime());
        int[] dipClock = {0};
        long gain = drive(helper, player, () -> {
            if (offer.step() != StillOffer.Step.BOWS) {
                return;
            }
            // humanlike bowing: dip a few ticks late, hold, rise when the bow is done
            if (offer.cueActive() || offer.bowPhase == 1) {
                player.setXRot(70 + jitter.nextInt(15));
            } else if (offer.bowPhase == 2) {
                player.setXRot(5 + jitter.nextInt(10));
            } else {
                player.setXRot(15 + jitter.nextInt(10));
            }
        });
        player.setXRot(0);
        helper.assertTrue(gain >= 5,
                "a correct offering must pay most of base 6 + 4 value, got " + gain);
        helper.succeed();
    }

    /** Gaze practice: tracking the mote pays; the crosshair driver reads the real mote. */
    @GameTest(maxTicks = 120)
    public void stillGazePaysForTracking(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos lantern = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_STONE_LANTERN");
        ServerPlayer player = playerNear(helper, lantern);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 6));

        player.setShiftKeyDown(true);
        var start = click(helper, player, lantern, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        helper.assertTrue(start == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "sneak-clicking a lantern must start the gaze");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillGaze, "a gaze session must be live");
        StillGaze gaze = (StillGaze) session.logic;

        var jitter = new java.util.Random(System.nanoTime());
        long gain = drive(helper, player, () -> {
            if (gaze.mote == null) {
                return;
            }
            // track with a humanlike wobble; during blinks hold still
            Vec3 eye = player.getEyePosition();
            Vec3 to = gaze.mote.subtract(eye);
            double yaw = Math.toDegrees(Math.atan2(-to.x, to.z));
            double pitch = Math.toDegrees(Math.atan2(-to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
            // only re-aim every few ticks, and imperfectly; blinks are held through
            if (gaze.blinking()) {
                return;
            }
            if (jitter.nextInt(4) == 0) {
                player.setYRot((float) yaw + (jitter.nextFloat() - 0.5f) * 4.0f);
                player.setXRot((float) pitch + (jitter.nextFloat() - 0.5f) * 4.0f);
            }
        });
        helper.assertTrue(gain >= 6,
                "tracking the mote must pay a fair share of the base 12, got " + gain);
        helper.succeed();
    }

    /** Chant practice: answering the bell phrase in order pays. */
    @GameTest(maxTicks = 120)
    public void stillChantPaysForCorrectOrder(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos b1 = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_BELL_BRONZE");
        placePhysical(helper, storage, dim, 5, 1, 1, "STILL_BELL_BRONZE");
        placePhysical(helper, storage, dim, 3, 1, 5, "STILL_BELL_BRONZE");
        ServerPlayer player = playerNear(helper, b1);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 8));

        give(player, "STILL_STRIKER", 1);
        var start = click(helper, player, b1, InteractionHand.MAIN_HAND);
        helper.assertTrue(start == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "the striker must start the bell round");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillChant, "a chant session must be live");
        StillChant chant = (StillChant) session.logic;

        var server = level.getServer();
        var jitter = new java.util.Random(System.nanoTime());
        int[] wait = {0};
        long gain = drive(helper, player, () -> {
            if (!chant.responding() || chant.responseIndex >= chant.phrase().size() || chant.phrase().isEmpty()) {
                return;
            }
            // humanlike answer: a few ticks of hesitation before each strike,
            // and one note in eight is a fumble (zero misses is a bot)
            if (wait[0] > 0) {
                wait[0]--;
                return;
            }
            wait[0] = 3 + jitter.nextInt(8);
            if (jitter.nextInt(8) == 0) {
                return; // let the window expire on this note
            }
            BlockPos target = chant.phrase().get(chant.responseIndex);
            click(helper, player, target, InteractionHand.MAIN_HAND);
        });
        helper.assertTrue(gain >= 7,
                "answering the bells must pay a fair share of the base 14, got " + gain);
        helper.succeed();
    }

    /** Release ritual: a filled soul jar at the bowl frees the mob and pays. */
    @GameTest(maxTicks = 60)
    public void stillReleaseFreesMobAndPays(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos bowl = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_ALMS_BOWL");
        ServerPlayer player = playerNear(helper, bowl);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 4));

        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        give(player, "FILLED_CHICKEN_SOUL_JAR", 1);
        var result = click(helper, player, bowl, InteractionHand.MAIN_HAND);
        helper.assertTrue(result == InteractionResult.SUCCESS, "the jar must open at the bowl, got " + result);
        var box = new net.minecraft.world.phys.AABB(bowl).inflate(4);
        boolean chickenFreed = !level.getEntitiesOfClass(
                net.minecraft.world.entity.animal.chicken.Chicken.class, box).isEmpty();
        helper.assertTrue(chickenFreed, "the chicken must be freed alive");
        long gain = storage.still(player.getUUID()).getLongOr("insight", 0) - before;
        helper.assertTrue(gain > 0, "the release must pay insight, got " + gain);
        var heldAfterJar = player.getInventory().getItem(player.getInventory().getSelectedSlot());
        helper.assertTrue(heldAfterJar.isEmpty()
                        || !"FILLED_CHICKEN_SOUL_JAR".equals(SlimefunItems.idOf(heldAfterJar)),
                "the filled jar must be consumed");
        helper.succeed();
    }

    /** Emptiness: kneeling still through the bells and rising in time pays. */
    @GameTest(maxTicks = 140)
    public void stillEmptinessPaysForStillness(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos mirror = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_MIRROR");
        ServerPlayer player = playerNear(helper, mirror);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 10));

        player.setShiftKeyDown(true);
        var start = click(helper, player, mirror, InteractionHand.MAIN_HAND);
        helper.assertTrue(start == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "the mirror must start the emptiness practice");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillEmptiness, "an emptiness session must be live");
        StillEmptiness emptiness = (StillEmptiness) session.logic;

        int[] rose = {0};
        long gain = drive(helper, player, () -> {
            // kneel throughout; rise shortly after the third bell
            if (emptiness.bellsHeard() >= 3 && rose[0] == 0) {
                rose[0] = 1;
            } else if (rose[0] > 0 && rose[0] < 20) {
                rose[0]++;
                if (rose[0] == 20) {
                    player.setShiftKeyDown(false);
                }
            }
        });
        player.setShiftKeyDown(false);
        helper.assertTrue(gain >= 10,
                "true stillness must pay most of the base 20, got " + gain);
        helper.succeed();
    }

    /** Fidgeting during emptiness pays nothing like full rate. */
    @GameTest(maxTicks = 140)
    public void stillEmptinessFidgetingFails(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos mirror = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_MIRROR");
        ServerPlayer player = playerNear(helper, mirror);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 10));

        player.setShiftKeyDown(true);
        click(helper, player, mirror, InteractionHand.MAIN_HAND);
        helper.assertTrue(StillPath.SESSIONS.containsKey(player.getUUID()), "session must start");
        var session = StillPath.SESSIONS.get(player.getUUID());
        StillEmptiness emptiness = (StillEmptiness) session.logic;
        long gain = drive(helper, player, () -> {
            // a fidgeting sitter: constant look movement
            player.setYRot(player.getYRot() + 5.0f);
            if (emptiness.bellsHeard() >= 3) {
                player.setShiftKeyDown(false);
            }
        });
        player.setShiftKeyDown(false);
        // design 4.3: the rise is a quarter of the prompts, so even a hopeless
        // fidgeter who rises on cue earns ~25% — the test bound is half of what
        // true stillness pays, never zero
        helper.assertTrue(gain <= 12,
                "a fidgeting sitter must earn well below the stillness rate, got " + gain);
        helper.succeed();
    }

    /** The Toll: sneak-ringing a bell at rank 6 clears negative effects nearby. */
    @GameTest(maxTicks = 60)
    public void stillTollClearsNegativeEffects(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos bell = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_BELL_BRONZE");
        ServerPlayer player = playerNear(helper, bell);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 6));

        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.POISON, 600));
        player.setShiftKeyDown(true);
        var result = click(helper, player, bell, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        helper.assertTrue(result == InteractionResult.SUCCESS, "the ring must be handled");
        helper.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.POISON),
                "the toll must clear the poison");
        helper.assertTrue(StillTollFx.activeAt(level, bell),
                "a successful toll must start its expanding ground ring");
        for (int i = 0; i < 110; i++) {
            StillTollFx.tick(level.getServer());
        }
        helper.assertTrue(!StillTollFx.activeAt(level, bell),
                "the toll ring must be finite instead of running forever");

        helper.assertTrue(StillSiddhi.tryToll(player, bell),
                "a cooldown repeat is still handled as a bell interaction");
        helper.assertTrue(!StillTollFx.activeAt(level, bell),
                "a cooldown repeat must not restart the toll ring");

        ServerPlayer lowRank = survivalPlayer(helper);
        lowRank.setPos(bell.getX() + 0.5, bell.getY() + 1.0, bell.getZ() + 1.5);
        storage.stillUpdate(lowRank.getUUID(), still -> still.putInt("rank", 5));
        helper.assertTrue(!StillSiddhi.tryToll(lowRank, bell),
                "rank 5 must not trigger the rank-6 Toll");
        helper.assertTrue(!StillTollFx.activeAt(level, bell),
                "a failed toll must not start the cosmetic ring");
        helper.succeed();
    }

    /** Calm gates the lantern aura: a zombie targeting a calm rank-5 player loses
     *  aggro; with calm zeroed the aggro stays. */
    @GameTest(maxTicks = 80)
    public void stillCalmGatesLanternAura(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        ServerPlayer player = survivalPlayer(helper);
        BlockPos abs = helper.absolutePos(new BlockPos(2, 1, 2));
        player.setPos(abs.getX() + 0.5, abs.getY() + 1.0, abs.getZ() + 0.5);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 5));

        var zombie = new net.minecraft.world.entity.monster.zombie.Zombie(level);
        zombie.snapTo(abs.getX() + 2.5, abs.getY() + 1.0, abs.getZ() + 0.5);
        level.addFreshEntity(zombie);
        zombie.setTarget(player);

        StillSiddhi.setCalm(player.getUUID(), 80);
        for (int i = 0; i < 3; i++) {
            StillSiddhi.tickCalmAndAurasPublic(player, storage, 5);
        }
        helper.assertTrue(zombie.getTarget() == null,
                "a calm lantern-bearer must shed the zombie's aggro");

        zombie.setTarget(player);
        StillSiddhi.setCalm(player.getUUID(), 10);
        StillSiddhi.tickCalmAndAurasPublic(player, storage, 5);
        helper.assertTrue(zombie.getTarget() == player,
                "a disturbed mind must not shed aggro");
        helper.succeed();
    }

    /** Tier 6 consecration is refused in the overworld. */
    @GameTest(maxTicks = 40)
    public void stillSkyHermitageNeedsAnotherWorld(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        ServerPlayer player = playerNear(helper, helper.absolutePos(new BlockPos(2, 1, 2)));
        StillData.load();
        var def = StillData.sanctuaries.get(6);
        helper.assertTrue(def != null, "tier 6 must exist in data");
        // skeleton valid or not, the sky gate speaks first only after validation —
        // place the minimum fixtures loosely so validation is not the failure cause
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        placePhysical(helper, storage, dim, 4, 1, 4, "STILL_BELL_VOID");
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            int x = 4 + (int) Math.round(Math.cos(angle) * 6);
            int z = 4 + (int) Math.round(Math.sin(angle) * 6);
            placePhysical(helper, storage, dim, x, 1, z, "STILL_PILLAR");
        }
        placePhysical(helper, storage, dim, 5, 1, 4, "STILL_VOID_LENS");
        String result = StillSanctuary.consecrate(player, core, def);
        helper.assertTrue(result.contains("sky") || result.contains("world"),
                "the overworld must refuse the hermitage, got: " + result);
        helper.succeed();
    }
}
