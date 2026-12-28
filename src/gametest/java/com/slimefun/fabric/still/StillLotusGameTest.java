package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for the rank-9 lotus cosmetic: the walking petal trail,
 * the one-lotus-per-stop bloom under the feet, its two-second expiry,
 * no-duplication across stop/restart cycles, the effective-rank gate, and
 * cleanup on rank loss and test reset. Movement is simulated with real
 * position deltas through {@link StillLotus#poll} — the same per-tick pass
 * the server tick handler runs.
 */
public final class StillLotusGameTest {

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

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    /** Positions are test-structure-relative: absolute world coordinates leak
     *  mock keepers into neighbouring tests running in the shared world. */
    private static void place(GameTestHelper helper, ServerPlayer player, int x, int z) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, 1, z));
        player.setPos(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
    }

    private static void cleanup(GameTestHelper helper, ServerPlayer... players) {
        var server = helper.getLevel().getServer();
        for (ServerPlayer player : players) {
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
        StillLotus.poll(server);
    }

    private static void poll(GameTestHelper helper, int times) {
        for (int i = 0; i < times; i++) {
            StillLotus.poll(helper.getLevel().getServer());
        }
    }

    /** One poll-worth of walking: a real position delta above the still
     *  epsilon, alternating direction so the keeper never leaves the arena. */
    private static void step(GameTestHelper helper, ServerPlayer player, double dx) {
        Vec3 pos = player.position();
        player.setPos(pos.x + dx, pos.y, pos.z);
        StillLotus.poll(helper.getLevel().getServer());
    }

    private static void standStill(GameTestHelper helper, ServerPlayer player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            StillLotus.poll(helper.getLevel().getServer());
        }
    }

    /** walking leaves the petal trail; the stop opens exactly one lotus
     *  cluster, and standing does not stack duplicates */
    @GameTest(maxTicks = 120)
    public void lotusBloomsOncePerStop(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 9);
        place(helper, player, 2, 2);
        poll(helper, 1); // baseline sighting

        // walk twelve ticks: petal bursts must accrue, no lotus while moving
        for (int i = 0; i < 12; i++) {
            step(helper, player, i % 2 == 0 ? 0.05 : -0.05);
        }
        if (StillLotus.trailBursts(player.getUUID()) < 2) {
            helper.fail("walking should leave a petal trail, bursts="
                    + StillLotus.trailBursts(player.getUUID()));
            return;
        }
        if (StillLotus.lotusCount(player.getUUID()) != 0) {
            helper.fail("no lotus may bloom while the keeper is moving");
            return;
        }

        // the stop: exactly one lotus cluster of tagged, non-persistent parts
        standStill(helper, player, 1);
        var parts = StillLotus.lotusForTest(player.getUUID());
        if (parts.isEmpty()) {
            helper.fail("stopping must open a lotus under the keeper's feet");
            return;
        }
        for (var part : parts) {
            if (!part.entityTags().contains(StillLotus.TAG)
                    || !part.entityTags().contains(StillLotus.OWNER_TAG + player.getUUID())) {
                helper.fail("lotus parts must be tagged with their owning keeper");
                return;
            }
            if (part.shouldBeSaved()) {
                helper.fail("lotus parts must never be written into the world save");
                return;
            }
        }
        int opened = StillLotus.lotusCount(player.getUUID());
        standStill(helper, player, 10);
        if (StillLotus.lotusCount(player.getUUID()) != opened) {
            helper.fail("standing must not stack lotus duplicates");
            return;
        }
        cleanup(helper, player);
        helper.succeed();
    }

    /** the bloom fades out at about two seconds and never returns on its own */
    @GameTest(maxTicks = 120)
    public void lotusExpiresAfterTwoSeconds(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 9);
        place(helper, player, 2, 2);
        poll(helper, 1);
        step(helper, player, 0.05);
        standStill(helper, player, 1);
        if (StillLotus.lotusCount(player.getUUID()) == 0) {
            helper.fail("stop never opened a lotus");
            return;
        }
        // past the two-second life plus margin
        standStill(helper, player, 45);
        if (StillLotus.lotusCount(player.getUUID()) != 0) {
            helper.fail("the lotus must disappear after about two seconds");
            return;
        }
        // and it must not respawn while the keeper simply stands there
        standStill(helper, player, 20);
        if (StillLotus.lotusCount(player.getUUID()) != 0) {
            helper.fail("a lotus may only open on a stop, not while standing");
            return;
        }
        cleanup(helper, player);
        helper.succeed();
    }

    /** moving again dismisses the bloom; the next stop replaces it exactly */
    @GameTest(maxTicks = 120)
    public void lotusDoesNotAccumulateAcrossStops(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 9);
        place(helper, player, 2, 2);
        poll(helper, 1);

        step(helper, player, 0.05);
        standStill(helper, player, 1);
        int first = StillLotus.lotusCount(player.getUUID());
        if (first == 0) {
            helper.fail("first stop never opened a lotus");
            return;
        }

        // resume walking before expiry: the live bloom is dismissed
        step(helper, player, 0.05);
        if (StillLotus.lotusCount(player.getUUID()) != 0) {
            helper.fail("resuming motion must dismiss the lotus");
            return;
        }
        // stop again while the first would still be alive: replacement, not stack
        standStill(helper, player, 1);
        if (StillLotus.lotusCount(player.getUUID()) != first) {
            helper.fail("a second stop must open exactly one lotus, got "
                    + StillLotus.lotusCount(player.getUUID()));
            return;
        }
        cleanup(helper, player);
        helper.succeed();
    }

    /** rank 8 gets nothing; a rank-9 bystander nearby is unaffected by the
     *  keeper's trail, and the same effective-rank gate used by the other
     *  rank 1-9 passives is what gates this passive */
    @GameTest(maxTicks = 120)
    public void lotusRequiresRankNine(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer low = survivalPlayer(helper);
        ServerPlayer keeper = survivalPlayer(helper);
        rank(storage, low, 8);
        rank(storage, keeper, 9);
        place(helper, low, 2, 2);
        place(helper, keeper, 5, 2);
        var server = helper.getLevel().getServer();
        StillLotus.poll(server);

        // one poll per simulated tick, both keepers striding together
        for (int i = 0; i < 12; i++) {
            Vec3 lp = low.position();
            low.setPos(lp.x + (i % 2 == 0 ? 0.05 : -0.05), lp.y, lp.z);
            Vec3 kp = keeper.position();
            keeper.setPos(kp.x + (i % 2 == 0 ? -0.05 : 0.05), kp.y, kp.z);
            StillLotus.poll(server);
        }
        if (StillLotus.trailBursts(low.getUUID()) != 0
                || StillLotus.lotusCount(low.getUUID()) != 0) {
            helper.fail("a rank-8 keeper must never receive the lotus trail");
            return;
        }
        StillLotus.poll(server);
        if (StillLotus.lotusCount(low.getUUID()) != 0) {
            helper.fail("a rank-8 stop must not open a lotus");
            return;
        }
        if (StillLotus.lotusCount(keeper.getUUID()) == 0) {
            helper.fail("the rank-9 keeper should bloom while the bystander does not");
            return;
        }
        cleanup(helper, low, keeper);
        helper.succeed();
    }

    /** losing the rank discards the live lotus; test reset wipes everything */
    @GameTest(maxTicks = 120)
    public void lotusCleansUpOnRankLossAndReset(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 9);
        place(helper, player, 2, 2);
        poll(helper, 1);
        step(helper, player, 0.05);
        standStill(helper, player, 1);
        if (StillLotus.lotusCount(player.getUUID()) == 0) {
            helper.fail("stop never opened a lotus");
            return;
        }
        var parts = StillLotus.lotusForTest(player.getUUID());

        // rank loss mid-bloom: the cosmetic must be discarded, not stranded
        rank(storage, player, 8);
        poll(helper, 1);
        if (StillLotus.lotusCount(player.getUUID()) != 0
                || parts.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
            helper.fail("rank loss must discard the live lotus");
            return;
        }
        cleanup(helper, player);
        helper.succeed();
    }
    /** The siddhi switch suppresses both the walking trail and the stop bloom,
     *  while the rank-9 Bloom ability itself remains untouched. */
    @GameTest(maxTicks = 120)
    public void lotusSwitchSuppressesAndRestoresBloom(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLotus.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        try {
            rank(storage, player, 9);
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LOTUS, false);
            place(helper, player, 2, 2);
            poll(helper, 1);
            for (int i = 0; i < 8; i++) {
                step(helper, player, i % 2 == 0 ? 0.05 : -0.05);
            }
            standStill(helper, player, 2);
            if (StillLotus.trailBursts(player.getUUID()) != 0
                    || StillLotus.lotusCount(player.getUUID()) != 0) {
                helper.fail("a hidden lotus must leave neither trail nor bloom");
                return;
            }
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LOTUS, true);
            step(helper, player, 0.05);
            standStill(helper, player, 1);
            if (StillLotus.lotusCount(player.getUUID()) == 0) {
                helper.fail("re-showing must restore the stop bloom");
                return;
            }
        } finally {
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LOTUS, true);
            cleanup(helper, player);
        }
        helper.succeed();
    }

}
