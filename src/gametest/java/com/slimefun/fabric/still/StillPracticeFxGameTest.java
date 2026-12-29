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
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for the low-rank practice feedback visuals: rank-1 foot
 * motes emitted only during a live sitting and stopping with it, the rank-2
 * glow strokes landing on the actually-raked cells and expiring, the actual
 * rank gate, and the persistent visual switches hiding the cosmetics without
 * touching the practice's results. Counters and positions are asserted rather than
 * particle packets, which production suppresses under {@code slimefun.gametest}.
 */
public final class StillPracticeFxGameTest {

    private static void init() {
        StillPath.ensureInitialized();
        StillPracticeFx.resetForTests();
    }

    private static void placePhysical(GameTestHelper helper, SlimefunStorage storage,
            String dim, int x, int y, int z, String id) {
        BlockPos abs = helper.absolutePos(new BlockPos(x, y, z));
        var def = SlimefunItems.get(id);
        if (def != null && def.base() instanceof net.minecraft.world.item.BlockItem bi) {
            helper.getLevel().setBlockAndUpdate(abs, bi.getBlock().defaultBlockState());
        }
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), id);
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

    private static ServerPlayer playerNear(GameTestHelper helper, BlockPos absPos, int rank) {
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
        player.setPos(absPos.getX() + 0.5, absPos.getY() + 1.0, absPos.getZ() + 1.5);
        return player;
    }

    private static InteractionResult click(GameTestHelper helper, ServerPlayer player,
            BlockPos absPos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        return UseBlockCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
    }

    private static void give(ServerPlayer player, String sfId) {
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                SlimefunItems.stack(sfId, 1));
    }

    private static void ticks(GameTestHelper helper, int n) {
        var server = helper.getLevel().getServer();
        for (int i = 0; i < n; i++) {
            StillPracticeFx.poll(server);
            StillPath.tickSessions(server);
        }
    }

    private static void cleanup(GameTestHelper helper, ServerPlayer... players) {
        var server = helper.getLevel().getServer();
        for (ServerPlayer player : players) {
            StillPath.SESSIONS.remove(player.getUUID());
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
        StillPracticeFx.resetForTests();
    }

    /** rank-1 sitting emits sparse foot motes; breaking the sitting ends them. */
    @GameTest(maxTicks = 200)
    public void sittingMotesAreSparseAndStopWithSession(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer player = playerNear(helper, cushion, 1);
        try {
            helper.assertTrue(click(helper, player, cushion) == InteractionResult.SUCCESS
                            && StillPath.SESSIONS.containsKey(player.getUUID()),
                    "the sitting must start");
            ticks(helper, 100);
            int motes = StillPracticeFx.moteCount(player.getUUID());
            helper.assertTrue(motes >= 4 && motes <= 6,
                    "100 sitting ticks must give about five motes, got " + motes);
            // break the sitting by stepping beyond the cushion leash
            player.teleportTo(player.getX() + 8, player.getY(), player.getZ());
            ticks(helper, 1);
            helper.assertTrue(!StillPath.SESSIONS.containsKey(player.getUUID()),
                    "leaving the cushion must end the session");
            ticks(helper, 60);
            helper.assertTrue(StillPracticeFx.moteCount(player.getUUID()) == motes,
                    "no session means no more motes, got "
                            + StillPracticeFx.moteCount(player.getUUID()) + " vs " + motes);
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** rank 0 sits fine (the practice unlocks at 0) but earns no motes, and a
     *  sneaking non-sitter earns none either. */
    @GameTest(maxTicks = 200)
    public void sittingMotesNeedRankAndRealSession(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(1, 1, 1));
        placePhysical(helper, storage, dim, 1, 1, 1, "STILL_CUSHION");
        ServerPlayer novice = playerNear(helper, cushion, 0);
        ServerPlayer bystander = playerNear(helper, cushion, 3);
        try {
            helper.assertTrue(click(helper, novice, cushion) == InteractionResult.SUCCESS
                            && StillPath.SESSIONS.containsKey(novice.getUUID()),
                    "rank 0 may sit");
            bystander.setShiftKeyDown(true); // crouching beside the cushion, not practising
            ticks(helper, 80);
            helper.assertTrue(StillPracticeFx.moteCount(novice.getUUID()) == 0,
                    "rank 0 sitting must show no motes");
            helper.assertTrue(StillPracticeFx.moteCount(bystander.getUUID()) == 0,
                    "mere crouching must show no motes");
        } finally {
            cleanup(helper, novice, bystander);
        }
        helper.succeed();
    }

    /** a correct rake stroke glows on the raked cell, then fades away. */
    @GameTest(maxTicks = 200)
    public void rakeGlowFollowsCorrectCells(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                placePhysical(helper, storage, dim, x, 1, z, "STILL_SAND_COURT");
            }
        }
        BlockPos centre = helper.absolutePos(new BlockPos(2, 1, 2));
        ServerPlayer player = playerNear(helper, centre, 2);
        try {
            give(player, "STILL_RAKE");
            helper.assertTrue(click(helper, player, centre) == InteractionResult.SUCCESS
                            && StillPath.SESSIONS.get(player.getUUID()).logic instanceof StillRake,
                    "the rake practice must start");
            StillRake rake = (StillRake) StillPath.SESSIONS.get(player.getUUID()).logic;
            BlockPos cell = helper.absolutePos(new BlockPos(1, 1, 1));
            int strokes = 0;
            while (StillRake.stateIndex(level.getBlockState(cell)) != rake.targetIndex(cell)
                    && strokes++ < 6) {
                click(helper, player, cell);
            }
            helper.assertTrue(strokes <= 5, "the cell must land on target within five strokes");
            helper.assertTrue(StillPracticeFx.glowBurstCount() >= 1,
                    "a correct stroke must fire the glow");
            var positions = StillPracticeFx.glowPositions(player.getUUID());
            helper.assertTrue(!positions.isEmpty(), "glow strokes must be live");
            for (BlockPos glow : positions) {
                helper.assertTrue(glow.equals(cell),
                        "every glow stroke must sit on the raked cell " + cell + ", got " + glow);
            }
            ticks(helper, 40);
            helper.assertTrue(StillPracticeFx.glowPositions(player.getUUID()).isEmpty(),
                    "the glow must fade within its short life");
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** strokes that miss the target emit no glow. */
    @GameTest(maxTicks = 200)
    public void rakeGlowIgnoresMissedStrokes(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                placePhysical(helper, storage, dim, x, 1, z, "STILL_SAND_COURT");
            }
        }
        BlockPos centre = helper.absolutePos(new BlockPos(2, 1, 2));
        ServerPlayer player = playerNear(helper, centre, 2);
        try {
            give(player, "STILL_RAKE");
            helper.assertTrue(click(helper, player, centre) == InteractionResult.SUCCESS,
                    "the rake practice must start");
            StillRake rake = (StillRake) StillPath.SESSIONS.get(player.getUUID()).logic;
            BlockPos cell = helper.absolutePos(new BlockPos(1, 1, 1));
            // a cell already on target clicks past it — a real miss through the
            // same cycle path the keeper drives
            StillRake.writeState(level, cell, rake.targetIndex(cell));
            click(helper, player, cell);
            helper.assertTrue(StillPracticeFx.glowBurstCount() == 0,
                    "a missed stroke must not glow, bursts=" + StillPracticeFx.glowBurstCount());
            helper.assertTrue(StillPracticeFx.glowPositions(player.getUUID()).isEmpty(),
                    "a missed stroke must leave no glow entities");
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** hidden visuals drop live strokes without changing what the practice
     *  itself records. */
    @GameTest(maxTicks = 200)
    public void hiddenVisualsKeepPracticeResults(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos cushion = helper.absolutePos(new BlockPos(4, 1, 4));
        placePhysical(helper, storage, dim, 4, 1, 4, "STILL_CUSHION");
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                placePhysical(helper, storage, dim, x, 1, z, "STILL_SAND_COURT");
            }
        }
        BlockPos centre = helper.absolutePos(new BlockPos(2, 1, 2));
        ServerPlayer sitter = playerNear(helper, cushion, 1);
        ServerPlayer raker = playerNear(helper, centre, 2);
        try {
            helper.assertTrue(click(helper, sitter, cushion) == InteractionResult.SUCCESS,
                    "the sitting must start");
            give(raker, "STILL_RAKE");
            helper.assertTrue(click(helper, raker, centre) == InteractionResult.SUCCESS,
                    "the rake practice must start");
            StillRake rake = (StillRake) StillPath.SESSIONS.get(raker.getUUID()).logic;
            BlockPos cell = helper.absolutePos(new BlockPos(1, 1, 1));
            int strokes = 0;
            while (StillRake.stateIndex(level.getBlockState(cell)) != rake.targetIndex(cell)
                    && strokes++ < 6) {
                click(helper, raker, cell);
            }
            helper.assertTrue(!StillPracticeFx.glowPositions(raker.getUUID()).isEmpty(),
                    "the control stroke must glow");

            StillVisuals.set(storage, sitter.getUUID(), StillVisuals.Visual.SITTING_MOTES, false);
            StillVisuals.set(storage, raker.getUUID(), StillVisuals.Visual.RAKE_GLOW, false);
            StillPracticeFx.clearForSwitch(raker);
            helper.assertTrue(StillPracticeFx.glowPositions(raker.getUUID()).isEmpty(),
                    "hiding the glow must drop live glow strokes");
            int motesBefore = StillPracticeFx.moteCount(sitter.getUUID());
            ticks(helper, 60);
            helper.assertTrue(StillPracticeFx.moteCount(sitter.getUUID()) == motesBefore,
                    "hiding the motes must stop new sitting motes");
            // gameplay continues while hidden: strokes still count
            double before = rake.quality();
            BlockPos other = helper.absolutePos(new BlockPos(3, 1, 3));
            int otherStrokes = 0;
            while (StillRake.stateIndex(level.getBlockState(other)) != rake.targetIndex(other)
                    && otherStrokes++ < 6) {
                click(helper, raker, other);
            }
            helper.assertTrue(StillPracticeFx.glowPositions(raker.getUUID()).isEmpty(),
                    "hidden strokes must not glow");
            helper.assertTrue(rake.quality() > before,
                    "hiding the glow must not change what the rake records");

            StillVisuals.set(storage, sitter.getUUID(), StillVisuals.Visual.SITTING_MOTES, true);
            StillVisuals.set(storage, raker.getUUID(), StillVisuals.Visual.RAKE_GLOW, true);
            ticks(helper, 60);
            helper.assertTrue(StillPracticeFx.moteCount(sitter.getUUID()) > motesBefore,
                    "re-showing must let the motes return");
        } finally {
            cleanup(helper, sitter, raker);
        }
        helper.succeed();
    }
}
