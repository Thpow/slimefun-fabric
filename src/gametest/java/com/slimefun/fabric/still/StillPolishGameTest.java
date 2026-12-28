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
 * Behavioral tests for the polish slice: powered-tool calm drain, the mirror
 * reflect, the unbind light-form, and the rank-13 ascension ceremony — all
 * through the real event and payout paths.
 */
public final class StillPolishGameTest {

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

    private static InteractionResult click(GameTestHelper helper, ServerPlayer player,
            BlockPos absPos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        return UseBlockCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
    }

    /** a powered gadget in a swinging hand drains calm; a plain stick does not */
    @GameTest(maxTicks = 60)
    public void stillPoweredToolDrainsCalm(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer powered = survivalPlayer(helper);
        ServerPlayer plain = survivalPlayer(helper);
        Researches.unlockAll(powered);
        powered.getInventory().setItem(powered.getInventory().getSelectedSlot(),
                SlimefunItems.stack("DURALUMIN_JETPACK", 1));
        // both start calm 100 in isolation: drain is only visible as a difference
        for (int i = 0; i < 3; i++) {
            net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                    .interact(powered, helper.getLevel(), InteractionHand.MAIN_HAND,
                            helper.absolutePos(new BlockPos(1, 1, 1)), Direction.UP);
            net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                    .interact(plain, helper.getLevel(), InteractionHand.MAIN_HAND,
                            helper.absolutePos(new BlockPos(1, 1, 1)), Direction.UP);
            StillSiddhi.tickCalmAndAurasPublic(powered, storage, 1);
            StillSiddhi.tickCalmAndAurasPublic(plain, storage, 1);
        }
        int withGadget = StillSiddhi.calm(powered.getUUID());
        int without = StillSiddhi.calm(plain.getUUID());
        if (withGadget >= without) {
            helper.fail("powered tool use should drain more calm than an empty hand: "
                    + withGadget + " vs " + without);
            return;
        }
        helper.succeed();
    }

    /** a calm rank-8 keeper turns the first projectile back at its shooter */
    @GameTest(maxTicks = 60)
    public void stillMirrorReflectsProjectile(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 8));
        // raise calm through the real recovery path
        for (int i = 0; i < 20; i++) {
            StillSiddhi.tickCalmAndAurasPublic(player, storage, 8);
        }
        if (StillSiddhi.calm(player.getUUID()) <= 50) {
            helper.fail("calm should recover above 50 for the mirror test");
            return;
        }
        var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        snowball.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(snowball);
        var source = player.damageSources().thrown(snowball, null);
        boolean reflected = StillPresence.tryMirrorReflect(player, source);
        if (!reflected) {
            helper.fail("calm rank-8 mirror should reflect the first projectile");
            return;
        }
        // impact handlers discard the original — the reflection is a rebounded copy
        if (!snowball.isRemoved()) {
            helper.fail("the original projectile should be discarded after reflection");
            return;
        }
        boolean copyFliesBack = helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball.class,
                snowball.getBoundingBox().inflate(2.0)).stream()
                .anyMatch(s -> s != snowball && s.getDeltaMovement().z < 0);
        if (!copyFliesBack) {
            helper.fail("a rebounded copy should be flying back");
            return;
        }
        // cooldown: a second projectile inside thirty seconds is not reflected
        var second = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        second.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(second);
        boolean again = StillPresence.tryMirrorReflect(player, player.damageSources().thrown(second, null));
        if (again) {
            helper.fail("mirror cooldown should block the second projectile");
            return;
        }
        helper.succeed();
    }

    /** double-sneak slips a rank-12 keeper into the light form and back */
    @GameTest(maxTicks = 60)
    public void stillUnbindEntersAndLeavesSpectator(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 12));
        // two sneak presses within a second, each with a release between
        var server = helper.getLevel().getServer();
        for (int press = 0; press < 2; press++) {
            player.setShiftKeyDown(true);
            StillPresence.pollSneakEdges(server);
            player.setShiftKeyDown(false);
            StillPresence.pollSneakEdges(server);
        }
        player.setShiftKeyDown(true);
        StillPresence.pollSneakEdges(server);
        if (player.gameMode() != GameType.SPECTATOR) {
            helper.fail("double-sneak should slip the keeper into the light form: "
                    + player.gameMode());
            return;
        }
        // ten seconds pass — the deadline is wall-clock in persistent state
        storage.stillUpdate(player.getUUID(), still ->
                still.putLong("unbindUntil", System.currentTimeMillis() - 1));
        StillPresence.tick(player, storage, 12);
        if (player.gameMode() != GameType.SURVIVAL) {
            helper.fail("the light form should return to the body after ten breaths: "
                    + player.gameMode());
            return;
        }
        helper.succeed();
    }

    /** the rank-13 ascension is a ceremony: offering spent at once, rank at the end */
    @GameTest(maxTicks = 400)
    public void stillAscensionCeremonyGrantsRankAtTheEnd(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        var rank12 = StillData.rank(12);
        var rank13 = StillData.rank(13);
        if (rank12 == null || rank13 == null) {
            helper.fail("ranks 12 and 13 must exist in still data");
            return;
        }
        // consecrated tier-7 Empty Seat with an alms bowl beside it
        BlockPos seat = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos bowl = helper.absolutePos(new BlockPos(4, 2, 2));
        String seatKey = placePhysical(helper, storage, dim, 2, 2, 2, "STILL_STONE_SEAT");
        String bowlKey = placePhysical(helper, storage, dim, 4, 2, 2, "STILL_ALMS_BOWL");
        var seatState = storage.machineState(seatKey);
        seatState.putBoolean("consecrated", true);
        seatState.putInt("tier", 7);
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("rank", 12);
            still.putLong("insight", StillData.rank(13).cost());
            still.putString("seat", seatKey);
        });
        player.setPos(seat.getX() + 0.5, seat.getY() + 1.0, seat.getZ() + 0.5);
        // fill the bowl with the exact renunciation set through real clicks
        for (StillData.RenounceItem cost : rank13.renunciation()) {
            for (int i = 0; i < cost.count(); i++) {
                player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                        SlimefunItems.stack(cost.sfId(), 1));
                click(helper, player, bowl);
            }
        }
        var contents = StillRituals.offerings(storage.machineState(bowlKey));
        java.util.Map<String, Integer> needed = new java.util.HashMap<>();
        for (StillData.RenounceItem cost : rank13.renunciation()) {
            needed.put(cost.sfId(), cost.count());
        }
        if (!contents.equals(needed)) {
            helper.fail("bowl contents " + contents + " != renunciation set " + needed);
            return;
        }
        boolean started = StillRituals.tryRenunciation(player, seat);
        if (!started) {
            helper.fail("the exact offering should start the ascension ceremony");
            return;
        }
        int rankNow = storage.still(player.getUUID()).getIntOr("rank", 0);
        if (rankNow != 12) {
            helper.fail("the rank must wait for the ceremony's end: was " + rankNow);
            return;
        }
        if (storage.still(player.getUUID()).getLongOr("insight", 1) != 0) {
            helper.fail("the insight should be spent at the ceremony's start");
            return;
        }
        // stay at the seat through ten breaths of server seconds
        for (int i = 0; i < 12; i++) {
            player.tickCount += 20;
            StillRituals.tickCeremony(player);
        }
        int rankEnd = storage.still(player.getUUID()).getIntOr("rank", 0);
        if (rankEnd != 13) {
            helper.fail("the finished ceremony should grant rank 13: was " + rankEnd);
            return;
        }
        helper.succeed();
    }
}
