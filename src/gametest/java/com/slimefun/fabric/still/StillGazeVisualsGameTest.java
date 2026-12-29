package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/**
 * Behavioral tests for the rank-11 gaze presentation (design 9.1): the
 * third-eye mote rides the keeper's brow exactly while a mark is held, and a
 * completed gaze fires the personal dim + TRAIL line exactly once while the
 * teleport and cooldown stay untouched. Every path is driven through the real
 * {@link StillSiddhi#tryGazeMark} / {@link StillSiddhi#completeGaze} entry
 * points and the same {@link StillGazeVisuals#tick} pass the server tick runs.
 */
public final class StillGazeVisualsGameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    /** A real ServerPlayer on an embedded channel — mirrors the harness helper. */
    private static ServerPlayer survivalPlayer(GameTestHelper helper, int x, int z) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "gaze-mock"), false);
        var player = new net.minecraft.server.level.ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        player.setPos(at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5);
        return player;
    }

    private static void cleanup(MinecraftServer server, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
        StillGazeVisuals.tick(server);
        StillGazeVisuals.resetForTests(server);
    }

    /** The real mark path requires an empty hand — test players spawn holding
     *  a written book, so clear the selected slot first. */
    private static void emptyHand(ServerPlayer player) {
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                net.minecraft.world.item.ItemStack.EMPTY);
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    private static int motes(GameTestHelper helper, ServerPlayer owner) {
        var box = new AABB(owner.blockPosition()).inflate(8.0);
        return ((ServerLevel) helper.getLevel()).getEntitiesOfClass(
                Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(StillGazeVisuals.TAG)
                        && entity.entityTags().contains(StillGazeVisuals.OWNER_TAG + owner.getUUID()))
                .size();
    }

    /** A rank-11 mark raises exactly one brow mote; it hugs the forehead. */
    @GameTest(maxTicks = 100)
    public void gazeMarkSpawnsThirdEyeMote(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 11);
            emptyHand(keeper);
            BlockPos mark = helper.absolutePos(new BlockPos(4, 1, 4));
            helper.assertTrue(StillSiddhi.tryGazeMark(keeper, mark),
                    "a rank-11 sneaking empty-hand click must hold the place");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 1,
                    "exactly one third-eye mote should ride the brow, got " + motes(helper, keeper));
            var display = StillGazeVisuals.moteForTest((ServerLevel) helper.getLevel(), keeper.getUUID());
            helper.assertTrue(display != null, "the mote must be a tracked item display");
            helper.assertFalse(display.shouldBeSaved(),
                    "the cosmetic mote must never be written to the world save");
            helper.assertTrue(display.getY() > keeper.getY() + keeper.getEyeHeight(),
                    "the mote must sit above the eyes on the forehead, y="
                            + display.getY() + " eyeY=" + (keeper.getY() + keeper.getEyeHeight()));
            helper.assertTrue(display.position().distanceTo(keeper.getEyePosition()) < 1.0,
                    "the mote must hug the brow, distance "
                            + display.position().distanceTo(keeper.getEyePosition()));
            StillGazeVisuals.tick(server);
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 1, "repeated ticks must not stack motes");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** Below rank 11 the click marks nothing and no mote appears. */
    @GameTest(maxTicks = 100)
    public void unrankedKeeperGetsNoMote(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer novice = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, novice, 10);
            BlockPos mark = helper.absolutePos(new BlockPos(4, 1, 4));
            helper.assertFalse(StillSiddhi.tryGazeMark(novice, mark),
                    "a rank-10 keeper must not hold the place");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, novice) == 0,
                    "the unranked keeper must not receive a mote");
        } finally {
            cleanup(server, novice);
        }
        helper.succeed();
    }

    /** Completion dims and draws the trail exactly once, reaps the mote, and
     *  leaves the teleport plus the five-minute cooldown untouched. */
    @GameTest(maxTicks = 100)
    public void gazeCompletionFiresDimAndTrailOnce(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 11);
            emptyHand(keeper);
            BlockPos mark = helper.absolutePos(new BlockPos(5, 1, 5));
            helper.assertTrue(StillSiddhi.tryGazeMark(keeper, mark), "the mark must hold");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 1, "the mote must appear while marked");

            helper.assertTrue(StillSiddhi.completeGaze(keeper), "the first completion must teleport");
            helper.assertTrue(keeper.blockPosition().equals(mark.above()),
                    "the keeper must stand on the marked block, at " + keeper.blockPosition());
            helper.assertTrue(StillGazeVisuals.dimCount(keeper.getUUID()) == 1,
                    "the dim must fire exactly once");
            helper.assertTrue(StillGazeVisuals.trailCount(keeper.getUUID()) == 1,
                    "the trail must fire exactly once");
            helper.assertFalse(StillSiddhi.gazeMarkHeld(keeper.getUUID()),
                    "the mark must be consumed by completion");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 0,
                    "the mote must vanish once the mark is gone");
            // cooldown intact: a fresh mark completes to no teleport
            helper.assertTrue(StillSiddhi.tryGazeMark(keeper, mark.below()),
                    "a fresh mark must still hold");
            var before = keeper.blockPosition();
            helper.assertFalse(StillSiddhi.completeGaze(keeper),
                    "the five-minute cooldown must refuse a second gaze");
            helper.assertTrue(keeper.blockPosition().equals(before),
                    "the refused gaze must not move the keeper");
            helper.assertTrue(StillGazeVisuals.dimCount(keeper.getUUID()) == 1,
                    "a refused gaze must not fire the dim again");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** Losing the keeper (logout-equivalent removal) reaps the mote. */
    @GameTest(maxTicks = 100)
    public void moteReapedOnLogout(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 11);
            emptyHand(keeper);
            BlockPos mark = helper.absolutePos(new BlockPos(4, 1, 4));
            helper.assertTrue(StillSiddhi.tryGazeMark(keeper, mark), "the mark must hold");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 1, "the mote must appear");
            server.getPlayerList().remove(keeper);
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 0,
                    "removing the player must discard the brow mote");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** The persisted siddhi switch hides the same presentation while the
     *  underlying mark, teleport and cooldown stay intact. */
    @GameTest(maxTicks = 100)
    public void gazeSwitchHidesCosmeticsOnly(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 11);
            emptyHand(keeper);
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.GAZE, false);
            BlockPos mark = helper.absolutePos(new BlockPos(4, 1, 4));
            helper.assertTrue(StillSiddhi.tryGazeMark(keeper, mark), "the mark must hold");
            StillGazeVisuals.tick(server);
            helper.assertTrue(motes(helper, keeper) == 0,
                    "a hidden gaze must carry no brow mote");
            helper.assertTrue(StillSiddhi.completeGaze(keeper), "the gaze must still teleport");
            helper.assertTrue(keeper.blockPosition().equals(mark.above()),
                    "hiding the visual must never change the jump");
            helper.assertTrue(StillGazeVisuals.dimCount(keeper.getUUID()) == 0
                    && StillGazeVisuals.trailCount(keeper.getUUID()) == 0,
                    "a hidden gaze must fire no dim or trail");
        } finally {
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.GAZE, true);
            cleanup(server, keeper);
        }
        helper.succeed();
    }
}
