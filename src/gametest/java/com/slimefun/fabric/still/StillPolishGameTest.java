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

    private static InteractionResult placeBlockItem(ServerPlayer player, String id,
            BlockPos support, Direction face) {
        var stack = SlimefunItems.stack(id);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support), face, support, false);
        return ((net.minecraft.world.item.BlockItem) stack.getItem()).place(
                new net.minecraft.world.item.context.BlockPlaceContext(
                        player, InteractionHand.MAIN_HAND, stack, hit));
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

    /** the mirror flash fires exactly once per real reflection — never on the
     *  cooldown refusal — and its displays reap themselves within the budget */
    @GameTest(maxTicks = 80)
    public void stillMirrorFlashSpawnsOncePerReflection(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillMirrorFx.resetForTests();
        var server = helper.getLevel().getServer();
        var storage = SlimefunStorage.get(server);
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 8));
        StillSiddhi.setCalm(player.getUUID(), 80);
        var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        snowball.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(snowball);
        boolean reflected = StillPresence.tryMirrorReflect(
                player, player.damageSources().thrown(snowball, null));
        if (!reflected) {
            helper.fail("calm rank-8 mirror should reflect the first projectile");
            return;
        }
        if (StillMirrorFx.flashCount(player.getUUID()) != 1) {
            helper.fail("one reflection should spawn exactly one flash: "
                    + StillMirrorFx.flashCount(player.getUUID()));
            return;
        }
        if (StillMirrorFx.liveCount(player.getUUID()) != 3) {
            helper.fail("the flash should be a disc plus two eye motes: "
                    + StillMirrorFx.liveCount(player.getUUID()));
            return;
        }
        // the cooldown refusal must not add a second presentation
        var second = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        second.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(second);
        boolean again = StillPresence.tryMirrorReflect(player, player.damageSources().thrown(second, null));
        if (again || StillMirrorFx.flashCount(player.getUUID()) != 1) {
            helper.fail("a refused reflection must not spawn another flash");
            return;
        }
        // the finite effect reaps every display inside its twelve-tick life
        for (int i = 0; i < 40; i++) {
            StillMirrorFx.tick(server);
        }
        if (StillMirrorFx.liveCount(player.getUUID()) != 0) {
            helper.fail("the mirror flash should reap itself: "
                    + StillMirrorFx.liveCount(player.getUUID()) + " displays left");
            return;
        }
        helper.succeed();
    }

    /** no flash without rank or calm, and the switch hides cosmetics only */
    @GameTest(maxTicks = 60)
    public void stillMirrorFlashNeedsRankAndCalm(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillMirrorFx.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer unranked = survivalPlayer(helper);
        ServerPlayer incalm = survivalPlayer(helper);
        Researches.unlockAll(unranked);
        Researches.unlockAll(incalm);
        StillSiddhi.setCalm(unranked.getUUID(), 80);
        storage.stillUpdate(incalm.getUUID(), still -> still.putInt("rank", 8));
        StillSiddhi.setCalm(incalm.getUUID(), 10);
        for (ServerPlayer p : java.util.List.of(unranked, incalm)) {
            var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                    helper.getLevel(), p, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
            snowball.setDeltaMovement(0.0, 0.0, 1.0);
            helper.getLevel().addFreshEntity(snowball);
            boolean reflected = StillPresence.tryMirrorReflect(p, p.damageSources().thrown(snowball, null));
            if (reflected || StillMirrorFx.flashCount(p.getUUID()) != 0
                    || StillMirrorFx.liveCount(p.getUUID()) != 0) {
                helper.fail("no flash without the rank-and-calm gate: " + p.getName().getString());
                return;
            }
        }
        // the persisted switch hides only the presentation: a hidden keeper
        // still reflects the projectile, and re-showing restores the flash
        ServerPlayer keeper = survivalPlayer(helper);
        Researches.unlockAll(keeper);
        storage.stillUpdate(keeper.getUUID(), still -> still.putInt("rank", 8));
        StillSiddhi.setCalm(keeper.getUUID(), 80);
        var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), keeper, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        snowball.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(snowball);
        if (!StillPresence.tryMirrorReflect(keeper, keeper.damageSources().thrown(snowball, null))
                || StillMirrorFx.liveCount(keeper.getUUID()) == 0) {
            helper.fail("a live flash is needed before the switch can be tested");
            return;
        }
        StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.MIRROR, false);
        StillMirrorFx.clearForSwitch(keeper);
        if (StillMirrorFx.liveCount(keeper.getUUID()) != 0) {
            helper.fail("hiding the mirror visual should discard the live flash");
            return;
        }
        StillPresence.clearMirrorCooldown(keeper.getUUID());
        var hiddenShot = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), keeper, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        hiddenShot.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(hiddenShot);
        if (!StillPresence.tryMirrorReflect(keeper, keeper.damageSources().thrown(hiddenShot, null))) {
            helper.fail("hiding the mirror visual must not disable the reflection itself");
            return;
        }
        if (StillMirrorFx.flashCount(keeper.getUUID()) != 1
                || StillMirrorFx.liveCount(keeper.getUUID()) != 0) {
            helper.fail("a hidden keeper must reflect without a flash");
            return;
        }
        StillVisuals.set(storage, keeper.getUUID(), StillVisuals.Visual.MIRROR, true);
        StillPresence.clearMirrorCooldown(keeper.getUUID());
        var shownShot = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                helper.getLevel(), keeper, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SNOWBALL));
        shownShot.setDeltaMovement(0.0, 0.0, 1.0);
        helper.getLevel().addFreshEntity(shownShot);
        if (!StillPresence.tryMirrorReflect(keeper, keeper.damageSources().thrown(shownShot, null))
                || StillMirrorFx.liveCount(keeper.getUUID()) == 0) {
            helper.fail("re-showing the mirror visual should restore the flash");
            return;
        }
        StillMirrorFx.clear();
        if (StillMirrorFx.liveCount(keeper.getUUID()) != 0) {
            helper.fail("clear should discard every cosmetic entity");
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
        // while the body is set down, exactly one bounded column of motes
        // stands in its place — tagged, owned and never written to the save
        var motes = StillUnbindVisuals.motesForTest(player.getUUID());
        if (motes.size() != StillUnbindVisuals.MOTES) {
            helper.fail("the light form should stand as exactly one column of "
                    + StillUnbindVisuals.MOTES + " motes, was " + motes.size());
            return;
        }
        for (var mote : motes) {
            if (!mote.entityTags().contains(StillUnbindVisuals.TAG)
                    || !mote.entityTags().contains(StillUnbindVisuals.OWNER_TAG + player.getUUID())
                    || mote.shouldBeSaved()) {
                helper.fail("a mote must be tagged, owned by the keeper and unsavable");
                return;
            }
        }
        // the column follows the drifting form each tick
        player.setPos(player.getX() + 3.0, player.getY(), player.getZ() + 2.0);
        StillPresence.pollSneakEdges(server);
        var drifted = StillUnbindVisuals.motesForTest(player.getUUID());
        if (drifted.size() != StillUnbindVisuals.MOTES
                || Math.abs(drifted.get(0).getX() - player.getX()) > 1.0) {
            helper.fail("the mote column should follow the drifting form");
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
        if (StillUnbindVisuals.moteCount(player.getUUID()) != 0) {
            helper.fail("the mote column should vanish with the return");
            return;
        }
        helper.succeed();
    }

    /** unranked keepers and cooldown get no form and no motes; the switch and
     *  cleanup remove live cosmetics without touching the ability */
    @GameTest(maxTicks = 60)
    public void stillUnbindMotesRespectGatesAndHooks(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        var server = helper.getLevel().getServer();
        java.util.function.Consumer<ServerPlayer> doubleSneak = p -> {
            for (int press = 0; press < 3; press++) {
                p.setShiftKeyDown(press % 2 == 0);
                StillPresence.pollSneakEdges(server);
            }
        };

        // rank 11: a double-sneak stays in the body and spawns nothing
        ServerPlayer lowRank = survivalPlayer(helper);
        Researches.unlockAll(lowRank);
        storage.stillUpdate(lowRank.getUUID(), still -> still.putInt("rank", 11));
        doubleSneak.accept(lowRank);
        if (lowRank.gameMode() != GameType.SURVIVAL
                || StillUnbindVisuals.moteCount(lowRank.getUUID()) != 0) {
            helper.fail("an unranked double-sneak must not enter the light form");
            return;
        }

        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 12));
        doubleSneak.accept(player);
        if (player.gameMode() != GameType.SPECTATOR
                || StillUnbindVisuals.moteCount(player.getUUID()) != StillUnbindVisuals.MOTES) {
            helper.fail("activation should enter the light form and raise the column");
            return;
        }
        // the persisted switch clears the cosmetics but not the ability itself
        StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.UNBIND, false);
        StillUnbindVisuals.clearForSwitch(player);
        if (StillUnbindVisuals.moteCount(player.getUUID()) != 0
                || player.gameMode() != GameType.SPECTATOR) {
            helper.fail("hiding the column must not end the light form");
            return;
        }
        StillPresence.pollSneakEdges(server);
        if (StillUnbindVisuals.moteCount(player.getUUID()) != 0) {
            helper.fail("a hidden column must stay hidden while the form lasts");
            return;
        }
        StillVisuals.set(storage, player.getUUID(), StillVisuals.Visual.UNBIND, true);
        StillPresence.pollSneakEdges(server);
        if (StillUnbindVisuals.moteCount(player.getUUID()) != StillUnbindVisuals.MOTES) {
            helper.fail("re-showing should let the column reappear on the next tick");
            return;
        }
        StillUnbindVisuals.clearAll();
        if (StillUnbindVisuals.moteCount(player.getUUID()) != 0) {
            helper.fail("clearAll should reap every live mote");
            return;
        }

        // back in the body: the ten-minute cooldown refuses a second slip
        storage.stillUpdate(player.getUUID(), still ->
                still.putLong("unbindUntil", System.currentTimeMillis() - 1));
        StillPresence.tick(player, storage, 12);
        if (player.gameMode() != GameType.SURVIVAL) {
            helper.fail("the expiry path should still return the keeper to the body");
            return;
        }
        doubleSneak.accept(player);
        if (player.gameMode() != GameType.SURVIVAL
                || StillUnbindVisuals.moteCount(player.getUUID()) != 0) {
            helper.fail("a double-sneak inside the cooldown must not re-enter the form");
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


    /** post-rank-13 renunciation completes a Kalpa through the alms-bowl path */
    @GameTest(maxTicks = 120)
    public void stillKalpaRenunciationGrantsPrestigeAndHallEntry(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        int currentKalpa = 0;
        var demand = StillData.kalpaRenunciation(player.getUUID(), currentKalpa);
        if (demand == null) {
            helper.fail("the Kalpa renunciation pool must not be empty");
            return;
        }
        long cost = StillData.kalpaCost(currentKalpa);
        BlockPos seat = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos bowl = helper.absolutePos(new BlockPos(4, 2, 2));
        BlockPos wrongBowl = helper.absolutePos(new BlockPos(6, 2, 2));
        String seatKey = placePhysical(helper, storage, dim, 2, 2, 2, "STILL_EMPTY_SEAT");
        String bowlKey = placePhysical(helper, storage, dim, 4, 2, 2, "STILL_ALMS_BOWL");
        placePhysical(helper, storage, dim, 6, 2, 2, "STILL_ALMS_BOWL");
        var seatState = storage.machineState(seatKey);
        seatState.putBoolean("consecrated", true);
        seatState.putInt("tier", 7);
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("rank", 13);
            still.putLong("insight", cost);
            still.putString("seat", seatKey);
        });
        player.setPos(seat.getX() + 0.5, seat.getY() + 1.0, seat.getZ() + 0.5);

        // a non-matching exact offering must neither consume nor spend Insight
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                SlimefunItems.stack("MAGIC_LUMP_3", 1));
        click(helper, player, wrongBowl);
        boolean wrongAccepted = StillRituals.tryRenunciation(player, seat);
        if (wrongAccepted || storage.still(player.getUUID()).getIntOr("kalpa", 0) != 0
                || storage.still(player.getUUID()).getLongOr("insight", 0) != cost) {
            helper.fail("a non-matching offering must not complete a Kalpa");
            return;
        }

        for (int i = 0; i < demand.count(); i++) {
            player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                    SlimefunItems.stack(demand.sfId(), 1));
            click(helper, player, bowl);
        }
        boolean completed = StillRituals.tryRenunciation(player, seat);
        if (!completed) {
            helper.fail("the exact high-tier renunciation should complete the first Kalpa");
            return;
        }
        var after = storage.still(player.getUUID());
        if (after.getIntOr("kalpa", 0) != 1 || after.getIntOr("wonderSlots", 0) != 1) {
            helper.fail("Kalpa prestige and its wonder slot should be recorded: " + after);
            return;
        }
        if (after.getLongOr("insight", 1) != 0) {
            helper.fail("the first Kalpa should spend exactly its Insight cost");
            return;
        }
        if (!StillRituals.offerings(storage.machineState(bowlKey)).isEmpty()) {
            helper.fail("the Kalpa offering should be consumed");
            return;
        }
        boolean inHall = StillHall.leaderboard(storage).stream()
                .anyMatch(entry -> entry.kalpa() == 1
                        && entry.name().equals(player.getName().getString()));
        if (!inHall) {
            helper.fail("the completed Kalpa should enter the Hall of Stillness");
            return;
        }
        var topEntry = StillHall.leaderboard(storage).stream().findFirst().orElse(null);
        if (topEntry == null || !StillHall.leaderboardText(storage).getString()
                .contains("Kalpa " + topEntry.kalpa())) {
            helper.fail("the Hall hologram text should render the top leaderboard entry");
            return;
        }
        helper.succeed();
    }

    /** garden wonders consume Kalpa slots only inside the keeper's sanctuary,
     *  count as harmony fixtures, and free the slot when broken */
    @GameTest(maxTicks = 120)
    public void stillGardenWonderUsesAndFreesKalpaSlot(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        String seatKey = placePhysical(helper, storage, dim, 2, 2, 2, "STILL_EMPTY_SEAT");
        BlockPos seat = helper.absolutePos(new BlockPos(2, 2, 2));
        var seatState = storage.machineState(seatKey);
        seatState.putBoolean("consecrated", true);
        seatState.putInt("tier", 7);
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("rank", 13);
            still.putString("seat", seatKey);
        });
        player.setPos(seat.getX() + 8.0, seat.getY() + 1.0, seat.getZ() + 8.0);

        BlockPos support = helper.absolutePos(new BlockPos(5, 1, 5));
        helper.getLevel().setBlockAndUpdate(support, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var denied = placeBlockItem(player, "STILL_WONDER_FLOATING_ISLAND", support, Direction.UP);
        BlockPos wonderPos = support.above();
        if (denied != InteractionResult.FAIL || !helper.getLevel().getBlockState(wonderPos).isAir()) {
            helper.fail("a wonder without an open Kalpa slot must not place: " + denied);
            return;
        }

        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("kalpa", 1);
            still.putInt("wonderSlots", 1);
        });
        int craftBefore = StillHarmony.craftScore(storage, dim, seat, 5, seat);
        var placed = placeBlockItem(player, "STILL_WONDER_FLOATING_ISLAND", support, Direction.UP);
        if (!placed.consumesAction()) {
            helper.fail("the first Kalpa wonder should place: " + placed);
            return;
        }
        String wonderKey = dim + ";" + wonderPos.getX() + ";" + wonderPos.getY() + ";" + wonderPos.getZ();
        if (!"STILL_WONDER_FLOATING_ISLAND".equals(storage.idAt(dim,
                wonderPos.getX(), wonderPos.getY(), wonderPos.getZ()))) {
            helper.fail("the placed wonder should be tracked at its exact position");
            return;
        }
        var wonderState = storage.machineState(wonderKey);
        if (!wonderState.getBooleanOr("wonder", false)
                || wonderState.getStringOr("rig", "").isEmpty()) {
            helper.fail("the placed wonder should record wonder state and its cosmetic rig");
            return;
        }
        if (StillWonders.usedSlots(storage, player.getUUID()) != 1) {
            helper.fail("the placed wonder should consume one Kalpa slot");
            return;
        }
        int craftAfter = StillHarmony.craftScore(storage, dim, seat, 5, seat);
        if (craftAfter <= craftBefore) {
            helper.fail("a wonder should count as a harmony fixture: before " + craftBefore
                    + " after " + craftAfter);
            return;
        }

        BlockPos secondSupport = helper.absolutePos(new BlockPos(7, 1, 7));
        helper.getLevel().setBlockAndUpdate(secondSupport, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var second = placeBlockItem(player, "STILL_WONDER_ORBITING_MOON", secondSupport, Direction.UP);
        if (second != InteractionResult.FAIL || !helper.getLevel().getBlockState(secondSupport.above()).isAir()) {
            helper.fail("a second wonder should fail while every Kalpa slot is occupied: " + second);
            return;
        }

        if (!player.gameMode.destroyBlock(wonderPos)) {
            helper.fail("breaking the placed wonder should succeed");
            return;
        }
        if (StillWonders.usedSlots(storage, player.getUUID()) != 0) {
            helper.fail("breaking the wonder should free its Kalpa slot");
            return;
        }
        helper.succeed();
    }

    /** Kalpa cost escalation and diminishing aura/halo rewards stay data-driven */
    @GameTest(maxTicks = 20)
    public void stillKalpaEscalationAndDiminishingReturns(GameTestHelper helper) {
        StillPath.ensureInitialized();
        long first = StillData.kalpaCost(0);
        long second = StillData.kalpaCost(1);
        if (first != 21_000_000L || second != first * StillData.kalpa.factor()) {
            helper.fail("Kalpa costs should start at 21,000,000 and multiply by the data factor");
            return;
        }
        if (StillData.kalpaAuraBonus(0) != 0 || StillData.kalpaAuraBonus(10) != 10
                || StillData.kalpaAuraBonus(11) != 10 || StillData.kalpaAuraBonus(12) != 11) {
            helper.fail("Kalpa aura bonuses should be flat through 10 then half-rate");
            return;
        }
        if (StillSiddhi.auraRadius(8, 13, 10) != 26
                || StillSiddhi.auraRadius(8, 12, 10) != 8) {
            helper.fail("Kalpa aura bonuses should apply only after rank 13 doubles the radius");
            return;
        }
        if (StillPresence.haloRings(0) != 1 || StillPresence.haloRings(1) != 2
                || StillPresence.haloRings(9) != 5) {
            helper.fail("Kalpa halo motifs should add bounded rings");
            return;
        }
        helper.succeed();
    }

    /** Kalpa halo motifs accumulate without a hard cap but rotate inside the particle budget. */
    @GameTest(maxTicks = 20)
    public void stillKalpaHaloMotifsRotateWithinBudget(GameTestHelper helper) {
        StillPath.ensureInitialized();
        if (!StillPresence.activeHaloMotifs(4, 0).isEmpty()) {
            helper.fail("the first four Kalpas should add rings before motifs begin");
            return;
        }
        if (StillPresence.activeHaloMotifs(5, 0).size() != 1
                || StillPresence.activeHaloMotifs(12, 0).size() != 8
                || StillPresence.activeHaloMotifs(30, 0).size() != 8) {
            helper.fail("halo motifs should unlock after the ring cap and stay bounded at eight active motifs");
            return;
        }
        if (StillPresence.unlockedHaloMotifs(100) != 96) {
            helper.fail("high Kalpas should keep adding procedural halo motifs beyond the authored list");
            return;
        }
        java.util.Set<String> motifIds = new java.util.HashSet<>();
        for (int i = 0; i < 40; i++) {
            var motif = StillPresence.haloMotif(i);
            if (motif.particle() == null || motif.shape() == null || motif.radius() <= 0 || motif.speed() <= 0) {
                helper.fail("halo motif " + i + " has invalid visual data");
                return;
            }
            if (!motifIds.add(motif.id())) {
                helper.fail("halo motif ids must be unique: " + motif.id());
                return;
            }
        }
        java.util.Set<String> rotated = new java.util.HashSet<>();
        for (long tick = 0; tick < 26 * 5; tick += 5) {
            for (var motif : StillPresence.activeHaloMotifs(30, tick)) {
                rotated.add(motif.id());
            }
        }
        if (rotated.size() != 26) {
            helper.fail("all 26 motifs unlocked by Kalpa 30 should rotate through the halo, saw " + rotated.size());
            return;
        }
        helper.succeed();
    }

    /** rank 13 Quiet Sun: a real Empty Seat touch shares tier 1-9 passives only */
    @GameTest(maxTicks = 100)
    public void stillQuietSunSharesPassivesNotAbilities(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer monk = survivalPlayer(helper);
        ServerPlayer near = survivalPlayer(helper);
        ServerPlayer far = survivalPlayer(helper);
        Researches.unlockAll(monk);
        Researches.unlockAll(near);
        Researches.unlockAll(far);
        BlockPos seat = helper.absolutePos(new BlockPos(2, 2, 2));
        String seatKey = placePhysical(helper, storage, dim, 2, 2, 2, "STILL_EMPTY_SEAT");
        storage.stillUpdate(monk.getUUID(), still -> still.putInt("rank", 13));
        monk.setPos(seat.getX() + 0.5, seat.getY() + 1.0, seat.getZ() + 0.5);
        near.setPos(seat.getX() + 60.5, seat.getY() + 1.0, seat.getZ() + 0.5);
        far.setPos(seat.getX() + 120.5, seat.getY() + 1.0, seat.getZ() + 0.5);

        // an unconsecrated seat cannot raise the sun — force a truly empty hand;
        // first-join players may otherwise be holding the guide in the selected slot
        monk.getInventory().setItem(monk.getInventory().getSelectedSlot(),
                net.minecraft.world.item.ItemStack.EMPTY);
        monk.setShiftKeyDown(true);
        click(helper, monk, seat);
        if (storage.still(monk.getUUID()).getLongOr("quietSunUntil", 0) != 0) {
            helper.fail("an unconsecrated Empty Seat must not activate the Quiet Sun");
            return;
        }
        var seatState = storage.machineState(seatKey);
        seatState.putBoolean("consecrated", true);
        seatState.putInt("tier", 7);

        click(helper, monk, seat);
        monk.setShiftKeyDown(false);
        long until = storage.still(monk.getUUID()).getLongOr("quietSunUntil", 0);
        if (until <= System.currentTimeMillis()) {
            helper.fail("the consecrated Empty Seat should activate the Quiet Sun");
            return;
        }
        // rank 13 doubles the 48-block aura to 96: 60 blocks is inside, 120 outside
        if (StillSiddhi.effectiveRank(near, storage) != 9) {
            helper.fail("nearby keeper should borrow tier 1-9 passives: rank "
                    + StillSiddhi.effectiveRank(near, storage));
            return;
        }
        if (StillSiddhi.effectiveRank(far, storage) != 0) {
            helper.fail("a keeper outside the doubled radius should not be affected");
            return;
        }
        if (StillSiddhi.teaDurationFactor(near, "STILL_CEREMONIAL_TEA") != 2) {
            helper.fail("the shared rank-4 tea passive should reach nearby players");
            return;
        }
        if (StillSiddhi.tryToll(near, seat)) {
            helper.fail("Quiet Sun must lend passives only, never the Toll ability");
            return;
        }
        // once per real day: expiring the five-minute effect does not reset the cooldown
        storage.stillUpdate(monk.getUUID(), still -> still.putLong("quietSunUntil", 0));
        monk.setShiftKeyDown(true);
        click(helper, monk, seat);
        monk.setShiftKeyDown(false);
        if (storage.still(monk.getUUID()).getLongOr("quietSunUntil", 0) != 0) {
            helper.fail("the Quiet Sun should not rise twice in one real day");
            return;
        }
        helper.succeed();
    }

    /** rank 13 passive: sprinting powered-tool use does not erode calm out of combat */
    @GameTest(maxTicks = 60)
    public void stillQuietSunCalmDoesNotDrainOutOfCombat(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer quiet = survivalPlayer(helper);
        ServerPlayer ordinary = survivalPlayer(helper);
        Researches.unlockAll(quiet);
        Researches.unlockAll(ordinary);
        quiet.getInventory().setItem(quiet.getInventory().getSelectedSlot(),
                SlimefunItems.stack("DURALUMIN_JETPACK", 1));
        ordinary.getInventory().setItem(ordinary.getInventory().getSelectedSlot(),
                SlimefunItems.stack("DURALUMIN_JETPACK", 1));
        StillSiddhi.setCalm(quiet.getUUID(), 60);
        StillSiddhi.setCalm(ordinary.getUUID(), 60);
        quiet.setSprinting(true);
        ordinary.setSprinting(true);
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(quiet, helper.getLevel(), InteractionHand.MAIN_HAND,
                        helper.absolutePos(new BlockPos(1, 1, 1)), Direction.UP);
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.invoker()
                .interact(ordinary, helper.getLevel(), InteractionHand.MAIN_HAND,
                        helper.absolutePos(new BlockPos(1, 1, 1)), Direction.UP);
        StillSiddhi.tickCalmAndAurasPublic(quiet, storage, 13);
        StillSiddhi.tickCalmAndAurasPublic(ordinary, storage, 12);
        int quietCalm = StillSiddhi.calm(quiet.getUUID());
        int ordinaryCalm = StillSiddhi.calm(ordinary.getUUID());
        if (quietCalm <= ordinaryCalm) {
            helper.fail("rank-13 calm should not drain out of combat: "
                    + quietCalm + " vs " + ordinaryCalm);
            return;
        }
        helper.succeed();
    }

    /** Tea Shears train a Cultivation sapling over real days, then convert it
     *  into its species bonsai through the real block-use event path */
    @GameTest(maxTicks = 120)
    public void stillBonsaiTrainingRequiresRealDaysAndConverts(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        BlockPos sapling = helper.absolutePos(new BlockPos(2, 2, 2));
        String key = placePhysical(helper, storage, dim, 2, 2, 2, "CLT_TREE_CHERRY");
        player.setItemInHand(InteractionHand.MAIN_HAND, SlimefunItems.stack("STILL_SHEARS"));

        var first = click(helper, player, sapling);
        var state = storage.machineState(key);
        if (!first.consumesAction() || !state.getBooleanOr("bonsaiTraining", false)
                || state.getIntOr("bonsaiPrunings", 0) != 1) {
            helper.fail("the first pruning should start day-counted bonsai training: " + first);
            return;
        }
        click(helper, player, sapling);
        if (state.getIntOr("bonsaiPrunings", 0) != 1) {
            helper.fail("a second pruning on the same real day must not advance training");
            return;
        }

        long today = System.currentTimeMillis() / 86_400_000L;
        state.putLong("bonsaiDay", today - 1);
        click(helper, player, sapling);
        if (state.getIntOr("bonsaiPrunings", 0) != 2) {
            helper.fail("a pruning on a later real day should advance training");
            return;
        }
        state.putLong("bonsaiDay", today - 1);
        click(helper, player, sapling);

        if (!helper.getLevel().getBlockState(sapling).is(net.minecraft.world.level.block.Blocks.FLOWER_POT)
                || !"STILL_BONSAI_CHERRY".equals(storage.idAt(dim,
                        sapling.getX(), sapling.getY(), sapling.getZ()))) {
            helper.fail("the third pruning should convert the sapling into a cherry bonsai");
            return;
        }
        var bonsaiState = storage.machineState(key);
        if (!bonsaiState.getBooleanOr("bonsai", false)
                || bonsaiState.getStringOr("rig", "").isEmpty()) {
            helper.fail("the completed bonsai should record its species state and cosmetic rig");
            return;
        }
        if (!player.getUUID().toString().equals(storage.blockOwner(dim,
                sapling.getX(), sapling.getY(), sapling.getZ()))) {
            helper.fail("an untracked training sapling should adopt its pruner as bonsai owner");
            return;
        }
        helper.succeed();
    }

    /** a training sapling consumes full-tree growth attempts without becoming
     *  the Cultivation tree structure */
    @GameTest(maxTicks = 80)
    public void stillBonsaiTrainingSuppressesFullTreeGrowth(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        String dim = helper.getLevel().dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        BlockPos sapling = helper.absolutePos(new BlockPos(2, 2, 2));
        String key = placePhysical(helper, storage, dim, 2, 2, 2, "CLT_TREE_BANANA");
        player.setItemInHand(InteractionHand.MAIN_HAND, SlimefunItems.stack("STILL_SHEARS"));
        click(helper, player, sapling);
        if (!storage.machineState(key).getBooleanOr("bonsaiTraining", false)) {
            helper.fail("setup pruning should mark the sapling as bonsai training");
            return;
        }
        var stageOne = helper.getLevel().getBlockState(sapling)
                .setValue(net.minecraft.world.level.block.SaplingBlock.STAGE, 1);
        helper.getLevel().setBlockAndUpdate(sapling, stageOne);
        boolean consumed = com.slimefun.fabric.CultivationTrees.growTracked(
                helper.getLevel(), sapling, stageOne, helper.getLevel().getRandom());
        if (!consumed || !helper.getLevel().getBlockState(sapling).is(stageOne.getBlock())
                || !"CLT_TREE_BANANA".equals(storage.idAt(dim,
                        sapling.getX(), sapling.getY(), sapling.getZ()))) {
            helper.fail("bonsai training should suppress the full cultivation tree");
            return;
        }
        helper.succeed();
    }


    /** Rank 3 hand bonemeal bypasses the random failure roll on a tracked sf plant. */
    @GameTest(maxTicks = 100)
    public void stillRank3BonemealNeverFailsOnTrackedPlants(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 3));

        BlockPos sapling = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(sapling.below(), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(sapling, net.minecraft.world.level.block.Blocks.OAK_SAPLING.defaultBlockState());
        storage.putBlock(dim, sapling.getX(), sapling.getY(), sapling.getZ(), "LEMON_SAPLING");
        player.setItemInHand(InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE_MEAL, 2));

        var first = click(helper, player, sapling);
        if (first != InteractionResult.SUCCESS) {
            helper.fail("rank-3 bonemeal click should be consumed as a success, got " + first);
            return;
        }
        if (player.getMainHandItem().getCount() != 1) {
            helper.fail("the first infallible application should consume exactly one bonemeal, left "
                    + player.getMainHandItem().getCount());
            return;
        }
        var state = level.getBlockState(sapling);
        if (!state.hasProperty(net.minecraft.world.level.block.SaplingBlock.STAGE)
                || state.getValue(net.minecraft.world.level.block.SaplingBlock.STAGE) != 1) {
            helper.fail("the first application must deterministically advance the tracked sapling to stage 1, got " + state);
            return;
        }

        var second = click(helper, player, sapling);
        if (second != InteractionResult.SUCCESS || !player.getMainHandItem().isEmpty()) {
            helper.fail("the second infallible application should succeed and consume the second bonemeal");
            return;
        }
        if (!level.getBlockState(sapling).isAir()
                && level.getBlockState(sapling).is(net.minecraft.world.level.block.Blocks.OAK_SAPLING)) {
            helper.fail("the second application must consume the sapling growth attempt");
            return;
        }
        helper.succeed();
    }

    /** Rank 3 hand harvests yield +1 only inside the keeper's own consecrated sanctuary. */
    @GameTest(maxTicks = 120)
    public void stillRank3HandHarvestBonusRespectsOwnGarden(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);

        BlockPos seat = helper.absolutePos(new BlockPos(4, 1, 4));
        String seatKey = dim + ";" + seat.getX() + ";" + seat.getY() + ";" + seat.getZ();
        var seatState = storage.machineState(seatKey);
        seatState.putBoolean("consecrated", true);
        seatState.putInt("tier", 1);
        storage.stillUpdate(player.getUUID(), still -> {
            still.putInt("rank", 3);
            still.putString("seat", seatKey);
        });

        BlockPos firstCrop = matureCrop(helper, storage, dim, 2, 2, 2, "GRAPE_BUSH");
        player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        int before = produceCount(level, firstCrop, "GRAPE");
        var harvest = click(helper, player, firstCrop);
        int gained = produceCount(level, firstCrop, "GRAPE") - before;
        if (harvest != InteractionResult.SUCCESS || gained != 2) {
            helper.fail("rank-3 own-garden harvest should drop two grapes; result " + harvest
                    + ", gained " + gained);
            return;
        }

        // Cultivation flora use the generic Mechanics plant harvest path rather
        // than the ExoticGarden crop harvester; both paths receive the passive.
        BlockPos cltCrop = helper.absolutePos(new BlockPos(6, 2, 6));
        level.setBlockAndUpdate(cltCrop.below(), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        placePhysical(helper, storage, dim, 6, 2, 6, "CLT_BUSH_GRAPE");
        String cltKey = dim + ";" + cltCrop.getX() + ";" + cltCrop.getY() + ";" + cltCrop.getZ();
        storage.machineState("plant:" + cltKey).putLong("t", level.getGameTime() - 200);
        int cltBefore = produceCount(level, cltCrop, "CLT_GRAPE");
        var cltHarvest = click(helper, player, cltCrop);
        int cltGained = produceCount(level, cltCrop, "CLT_GRAPE") - cltBefore;
        if (cltHarvest != InteractionResult.SUCCESS || cltGained != 2) {
            helper.fail("rank-3 generic plant harvest should drop two cultivation grapes; result "
                    + cltHarvest + ", gained " + cltGained);
            return;
        }

        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 2));
        BlockPos lowRankCrop = matureCrop(helper, storage, dim, 2, 2, 6, "GRAPE_BUSH");
        int lowBefore = produceCount(level, lowRankCrop, "GRAPE");
        click(helper, player, lowRankCrop);
        int lowGained = produceCount(level, lowRankCrop, "GRAPE") - lowBefore;
        if (lowGained != 1) {
            helper.fail("rank 2 should not receive the extra hand harvest, gained " + lowGained);
            return;
        }

        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 3));
        seatState.putBoolean("consecrated", false);
        BlockPos noGardenCrop = matureCrop(helper, storage, dim, 6, 2, 2, "GRAPE_BUSH");
        int noGardenBefore = produceCount(level, noGardenCrop, "GRAPE");
        click(helper, player, noGardenCrop);
        int noGardenGained = produceCount(level, noGardenCrop, "GRAPE") - noGardenBefore;
        if (noGardenGained != 1) {
            helper.fail("rank 3 outside a consecrated own garden should not receive the bonus, gained "
                    + noGardenGained);
            return;
        }
        helper.succeed();
    }

    /** Rank 4 Serve hands tea to another player through the real entity-use path. */
    @GameTest(maxTicks = 80)
    public void stillRank4ServeTeaGrantsGuestEffects(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        ServerPlayer keeper = survivalPlayer(helper);
        ServerPlayer guest = survivalPlayer(helper);
        Researches.unlockAll(keeper);
        Researches.unlockAll(guest);
        storage.stillUpdate(keeper.getUUID(), still -> still.putInt("rank", 4));
        keeper.setItemInHand(InteractionHand.MAIN_HAND,
                SlimefunItems.stack("STILL_CEREMONIAL_TEA", 1));

        var result = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker()
                .interact(keeper, level, InteractionHand.MAIN_HAND, guest,
                        new net.minecraft.world.phys.EntityHitResult(guest));
        if (result != InteractionResult.SUCCESS) {
            helper.fail("rank-4 tea service should succeed, got " + result);
            return;
        }
        if (countItem(keeper, "STILL_CEREMONIAL_TEA") != 0) {
            helper.fail("serving should consume the ceremonial tea");
            return;
        }
        if (countVanilla(keeper, net.minecraft.world.item.Items.GLASS_BOTTLE) != 1) {
            helper.fail("serving should return the tea bottle");
            return;
        }
        var regeneration = guest.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
        var speed = guest.getEffect(net.minecraft.world.effect.MobEffects.SPEED);
        if (regeneration == null || regeneration.getDuration() != 600
                || speed == null || speed.getDuration() != 1200) {
            helper.fail("served tea should grant its data-defined normal-duration effects");
            return;
        }
        helper.succeed();
    }

    /** Tea service is an ability of rank 4 and cannot target oneself. */
    @GameTest(maxTicks = 60)
    public void stillTeaServiceRequiresRankAndGuest(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        ServerPlayer keeper = survivalPlayer(helper);
        ServerPlayer guest = survivalPlayer(helper);
        storage.stillUpdate(keeper.getUUID(), still -> still.putInt("rank", 3));
        keeper.setItemInHand(InteractionHand.MAIN_HAND,
                SlimefunItems.stack("STILL_CEREMONIAL_TEA", 1));
        var useEntity = net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker();
        var lowRank = useEntity.interact(keeper, level, InteractionHand.MAIN_HAND, guest,
                new net.minecraft.world.phys.EntityHitResult(guest));
        if (lowRank != InteractionResult.PASS || countItem(keeper, "STILL_CEREMONIAL_TEA") != 1
                || guest.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)) {
            helper.fail("rank 3 must not serve tea");
            return;
        }

        storage.stillUpdate(keeper.getUUID(), still -> still.putInt("rank", 4));
        var self = useEntity.interact(keeper, level, InteractionHand.MAIN_HAND, keeper,
                new net.minecraft.world.phys.EntityHitResult(keeper));
        if (self != InteractionResult.PASS || countItem(keeper, "STILL_CEREMONIAL_TEA") != 1
                || keeper.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)) {
            helper.fail("tea service must require another player as the guest");
            return;
        }
        helper.succeed();
    }

    /** Listen needs three still sneaking seconds and outlines mobs only client-locally. */
    @GameTest(maxTicks = 100)
    public void stillRank1ListenOutlinesNearbyMobsForListener(GameTestHelper helper) {
        StillPath.ensureInitialized();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        ServerPlayer listener = survivalPlayer(helper);
        ServerPlayer nearbyPlayer = survivalPlayer(helper);
        var nearCow = helper.spawn(net.minecraft.world.entity.EntityTypes.COW, new BlockPos(2, 2, 2));
        var farCow = helper.spawn(net.minecraft.world.entity.EntityTypes.COW, new BlockPos(4, 2, 2));

        listener.teleportTo(nearCow.getX() + 2.0, nearCow.getY(), nearCow.getZ());
        nearbyPlayer.teleportTo(nearCow.getX() + 1.0, nearCow.getY(), nearCow.getZ() + 1.0);
        farCow.teleportTo(listener.getX() + 30.0, listener.getY(), listener.getZ());
        listener.setDeltaMovement(0.0, 0.0, 0.0);
        listener.setShiftKeyDown(true);

        storage.stillUpdate(listener.getUUID(), still -> still.putInt("rank", 0));
        for (int i = 0; i < 3; i++) {
            if (StillSiddhi.tickListen(listener, 0) != 0) {
                helper.fail("rank 0 must not trigger Listen");
                return;
            }
        }
        if (StillSiddhi.activeListenGlows(listener.getUUID()) != 0) {
            helper.fail("rank 0 must not create Listen glow leases");
            return;
        }

        // Two still ticks, then breaking sneak resets the three-second count.
        if (StillSiddhi.tickListen(listener, 1) != 0
                || StillSiddhi.tickListen(listener, 1) != 0) {
            helper.fail("Listen must not trigger before three still sneaking ticks");
            return;
        }
        listener.setShiftKeyDown(false);
        StillSiddhi.tickListen(listener, 1);
        listener.setShiftKeyDown(true);
        listener.setDeltaMovement(0.0, 0.0, 0.0);
        if (StillSiddhi.tickListen(listener, 1) != 0
                || StillSiddhi.tickListen(listener, 1) != 0) {
            helper.fail("breaking sneak should reset Listen; it triggered too early");
            return;
        }
        int outlined = StillSiddhi.tickListen(listener, 1);
        if (outlined != 1) {
            helper.fail("Listen should outline exactly the one nearby mob (not players or distant mobs), got "
                    + outlined);
            return;
        }
        if (StillSiddhi.activeListenGlows(listener.getUUID()) != 1) {
            helper.fail("Listen should retain one ten-second client-local glow lease");
            return;
        }
        if (nearCow.hasGlowingTag()) {
            helper.fail("Listen must not make the server-side entity glow for everyone");
            return;
        }
        helper.succeed();
    }

    private static int countItem(ServerPlayer player, String sfId) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (sfId.equals(SlimefunItems.idOf(stack))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countVanilla(ServerPlayer player, net.minecraft.world.item.Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static BlockPos matureCrop(GameTestHelper helper, SlimefunStorage storage,
            String dim, int x, int y, int z, String id) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
        helper.getLevel().setBlockAndUpdate(pos.below(),
                net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        placePhysical(helper, storage, dim, x, y, z, id);
        if (!com.slimefun.fabric.ExoticGardenPlants.mature(helper.getLevel(), pos, id)) {
            helper.fail("test crop " + id + " should mature");
        }
        return pos;
    }

    private static int produceCount(net.minecraft.server.level.ServerLevel level, BlockPos pos, String id) {
        int total = 0;
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(1.25))) {
            if (id.equals(SlimefunItems.idOf(entity.getItem()))) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }
}
