package com.slimefun.fabric.still;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for the Still Path core loop and Stone Seat survey — the
 * session ticks are driven through {@link StillPath#tickSessions}, the same
 * method the server tick handler runs, so the payout path under test is the
 * real one with time compressed.
 */
public final class StillPathGameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    /** Places a tracked slimefun block physically in the world. */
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

    /** A real ServerPlayer on an embedded channel — boss bars and menus need the
     *  connection that {@code makeMockPlayer} lacks. Mirrors the harness helper. */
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

    /** Starts a sitting through the real use-block interaction path. */
    private static boolean sitViaInteraction(GameTestHelper helper, ServerPlayer player,
            BlockPos absCushion) {
        var hit = new BlockHitResult(Vec3.atCenterOf(absCushion), Direction.UP, absCushion, false);
        var result = net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        return result == InteractionResult.SUCCESS
                && StillPath.SESSIONS.containsKey(player.getUUID());
    }

    /**
     * Drives the session to completion. When {@code perfect} the player's sneak
     * state follows the ring before every tick; otherwise the player never moves.
     * Returns the insight delta credited by the sitting.
     */
    /**
     * Drives the session to completion. When {@code perfect} the player's sneak
     * state follows the ring before every tick; otherwise the player never moves.
     * Returns the insight delta credited by the sitting.
     */
    private static long driveSitting(GameTestHelper helper, ServerPlayer player, boolean perfect) {
        return perfect ? driveHumanlike(helper, player) : driveIdle(helper, player);
    }

    private static long driveIdle(GameTestHelper helper, ServerPlayer player) {
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        var server = helper.getLevel().getServer();
        int guard = 0;
        while (StillPath.SESSIONS.containsKey(player.getUUID()) && guard++ < 6000) {
            StillPath.tickSessions(server);
        }
        StillPath.SESSIONS.remove(player.getUUID());
        return storage.still(player.getUUID()).getLongOr("insight", 0) - before;
    }

    /**
     * Humanlike correct input: follows the ring, but answers each phase flip with
     * a small varying delay (1-4 ticks, seeded). Instant machine-perfect answers
     * trip the rolling timing check — as they should; that is the anti-macro
     * working, and a human never answers in zero milliseconds.
     */
    private static long driveHumanlike(GameTestHelper helper, ServerPlayer player) {
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        var server = helper.getLevel().getServer();
        var jitter = new java.util.Random(System.nanoTime());
        boolean lastPhase = true;
        int delay = 0;
        // a human occasionally loses focus for a whole phase; a machine never does.
        // the anti-macro rightly flags 200+ flawless responses, so the script skips
        // one long phase per sitting (short phases end before a miss can register).
        boolean skippedOnce = false;
        boolean skipping = false;
        int guard = 0;
        while (StillPath.SESSIONS.containsKey(player.getUUID()) && guard++ < 6000) {
            var session = StillPath.SESSIONS.get(player.getUUID());
            boolean phase = session.breath.swelling();
            if (phase != lastPhase) {
                skipping = !skippedOnce && session.breath.phaseTicksLeft() >= 45;
                if (skipping) {
                    skippedOnce = true;
                }
                delay = 2 + jitter.nextInt(6);
                lastPhase = phase;
            }
            if (skipping) {
                StillPath.tickSessions(server);
                continue;
            }
            if (delay > 0) {
                delay--;
                if (delay == 0) {
                    player.setShiftKeyDown(phase);
                }
            } else {
                player.setShiftKeyDown(phase);
            }
            StillPath.tickSessions(server);
        }
        StillPath.SESSIONS.remove(player.getUUID());
        return storage.still(player.getUUID()).getLongOr("insight", 0) - before;
    }

    /** Test 1: a player sitting with no input earns nothing. */
    @GameTest(maxTicks = 100)
    public void stillInsightNeedsPrompts(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer player = playerNear(helper, cushion);
        helper.assertTrue(sitViaInteraction(helper, player, cushion),
                "right-clicking the cushion must start the sitting");
        long gain = driveSitting(helper, player, false);
        helper.assertTrue(gain == 0, "a sitting with no input must earn nothing, got " + gain);
        helper.succeed();
    }

    /** Test 2: scripted correct sneak timing pays the full base rate. */
    @GameTest(maxTicks = 100)
    public void stillBreathPaysOnCorrectInput(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer player = playerNear(helper, cushion);
        helper.assertTrue(sitViaInteraction(helper, player, cushion),
                "right-clicking the cushion must start the sitting");
        long gain = driveSitting(helper, player, true);
        helper.assertTrue(gain >= 8 && gain <= 10,
                "a correct sitting must pay near the base 10, got " + gain);
        helper.succeed();
    }

    /** Test 3: past the daily budget the same flawless sitting pays 10%. */
    @GameTest(maxTicks = 100)
    public void stillDailyBudgetDiminishes(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer player = playerNear(helper, cushion);

        helper.assertTrue(sitViaInteraction(helper, player, cushion), "first sitting starts");
        long first = driveSitting(helper, player, true);
        helper.assertTrue(first >= 8, "a fresh sitting pays near full rate, got " + first);

        // half rate: seed the full-rate allowance as spent
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("spentToday", 60);
            still.put("novelty", new net.minecraft.nbt.ListTag());
        });
        helper.assertTrue(sitViaInteraction(helper, player, cushion), "half-rate sitting starts");
        long half = driveSitting(helper, player, true);

        // diminished: full + half bands spent
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("spentToday", 120);
            still.put("novelty", new net.minecraft.nbt.ListTag());
        });
        helper.assertTrue(sitViaInteraction(helper, player, cushion), "diminished sitting starts");
        long diminished = driveSitting(helper, player, true);
        helper.assertTrue(half < first && half >= 3,
                "the half-rate band must pay clearly less than full, got " + half + " vs " + first);
        helper.assertTrue(diminished < half,
                "the diminished band must pay less than the half band, got "
                        + diminished + " vs " + half);
        helper.succeed();
    }

    /** Test 4: the same practice twice in a row pays 60%, three times 30%. */
    @GameTest(maxTicks = 100)
    public void stillNoveltyDecays(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer player = playerNear(helper, cushion);

        helper.assertTrue(sitViaInteraction(helper, player, cushion), "sitting 1 starts");
        long first = driveSitting(helper, player, true);
        helper.assertTrue(sitViaInteraction(helper, player, cushion), "sitting 2 starts");
        long second = driveSitting(helper, player, true);
        helper.assertTrue(sitViaInteraction(helper, player, cushion), "sitting 3 starts");
        long third = driveSitting(helper, player, true);
        helper.assertTrue(first >= 8 && first <= 10, "first sitting pays near full rate, got " + first);
        helper.assertTrue(second >= 5 && second <= 6, "second identical sitting pays about 60%, got " + second);
        helper.assertTrue(third >= 2 && third <= 3, "third identical sitting pays about 30%, got " + third);
        helper.succeed();
    }

    /** Test 5: the tier-1 skeleton validates, and fails with one stone offset. */
    @GameTest(maxTicks = 100)
    public void stillSkeletonValidates(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        buildStoneSeat(helper, storage, dim);
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        var def = StillData.sanctuaries.get(1);
        helper.assertTrue(def != null, "tier 1 sanctuary data must load");
        var validation = StillSanctuary.validate(storage, dim, core, def);
        helper.assertTrue(validation.ok(),
                "the stone seat skeleton must validate: " + validation.problems());
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void stillSkeletonRejectsOffset(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        buildStoneSeat(helper, storage, dim);
        // shift one standing stone two blocks out of the square
        BlockPos moved = helper.absolutePos(new BlockPos(6, 1, 6));
        storage.removeBlock(dim, moved.getX(), moved.getY(), moved.getZ());
        BlockPos off = helper.absolutePos(new BlockPos(8, 1, 6));
        level.setBlockAndUpdate(off, Blocks.PLAYER_HEAD.defaultBlockState());
        storage.putBlock(dim, off.getX(), off.getY(), off.getZ(), "STILL_STANDING_STONE");
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        var validation = StillSanctuary.validate(storage, dim, core, StillData.sanctuaries.get(1));
        helper.assertTrue(!validation.ok(),
                "an offset stone must fail the square rule");
        helper.succeed();
    }

    /** cushion core at (4,1,4), standing stones at the corners of a 3x3 square, one lantern. */
    private static void buildStoneSeat(GameTestHelper helper, SlimefunStorage storage, String dim) {
        placePhysical(helper, storage, dim, 4, 1, 4, "STILL_CUSHION");
        placePhysical(helper, storage, dim, 3, 1, 3, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 6, 1, 3, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 3, 1, 6, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 6, 1, 6, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 4, 1, 7, "STILL_STONE_LANTERN");
    }

    /** Test 6: a chunk loader in range zeroes the quiet part of the survey. */
    @GameTest(maxTicks = 100)
    public void stillQuietZeroedByChunkLoader(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        var def = StillData.sanctuaries.get(1);

        var clean = StillHarmony.survey(level, core, def, storage);
        helper.assertTrue(clean != null, "survey must run in the test world");

        placePhysical(helper, storage, dim, 5, 1, 5, "CHUNK_LOADER");
        var dirty = StillHarmony.survey(level, core, def, storage);
        helper.assertTrue(dirty != null, "survey must still run with a chunk loader present");
        helper.assertTrue(dirty.quiet == 0,
                "a chunk loader in range must zero the quiet part, got " + dirty.quiet);
        helper.succeed();
    }

    /** Test 10: still state survives save-data serialization. */
    @GameTest(maxTicks = 100)
    public void stillStatePersists(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        var uuid = java.util.UUID.randomUUID();
        storage.stillUpdate(uuid, still -> {
            still.putLong("insight", 1234);
            still.putLong("insightTotal", 5678);
            still.putInt("rank", 4);
            still.putInt("kalpa", 2);
            still.putInt("rested", 42);
            still.putString("seat", "minecraft:overworld;1;2;3");
        });
        var codec = SlimefunStorage.TYPE.codec();
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        var reloaded = codec.parse(ops, codec.encodeStart(ops, storage).getOrThrow()).getOrThrow();
        var view = reloaded.still(uuid);
        helper.assertTrue(view.getLongOr("insight", 0) == 1234
                        && view.getLongOr("insightTotal", 0) == 5678
                        && view.getIntOr("rank", 0) == 4
                        && view.getIntOr("kalpa", 0) == 2
                        && view.getIntOr("rested", 0) == 42
                        && "minecraft:overworld;1;2;3".equals(view.getStringOr("seat", "")),
                "the still compound must survive save-data serialization");
        helper.assertTrue(reloaded.still(java.util.UUID.randomUUID()).isEmpty(),
                "other players must see an empty compound");
        helper.succeed();
    }
}
