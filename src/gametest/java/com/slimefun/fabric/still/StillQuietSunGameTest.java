package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunItems;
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
 * Behavioral tests for the rank-13 Quiet Sun presentation: the display halo
 * rises through the real activation path ({@link StillSiddhi#tryQuietSun} plus
 * {@link StillQuietSun#poll}, the same passes the server tick runs), follows
 * only the source keeper, reaps on expiry/logout/state loss, and the
 * persisted visual switch hides the cosmetics without ending the sun or its
 * lent passives.
 */
public final class StillQuietSunGameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    /** A real ServerPlayer on an embedded channel — mirrors the harness helper. */
    private static ServerPlayer survivalPlayer(GameTestHelper helper, int x, int z) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "sun-mock"), false);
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
        StillQuietSun.resetForTests();
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    /** Consecrated Empty Seat, the real activation target. */
    private static BlockPos seat(GameTestHelper helper, SlimefunStorage storage, int x, int z) {
        String dim = helper.getLevel().dimension().identifier().toString();
        BlockPos abs = helper.absolutePos(new BlockPos(x, 1, z));
        var def = SlimefunItems.get("STILL_EMPTY_SEAT");
        helper.getLevel().setBlockAndUpdate(abs,
                ((net.minecraft.world.item.BlockItem) def.base()).getBlock().defaultBlockState());
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "STILL_EMPTY_SEAT");
        var state = storage.machineState(dim + ";" + abs.getX() + ";" + abs.getY() + ";" + abs.getZ());
        state.putBoolean("consecrated", true);
        state.putInt("tier", 7);
        return abs;
    }

    private static void activate(GameTestHelper helper, SlimefunStorage storage,
            ServerPlayer keeper, BlockPos seatPos) {
        rank(storage, keeper, 13);
        StillSiddhi.setCalm(keeper.getUUID(), 100);
        if (!StillSiddhi.tryQuietSun(keeper, seatPos)) {
            throw new IllegalStateException("the Empty Seat activation should accept a calm rank-13 keeper");
        }
    }

    private static java.util.List<Display.ItemDisplay> displays(GameTestHelper helper,
            ServerPlayer owner) {
        var box = new AABB(owner.blockPosition()).inflate(10.0);
        return ((ServerLevel) helper.getLevel()).getEntitiesOfClass(
                Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(StillQuietSun.TAG)
                        && entity.entityTags().contains(StillQuietSun.OWNER_TAG + owner.getUUID()));
    }

    /** Activation at the seat raises the 24-mote halo and the disc, persists
     *  the day cooldown and five-minute window, and expiry reaps it all. */
    @GameTest(maxTicks = 200)
    public void quietSunPresentationRisesAndExpires(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            BlockPos seatPos = seat(helper, storage, 4, 4);
            activate(helper, storage, keeper, seatPos);
            var still = storage.still(keeper.getUUID());
            long now = System.currentTimeMillis();
            helper.assertTrue(still.getLongOr("quietSunUntil", 0) > now + 4L * 60 * 1000,
                    "the five-minute window should be persisted");
            helper.assertTrue(now - still.getLongOr("quietSunAt", 0) < 60_000,
                    "the one-use-per-day stamp should be persisted");
            StillQuietSun.poll(server);
            var spawned = displays(helper, keeper);
            helper.assertTrue(spawned.size() == 25,
                    "the halo should be 24 ring motes plus the sun disc, got " + spawned.size());
            helper.assertTrue(spawned.stream().noneMatch(Display.ItemDisplay::shouldBeSaved),
                    "every cosmetic display must refuse world-save persistence");
            double distance = spawned.get(0).position().distanceTo(keeper.position());
            helper.assertTrue(distance < 8.0, "the halo must stand near the keeper: " + distance);
            // bounded and stable: repeated polls never stack more displays
            StillQuietSun.poll(server);
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).size() == 25,
                    "repeated polls must not stack the presentation");
            // expiry reaps every display
            storage.stillUpdate(keeper.getUUID(), s -> s.putLong("quietSunUntil", 0));
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).isEmpty(),
                    "the presentation must die with the Quiet Sun window");
            helper.assertTrue(StillQuietSun.displayCount(keeper.getUUID()) == 0,
                    "no tracked presentation may survive expiry");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** No sun for the unactivated, the under-ranked, or the dead; the borrowed
     *  rank of a guest never gets the halo either. */
    @GameTest(maxTicks = 100)
    public void quietSunPresentationNeedsTheRealSun(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer idle = survivalPlayer(helper, 2, 2);
        ServerPlayer lowRank = survivalPlayer(helper, 4, 4);
        ServerPlayer guest = survivalPlayer(helper, 6, 6);
        try {
            BlockPos seatPos = seat(helper, storage, 8, 8);
            rank(storage, idle, 13);
            StillSiddhi.setCalm(idle.getUUID(), 100);
            // rank 13 without an activation gets nothing
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, idle).isEmpty(),
                    "an unactivated rank-13 keeper must not carry the halo");
            // a rank-12 keeper cannot activate at all
            rank(storage, lowRank, 12);
            StillSiddhi.setCalm(lowRank.getUUID(), 100);
            helper.assertFalse(StillSiddhi.tryQuietSun(lowRank, seatPos),
                    "rank 12 must not activate the Quiet Sun");
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, lowRank).isEmpty(),
                    "an under-ranked keeper must not carry the halo");
            // a guest inside the radius borrows passives, never the halo
            rank(storage, guest, 1);
            StillSiddhi.setCalm(guest.getUUID(), 100);
            storage.stillUpdate(guest.getUUID(), still ->
                    still.putLong("quietSunUntil", System.currentTimeMillis() + 60_000));
            // force the borrowed-passive state without rank 13: quietSunActive
            // rejects it, so no presentation may spawn
            helper.assertFalse(StillSiddhi.quietSunActive(guest, storage),
                    "a rank-1 keeper cannot be the sun's source");
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, guest).isEmpty(),
                    "a borrowed sun window must not raise the halo");
        } finally {
            cleanup(server, idle, lowRank, guest);
        }
        helper.succeed();
    }

    /** Hiding the visual hides the cosmetics while the Quiet Sun keeps lending
     *  the rank 1-9 passives to a guest — the switch never gates gameplay. */
    @GameTest(maxTicks = 200)
    public void quietSunHiddenVisualKeepsTheSun(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        ServerPlayer guest = survivalPlayer(helper, 3, 3);
        try {
            BlockPos seatPos = seat(helper, storage, 4, 4);
            activate(helper, storage, keeper, seatPos);
            rank(storage, guest, 1);
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).size() == 25,
                    "the sun should carry its full presentation before hiding");

            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.QUIET_SUN, false);
            StillQuietSun.clearForSwitch(keeper);
            helper.assertFalse(StillVisuals.on(storage, keeper.getUUID(), StillVisuals.Visual.QUIET_SUN),
                    "the persisted visual switch should be off");
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).isEmpty(),
                    "the hidden visual must hide every cosmetic display");
            helper.assertTrue(StillSiddhi.quietSunActive(keeper, storage),
                    "the visual switch must never end the Quiet Sun itself");
            helper.assertTrue(StillSiddhi.effectiveRank(guest, storage) == 9,
                    "the guest must keep the lent rank 1-9 passives while hidden");
            // hidden keepers stay hidden across more polls
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).isEmpty(),
                    "the presentation must not respawn while hidden");

            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.QUIET_SUN, true);
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).size() == 25,
                    "showing the visual should let the halo rise again");
            helper.assertTrue(StillSiddhi.quietSunActive(keeper, storage),
                    "re-showing must never end the Quiet Sun itself");
        } finally {
            cleanup(server, keeper, guest);
        }
        helper.succeed();
    }

    /** Logout reaps the presentation; a fresh poll cannot resurrect it. */
    @GameTest(maxTicks = 100)
    public void quietSunPresentationDiesOnLogout(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            BlockPos seatPos = seat(helper, storage, 4, 4);
            activate(helper, storage, keeper, seatPos);
            StillQuietSun.poll(server);
            helper.assertTrue(displays(helper, keeper).size() == 25,
                    "the sun should carry its presentation while online");
            server.getPlayerList().remove(keeper);
            StillQuietSun.poll(server);
            helper.assertTrue(StillQuietSun.displayCount(keeper.getUUID()) == 0,
                    "logout must reap the tracked presentation");
            helper.assertTrue(displays(helper, keeper).isEmpty(),
                    "logout must discard every cosmetic display");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }
}
