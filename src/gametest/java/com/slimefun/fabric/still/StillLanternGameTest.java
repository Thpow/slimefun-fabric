package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/**
 * Behavioral tests for the rank-5 shoulder lantern: the entity spawns, follows
 * and is reaped through {@link StillLantern#tick}, the same pass the server
 * tick handler runs, so the path under test is the real one.
 */
public final class StillLanternGameTest {

    private static void init() {
        StillPath.ensureInitialized();
    }

    /** A real ServerPlayer on an embedded channel — mirrors the harness helper. */
    private static ServerPlayer survivalPlayer(GameTestHelper helper, int x, int z) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "lantern-mock"), false);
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
        StillLantern.tick(server);
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }

    private static int lanterns(GameTestHelper helper, ServerPlayer owner) {
        return lanternsInBox(helper, owner).size();
    }

    private static java.util.List<Display.ItemDisplay> lanternsInBox(GameTestHelper helper, ServerPlayer owner) {
        var box = new AABB(owner.blockPosition()).inflate(8.0);
        return ((ServerLevel) helper.getLevel()).getEntitiesOfClass(
                Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(StillLantern.TAG)
                        && entity.entityTags().contains(StillLantern.OWNER_TAG + owner.getUUID()));
    }

    private static Display.ItemDisplay theLantern(GameTestHelper helper, ServerPlayer owner) {
        var found = lanternsInBox(helper, owner);
        return found.isEmpty() ? null : found.get(0);
    }

    /** A calm rank-5 keeper gets exactly one lantern; a rank-4 neighbour none. */
    @GameTest(maxTicks = 100)
    public void stillLanternFollowsRankFive(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        ServerPlayer novice = survivalPlayer(helper, 6, 6);
        try {
            rank(storage, keeper, 5);
            rank(storage, novice, 4);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1,
                    "exactly one lantern should orbit the rank-5 keeper, got " + lanterns(helper, keeper));
            helper.assertTrue(lanterns(helper, novice) == 0,
                    "the rank-4 neighbour must not receive a lantern");
            var display = theLantern(helper, keeper);
            helper.assertTrue(display != null, "the lantern must be an item display");
            helper.assertFalse(display.shouldBeSaved(), "the cosmetic lantern must never be written to the world save");
            helper.assertTrue(display.position().distanceTo(keeper.position()) < 2.5,
                    "the lantern must hug the keeper's shoulder, distance "
                            + display.position().distanceTo(keeper.position()));
            // still exactly one after more ticks — no stacking
            StillLantern.tick(server);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1, "repeated ticks must not stack lanterns");
            // and it orbits: two ticks apart land at different positions
            var first = display.position();
            keeper.tickCount += 5;
            StillLantern.tick(server);
            helper.assertTrue(display.position().distanceTo(first) > 0.05,
                    "the lantern must keep orbiting, it did not move");
        } finally {
            cleanup(server, keeper, novice);
        }
        helper.succeed();
    }

    /** Quiet Sun lends the rank 1-9 passives, so the aura's visual appears too. */
    @GameTest(maxTicks = 100)
    public void stillLanternFollowsQuietSunPassive(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        ServerPlayer sun = survivalPlayer(helper, 4, 4);
        try {
            rank(storage, keeper, 1);
            rank(storage, sun, 13);
            storage.stillUpdate(sun.getUUID(), still ->
                    still.putLong("quietSunUntil", System.currentTimeMillis() + 60_000));
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1,
                    "a keeper inside the Quiet Sun should carry the shared passive lantern");

            storage.stillUpdate(sun.getUUID(), still -> still.putLong("quietSunUntil", 0));
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0,
                    "the borrowed passive lantern must disappear when the Quiet Sun ends");
        } finally {
            cleanup(server, keeper, sun);
        }
        helper.succeed();
    }

    /** Calm loss removes the lantern; rank loss removes it too. */
    @GameTest(maxTicks = 100)
    public void stillLanternDiesWithAura(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 5);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1, "lantern must appear while calm at rank 5");

            StillSiddhi.setCalm(keeper.getUUID(), 30);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0,
                    "losing the calm aura must reap the lantern");

            StillSiddhi.setCalm(keeper.getUUID(), 80);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1, "regaining calm must return the lantern");

            rank(storage, keeper, 4);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0, "rank loss must reap the lantern");
            helper.assertTrue(StillLantern.trackedTier(keeper.getUUID()) == -1,
                    "the live table must forget the keeper");
        } finally {
            StillSiddhi.setCalm(keeper.getUUID(), 60);
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** Logout-equivalent removal reaps the entity from the world. */
    @GameTest(maxTicks = 100)
    public void stillLanternReapedOnLogout(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 6);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1, "lantern must appear");
            server.getPlayerList().remove(keeper);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0,
                    "removing the player must discard the orbiting display");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }

    /** The lantern's item follows the keeper's consecrated sanctuary tier. */
    @GameTest(maxTicks = 100)
    public void stillLanternVariesBySanctuaryTier(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 5);
            StillLantern.tick(server);
            var display = theLantern(helper, keeper);
            helper.assertTrue(display != null, "lantern must appear");
            helper.assertTrue(display.getSlot(0).get().getItem() == Items.LANTERN,
                    "no consecrated seat must show the plain lantern, got "
                            + display.getSlot(0).get().getItem());

            // consecrate a tier-3 seat for this keeper
            String dim = helper.getLevel().dimension().identifier().toString();
            BlockPos seat = helper.absolutePos(new BlockPos(6, 1, 6));
            String key = StillSanctuary.keyOf(dim, seat);
            var state = storage.machineState(key);
            state.putBoolean("consecrated", true);
            state.putInt("tier", 3);
            storage.touchMachines();
            storage.stillUpdate(keeper.getUUID(), still -> still.putString("seat", key));

            StillLantern.tick(server);
            helper.assertTrue(StillLantern.trackedTier(keeper.getUUID()) == 3,
                    "the lantern must notice the tier-3 seat");
            var t3 = theLantern(helper, keeper);
            helper.assertTrue(t3 != null && t3.getSlot(0).get().getItem() == Items.VERDANT_FROGLIGHT,
                    "tier 3 must carry the verdant light, got "
                            + (t3 == null ? "none" : t3.getSlot(0).get().getItem()));
            helper.assertTrue(lanterns(helper, keeper) == 1, "the tier swap must not leave a duplicate");

            // upgrading the seat swaps the carried light again
            state.putInt("tier", 5);
            storage.touchMachines();
            StillLantern.tick(server);
            var t5 = theLantern(helper, keeper);
            helper.assertTrue(t5 != null && t5.getSlot(0).get().getItem() == Items.PEARLESCENT_FROGLIGHT,
                    "tier 5 must carry the pearlescent light");
            helper.assertTrue(lanterns(helper, keeper) == 1, "still exactly one lantern after the swap");
        } finally {
            cleanup(server, keeper);
        }
        helper.succeed();
    }
    /** The siddhi switch hides only the carried light: the aura remains governed
     *  by rank and calm, and re-showing restores the same single lantern. */
    @GameTest(maxTicks = 100)
    public void lanternSwitchSuppressesAndRestoresDisplay(GameTestHelper helper) {
        init();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer keeper = survivalPlayer(helper, 2, 2);
        try {
            rank(storage, keeper, 5);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1, "lantern must appear before hiding it");
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.LANTERN, false);
            StillVisuals.clearLive(keeper, StillVisuals.Visual.LANTERN);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0,
                    "hiding the lantern must discard its live display");
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 0,
                    "the hidden lantern must stay hidden on later ticks");
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.LANTERN, true);
            StillLantern.tick(server);
            helper.assertTrue(lanterns(helper, keeper) == 1,
                    "re-showing must restore exactly one lantern");
        } finally {
            StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.LANTERN, true);
            cleanup(server, keeper);
        }
        helper.succeed();
    }

}
