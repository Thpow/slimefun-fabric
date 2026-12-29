package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

/**
 * Behavioral tests for the rank-3 Tend lean flourish: a real successful tend
 * spawns bounded non-persistent block-display overlays tilted toward the
 * keeper, refused and cap-exhausted clicks spawn none, expiry/logout/switch-off
 * reap them, and the daily tend counting underneath is untouched. Tends are
 * driven through {@link StillSiddhi#tend} — the same method the use-block
 * callback invokes — never a stub.
 */
public final class StillLeanGameTest {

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

    private static void cleanup(GameTestHelper helper, ServerPlayer... players) {
        var server = helper.getLevel().getServer();
        for (ServerPlayer player : players) {
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
        }
        StillLean.poll(server);
        StillLean.resetForTests();
    }

    private static void poll(GameTestHelper helper, int times) {
        for (int i = 0; i < times; i++) {
            StillLean.poll(helper.getLevel().getServer());
        }
    }

    /** Plants a young wheat crop (a real bonemealable) on farmland. */
    private static BlockPos plant(GameTestHelper helper, int x, int z) {
        ServerLevel level = helper.getLevel();
        BlockPos soil = helper.absolutePos(new BlockPos(x, 0, z));
        BlockPos crop = helper.absolutePos(new BlockPos(x, 1, z));
        level.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState());
        return crop;
    }

    /** A successful empty-hand tend leans a bounded cluster of tagged,
     *  non-persistent overlays toward the keeper and still counts the day. */
    @GameTest(maxTicks = 120)
    public void tendLeansPlantsTowardKeeper(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLean.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 3);
        try {
            BlockPos tended = plant(helper, 3, 3);
            plant(helper, 5, 3);
            // stand due east of the tended crop so the lean direction is known
            player.setPos(tended.getX() + 2.5, tended.getY(), tended.getZ() + 0.5);

            if (!StillSiddhi.tend(player, helper.getLevel(), tended)) {
                helper.fail("a rank-3 empty-hand tend on a young crop must succeed");
                return;
            }
            if (storage.still(player.getUUID()).getIntOr("tendedToday", 0) != 1) {
                helper.fail("the tend must still count toward the thirty-a-day budget");
                return;
            }
            var leans = StillLean.leansForTest(player.getUUID());
            if (leans.isEmpty()) {
                helper.fail("a real tend must lean the garden plants");
                return;
            }
            if (leans.size() > 8) {
                helper.fail("the lean cluster must stay bounded, got " + leans.size());
                return;
            }
            for (var display : leans) {
                if (!display.entityTags().contains(StillLean.TAG)
                        || !display.entityTags().contains(StillLean.OWNER_TAG + player.getUUID())) {
                    helper.fail("lean displays must be tagged with their owning keeper");
                    return;
                }
                if (display.shouldBeSaved()) {
                    helper.fail("lean displays must never be written into the world save");
                    return;
                }
            }
            // the tended plant's overlay tilts toward the keeper: rotate its up
            // vector by the display's left rotation and compare directions
            var tilt = StillLean.leanTiltsForTest(player.getUUID()).get(0);
            Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);
            tilt.transform(up);
            double dx = player.getX() - (tended.getX() + 0.5);
            double dz = player.getZ() - (tended.getZ() + 0.5);
            double len = Math.sqrt(dx * dx + dz * dz);
            double dot = up.x * (dx / len) + up.z * (dz / len);
            if (dot <= 0.0) {
                helper.fail("the lean must tilt toward the keeper, dot=" + dot);
                return;
            }
            // growth and counting precede cosmetics; the block itself stays put
            if (!helper.getLevel().getBlockState(tended).is(Blocks.WHEAT)) {
                helper.fail("the lean must never replace the real plant block");
                return;
            }
        } finally {
            cleanup(helper, player);
        }
        helper.succeed();
    }

    /** Refused and cap-exhausted clicks spawn no lean, while the cap still
     *  lets the tend consume the click and report the tired-hands line. */
    @GameTest(maxTicks = 120)
    public void noLeanOnRefusedOrCappedTend(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLean.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer novice = survivalPlayer(helper);
        ServerPlayer tired = survivalPlayer(helper);
        rank(storage, novice, 2);
        rank(storage, tired, 3);
        try {
            BlockPos first = plant(helper, 3, 3);
            BlockPos second = plant(helper, 6, 3);
            playerNear(novice, first);
            if (StillSiddhi.tend(novice, helper.getLevel(), first)) {
                helper.fail("a rank-2 keeper must not tend");
                return;
            }
            if (StillLean.leanCount(novice.getUUID()) != 0) {
                helper.fail("a refused tend must lean nothing");
                return;
            }
            storage.stillUpdate(tired.getUUID(), still -> {
                still.putInt("tendedToday", 30);
                still.putInt("tendDay", StillPath.dayOf(helper.getLevel()));
            });
            playerNear(tired, second);
            if (!StillSiddhi.tend(tired, helper.getLevel(), second)) {
                helper.fail("a capped tend still owns the click");
                return;
            }
            if (StillLean.leanCount(tired.getUUID()) != 0) {
                helper.fail("a cap-exhausted tend must lean nothing");
                return;
            }
            if (storage.still(tired.getUUID()).getIntOr("tendedToday", 0) != 30) {
                helper.fail("a capped tend must not spend another tend");
                return;
            }
        } finally {
            cleanup(helper, novice, tired);
        }
        helper.succeed();
    }

    private static void playerNear(ServerPlayer player, BlockPos plant) {
        player.setPos(plant.getX() + 1.5, plant.getY(), plant.getZ() + 0.5);
    }

    /** Leans expire on their own, the siddhi switch hides them immediately
     *  without touching tend gameplay, and logout reaps the leftovers. */
    @GameTest(maxTicks = 160)
    public void leanExpiresSwitchOffAndLogoutReap(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillLean.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 3);
        try {
            BlockPos tended = plant(helper, 3, 3);
            playerNear(player, tended);

            // hidden switch: tend still works and counts, but leans nothing
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LEAN, false);
            if (!StillSiddhi.tend(player, helper.getLevel(), tended)) {
                helper.fail("a hidden lean must not disable the tend itself");
                return;
            }
            if (StillLean.leanCount(player.getUUID()) != 0) {
                helper.fail("a hidden lean must spawn no displays");
                return;
            }
            if (storage.still(player.getUUID()).getIntOr("tendedToday", 0) != 1) {
                helper.fail("hiding the flourish must not change tend counting");
                return;
            }

            // shown again: the next tend leans, then expires inside its budget
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LEAN, true);
            // replant: a successful tend may have grown the crop to full age,
            // which is then no longer a valid tend target
            helper.getLevel().setBlockAndUpdate(tended, Blocks.WHEAT.defaultBlockState());
            if (!StillSiddhi.tend(player, helper.getLevel(), tended)) {
                helper.fail("re-shown tend must succeed");
                return;
            }
            if (StillLean.leanCount(player.getUUID()) == 0) {
                helper.fail("re-showing must restore the lean");
                return;
            }
            poll(helper, 70); // past the three-second life plus margin
            if (StillLean.leanCount(player.getUUID()) != 0) {
                helper.fail("leans must expire on their own");
                return;
            }

            // switch-off clears a live cluster at once
            helper.getLevel().setBlockAndUpdate(tended, Blocks.WHEAT.defaultBlockState());
            StillSiddhi.tend(player, helper.getLevel(), tended);
            if (StillLean.leanCount(player.getUUID()) == 0) {
                helper.fail("third tend must lean again");
                return;
            }
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LEAN, false);
            StillVisuals.clearLive(player, StillVisuals.Visual.LEAN);
            if (StillLean.leanCount(player.getUUID()) != 0) {
                helper.fail("switch-off must discard live leans immediately");
                return;
            }

            // logout reaps anything still live
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LEAN, true);
            helper.getLevel().setBlockAndUpdate(tended, Blocks.WHEAT.defaultBlockState());
            StillSiddhi.tend(player, helper.getLevel(), tended);
            var leftovers = StillLean.leansForTest(player.getUUID());
            helper.getLevel().getServer().getPlayerList().remove(player);
            poll(helper, 1);
            if (StillLean.leanCount(player.getUUID()) != 0
                    || leftovers.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
                helper.fail("logout must reap the keeper's leans");
                return;
            }
        } finally {
            StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.LEAN, true);
            cleanup(helper, player);
        }
        helper.succeed();
    }
}
