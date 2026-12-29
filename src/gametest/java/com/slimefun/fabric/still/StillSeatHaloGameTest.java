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
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for the rank-10 sky-seat halo: the four-point nimbus is
 * spawned, wheeled and reaped through {@link StillSeatHalo#tick} — the same
 * per-tick pass the server tick handler runs inside
 * {@link StillPresence#pollSneakEdges} — so the path under test is the real
 * one.
 */
public final class StillSeatHaloGameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    /** A real ServerPlayer on an embedded channel — mirrors the harness helper. */
    private static ServerPlayer survivalPlayer(GameTestHelper helper, int x, int z) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "seat-mock"), false);
        var player = new net.minecraft.server.level.ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        player.setPos(at.getX() + 0.5, at.getY() + 2.0, at.getZ() + 0.5);
        return player;
    }

    private static void cleanup(MinecraftServer server, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            player.setShiftKeyDown(false);
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
        StillSeatHalo.tick(server);
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    /** The real sky-seat condition: sneaking while airborne without flight. */
    private static void seat(ServerPlayer player) {
        player.setShiftKeyDown(true);
        player.setOnGround(false);
        player.getAbilities().flying = false;
    }

    private static java.util.List<Display.ItemDisplay> halo(GameTestHelper helper,
            ServerPlayer owner) {
        return StillSeatHalo.pointsForTest((ServerLevel) helper.getLevel(), owner.getUUID());
    }

    /** A sky-seated rank-10 keeper gets exactly four ring points; a rank-9
     *  neighbour in the same pose and a grounded sneaker get none. */
    @GameTest(maxTicks = 100)
    public void stillSeatHaloOnlyWhileSeated(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        ServerPlayer novice = survivalPlayer(helper, 6, 6);
        ServerPlayer grounded = survivalPlayer(helper, 10, 10);
        try {
            rank(storage, keeper, 10);
            rank(storage, novice, 9);
            rank(storage, grounded, 10);
            seat(keeper);
            seat(novice);
            grounded.setShiftKeyDown(true);
            grounded.setOnGround(true);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4,
                    "a sky-seated rank-10 keeper should carry a four-point halo, got "
                            + halo(helper, keeper).size());
            helper.assertTrue(halo(helper, novice).isEmpty(),
                    "a rank-9 keeper in the same pose must get no halo");
            helper.assertTrue(halo(helper, grounded).isEmpty(),
                    "a sneaker on the ground is not sky-seated");
            var points = halo(helper, keeper);
            for (var point : points) {
                helper.assertFalse(point.shouldBeSaved(),
                        "halo points must never be written to the world save");
                helper.assertTrue(point.entityTags().contains(StillSeatHalo.TAG)
                                && point.entityTags().contains(
                                        StillSeatHalo.OWNER_TAG + keeper.getUUID()),
                        "each halo point must carry the keeper's tag");
            }
            // the ring's heart sits behind the head, at head height
            Vec3 centre = points.stream().map(Display.ItemDisplay::position)
                    .reduce(Vec3.ZERO, Vec3::add).scale(1.0 / points.size());
            double yaw = Math.toRadians(keeper.getYRot());
            Vec3 toCentre = centre.subtract(keeper.position());
            double forwardDot = toCentre.x * -Math.sin(yaw) + toCentre.z * Math.cos(yaw);
            helper.assertTrue(forwardDot < 0,
                    "the nimbus must sit behind the head, dot " + forwardDot);
            helper.assertTrue(centre.y > keeper.getY() + 1.0 && centre.y < keeper.getY() + 2.2,
                    "the nimbus must sit at head height, y-offset "
                            + (centre.y - keeper.getY()));
            // repeated ticks never stack
            StillSeatHalo.tick(server);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4,
                    "repeated ticks must not stack halo points");
        } finally {
            cleanup(server, keeper, novice, grounded);
        }
        helper.succeed();
    }

    /** The ring slowly wheels: a few ticks move every point along the circle. */
    @GameTest(maxTicks = 100)
    public void stillSeatHaloSlowlyRotates(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 10);
            seat(keeper);
            StillSeatHalo.tick(server);
            var point = halo(helper, keeper).get(0);
            Vec3 before = point.position();
            keeper.tickCount += 20;
            StillSeatHalo.tick(server);
            helper.assertTrue(point.position().distanceTo(before) > 0.05,
                    "the halo must wheel slowly, the point did not move");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** Standing, touching ground, logout and rank loss all reap the nimbus. */
    @GameTest(maxTicks = 100)
    public void stillSeatHaloReapedOnUnseatAndLogout(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 10);
            seat(keeper);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4, "halo must appear");

            keeper.setShiftKeyDown(false);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "standing (releasing sneak) must reap the halo");

            seat(keeper);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4,
                    "re-seating must restore the halo");
            keeper.setOnGround(true);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "touching ground must reap the halo");

            seat(keeper);
            StillSeatHalo.tick(server);
            rank(storage, keeper, 9);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "rank loss must reap the halo");

            rank(storage, keeper, 10);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4,
                    "a still-seated rank-10 keeper keeps the halo");
            server.getPlayerList().remove(keeper);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "logout must discard every halo point");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** The HALO switch hides the nimbus only: the sky-seat and its personal
     *  dawn continue through the real presence tick. */
    @GameTest(maxTicks = 100)
    public void stillSeatHaloSwitchHidesCosmeticsOnly(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 10);
            seat(keeper);
            StillSeatHalo.tick(server);
            StillPresence.tick(keeper, storage, 10);
            helper.assertTrue(halo(helper, keeper).size() == 4, "halo must appear");
            helper.assertTrue(StillPresence.isSkySeated(keeper.getUUID()),
                    "the presence layer must hold the sky-seat");

            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.HALO, false);
            StillVisuals.clearLive(keeper, StillVisuals.Visual.HALO);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "hiding HALO must discard the live nimbus");
            StillPresence.tick(keeper, storage, 10);
            helper.assertTrue(StillPresence.isSkySeated(keeper.getUUID()),
                    "the hidden halo must not end the sky-seat or its personal sky");
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).isEmpty(),
                    "the nimbus must stay hidden while switched off");

            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.HALO, true);
            StillSeatHalo.tick(server);
            helper.assertTrue(halo(helper, keeper).size() == 4,
                    "re-showing must restore exactly four points");
        } finally {
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.HALO, true);
            cleanup(server, keeper);
        }
        helper.succeed();
    }
}
