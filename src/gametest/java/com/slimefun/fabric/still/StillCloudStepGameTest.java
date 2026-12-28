package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Behavioral tests for the rank-7 cloud-step. The client collision half of
 * the illusion cannot be simulated server-side, so these tests exercise the
 * server state machine end to end: ledge detection, the actual-rank gate,
 * the six-second timeout, double-sneak cancel, landing and flight safety
 * constraints, and the ghost bookkeeping invariant that a ghost only ever
 * exists over real air and never survives its session.
 */
public final class StillCloudStepGameTest {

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

    /** a 5x5 stone floor with its top surface at the returned absolute y+1;
     *  the floor occupies rows y..y of the returned base pos */
    private static BlockPos floor(GameTestHelper helper, int x, int y, int z) {
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                helper.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.STONE);
            }
        }
        return helper.absolutePos(new BlockPos(x, y, z));
    }

    private static void standOn(ServerPlayer player, BlockPos floorAbs) {
        // center of the floor, feet exactly on the top surface
        player.setPos(floorAbs.getX() + 2.5, floorAbs.getY() + 1.0, floorAbs.getZ() + 2.5);
    }

    /** two blocks north past the floor edge at the same height — over air */
    private static void stepOff(ServerPlayer player, BlockPos floorAbs) {
        player.setPos(floorAbs.getX() + 2.5, floorAbs.getY() + 1.0, floorAbs.getZ() - 1.5);
    }

    private static void poll(GameTestHelper helper, int times) {
        for (int i = 0; i < times; i++) {
            StillCloudStep.poll(helper.getLevel().getServer());
        }
    }

    private static void rank(SlimefunStorage storage, ServerPlayer player, int rank) {
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", rank));
    }


    /** walking off a ledge starts the step; every painted ghost sits over real
     *  air on the fixed departure plane */
    @GameTest(maxTicks = 60)
    public void cloudStepActivatesAndPaintsOnlyAirGhosts(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("standing on real ground must not start the step");
            return;
        }
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("stepping off a ledge should start the cloud-step: " + StillCloudStep.debugState(player));
            return;
        }
        var ghosts = StillCloudStep.ghostPositions(player.getUUID());
        if (ghosts.isEmpty()) {
            helper.fail("an active step should paint foothold ghosts");
            return;
        }
        var activeRibbons = StillCloudVisuals.ribbonsForTest(player.getUUID());
        if (activeRibbons.size() != 2) {
            helper.fail("an active step should carry exactly two shoulder ribbons, got "
                    + activeRibbons.size());
            return;
        }
        for (var ribbon : activeRibbons) {
            if (!ribbon.entityTags().contains(StillCloudVisuals.TAG)
                    || !ribbon.entityTags().contains(StillCloudVisuals.OWNER_TAG + player.getUUID())) {
                helper.fail("shoulder ribbons must be tagged with their owning keeper");
                return;
            }
            if (ribbon.shouldBeSaved()) {
                helper.fail("shoulder ribbons must never be written into the world save");
                return;
            }
        }
        int planeY = base.getY(); // floor top surface is base+1, feet row base+1, plane row base
        for (BlockPos ghost : ghosts) {
            if (ghost.getY() != planeY) {
                helper.fail("ghost off the departure plane: " + ghost);
                return;
            }
            if (!helper.getLevel().getBlockState(ghost).isAir()) {
                helper.fail("ghost painted over a non-air real block: " + ghost);
                return;
            }
        }
        helper.succeed();
    }

    /** rank 6 never starts the step, and neither does the aura-borrowed
     *  effective rank of a Quiet Sun — active abilities read the actual rank */
    @GameTest(maxTicks = 60)
    public void cloudStepUsesActualRankNotBorrowed(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer low = survivalPlayer(helper);
        ServerPlayer sun = survivalPlayer(helper);
        rank(storage, low, 1);
        rank(storage, sun, 13);
        StillSiddhi.setCalm(sun.getUUID(), 100);
        storage.stillUpdate(sun.getUUID(), still ->
                still.putLong("quietSunUntil", System.currentTimeMillis() + 60_000));
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(low, base);
        standOn(sun, base);
        poll(helper, 1);
        stepOff(low, base);
        poll(helper, 2);
        if (StillCloudStep.isActive(low.getUUID())) {
            helper.fail("a borrowed quiet-sun rank must never start the active cloud-step");
            return;
        }
        // control: a real rank-7 keeper in the same spot does start it
        rank(storage, low, 7);
        standOn(low, base);
        poll(helper, 1);
        stepOff(low, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(low.getUUID())) {
            helper.fail("the actual rank-7 keeper should start the cloud-step");
            return;
        }
        storage.stillUpdate(sun.getUUID(), still -> still.putLong("quietSunUntil", 0));
        helper.getLevel().getServer().getPlayerList().remove(sun);
        helper.getLevel().getServer().getPlayerList().remove(low);
        helper.succeed();
    }

    /** the window is hard-capped at six seconds and restores every ghost */
    @GameTest(maxTicks = 200)
    public void cloudStepTimesOutAndRestores(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        var timeoutRibbons = StillCloudVisuals.ribbonsForTest(player.getUUID());
        if (timeoutRibbons.size() != 2) {
            helper.fail("step never carried ribbons");
            return;
        }
        poll(helper, StillCloudStep.MAX_TICKS + 5);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("the step must end after six seconds");
            return;
        }
        if (StillCloudStep.ghostCount(player.getUUID()) != 0) {
            helper.fail("timeout must restore every ghost");
            return;
        }
        if (StillCloudVisuals.ribbonCount(player.getUUID()) != 0
                || timeoutRibbons.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
            helper.fail("timeout must discard both shoulder ribbons");
            return;
        }
        helper.succeed();
    }

    /** a double-sneak within one second steps down early */
    @GameTest(maxTicks = 60)
    public void cloudStepDoubleSneakCancels(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        var cancelRibbons = StillCloudVisuals.ribbonsForTest(player.getUUID());
        if (cancelRibbons.size() != 2) {
            helper.fail("step never carried ribbons");
            return;
        }
        player.setShiftKeyDown(true);
        poll(helper, 1);
        player.setShiftKeyDown(false);
        poll(helper, 1);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("a single sneak must not end the step: " + StillCloudStep.debugState(player));
            return;
        }
        player.setShiftKeyDown(true);
        poll(helper, 1);
        player.setShiftKeyDown(false);
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("a double-sneak within a second should end the step early");
            return;
        }
        if (StillCloudStep.ghostCount(player.getUUID()) != 0) {
            helper.fail("cancel must restore every ghost");
            return;
        }
        if (StillCloudVisuals.ribbonCount(player.getUUID()) != 0
                || cancelRibbons.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
            helper.fail("double-sneak cancel must discard both shoulder ribbons");
            return;
        }
        helper.succeed();
    }

    /** touching real ground ends the step — landing resets */
    @GameTest(maxTicks = 60)
    public void cloudStepLandingResets(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        standOn(player, base);
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("landing on real ground should end the step");
            return;
        }
        if (StillCloudStep.ghostCount(player.getUUID()) != 0) {
            helper.fail("landing must restore every ghost");
            return;
        }
        helper.succeed();
    }

    /** no benefit while flying or outside survival-like play */
    @GameTest(maxTicks = 60)
    public void cloudStepNeverWhileFlyingOrCreative(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer flyer = survivalPlayer(helper);
        ServerPlayer creative = survivalPlayer(helper);
        rank(storage, flyer, 7);
        rank(storage, creative, 7);
        creative.setGameMode(GameType.CREATIVE);
        BlockPos base = floor(helper, 1, 10, 1);
        for (ServerPlayer p : new ServerPlayer[]{flyer, creative}) {
            standOn(p, base);
        }
        poll(helper, 1);
        for (ServerPlayer p : new ServerPlayer[]{flyer, creative}) {
            stepOff(p, base);
        }
        flyer.getAbilities().flying = true;
        creative.getAbilities().flying = true;
        poll(helper, 2);
        if (StillCloudStep.isActive(flyer.getUUID())) {
            helper.fail("no cloud-step while flying");
            return;
        }
        if (StillCloudStep.isActive(creative.getUUID())) {
            helper.fail("no cloud-step in creative");
            return;
        }
        // an active step ends the moment flight begins
        ServerPlayer late = survivalPlayer(helper);
        rank(storage, late, 13);
        standOn(late, base);
        poll(helper, 1);
        stepOff(late, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(late.getUUID())) {
            helper.fail("step never started for the late flyer");
            return;
        }
        late.getAbilities().flying = true;
        poll(helper, 1);
        if (StillCloudStep.isActive(late.getUUID())) {
            helper.fail("starting flight must end an active step");
            return;
        }
        helper.succeed();
    }

    /** falling below the fixed plane ends the step — the cloud cannot catch
     *  what is already underneath it, and the plane can never rise */
    @GameTest(maxTicks = 60)
    public void cloudStepFallingBelowPlaneEnds(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        player.setPos(player.getX(), base.getY() - 2.0, player.getZ());
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("falling below the plane should end the step");
            return;
        }
        helper.succeed();
    }

    /** bookkeeping: ghosts follow the keeper and stale positions are restored
     *  as the foothold moves — nothing is left painted behind */
    @GameTest(maxTicks = 60)
    public void cloudStepGhostBookkeepingFollowsMovement(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        var before = StillCloudStep.ghostPositions(player.getUUID());
        if (before.isEmpty()) {
            helper.fail("step never painted ghosts");
            return;
        }
        // stride ten blocks further out over the void, far beyond the first ring
        player.setPos(player.getX(), player.getY(), player.getZ() - 10.0);
        poll(helper, 2);
        var after = StillCloudStep.ghostPositions(player.getUUID());
        if (after.isEmpty()) {
            helper.fail("the foothold should follow the keeper");
            return;
        }
        for (BlockPos ghost : after) {
            if (Math.abs(ghost.getZ() - player.blockPosition().getZ()) > 2) {
                helper.fail("stale ghost left behind at " + ghost);
                return;
            }
            if (!helper.getLevel().getBlockState(ghost).isAir()) {
                helper.fail("ghost painted over a non-air real block: " + ghost);
                return;
            }
        }
        helper.succeed();
    }

    /** jumping on flat ground never starts the step: the block below the feet
     *  at departure is solid, so there is no ledge and no cloud */
    @GameTest(maxTicks = 60)
    public void cloudStepIgnoresJumpsOnFlatGround(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        // a jump: airborne but still over the middle of the floor, one up
        player.setPos(player.getX(), player.getY() + 1.2, player.getZ());
        poll(helper, 2);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("a jump over solid ground must not start the step");
            return;
        }
        helper.succeed();
    }

    /** non-colliding vegetation is still real world content: it must never be
     *  hidden behind a barrier ghost, even when it lies inside the stride ring. */
    @GameTest(maxTicks = 60)
    public void cloudStepNeverPaintsOverVegetation(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        BlockPos vegetation = new BlockPos(base.getX() + 1, base.getY(), base.getZ() - 2);
        helper.getLevel().setBlockAndUpdate(vegetation, Blocks.SHORT_GRASS.defaultBlockState());
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        if (StillCloudStep.ghostPositions(player.getUUID()).contains(vegetation)) {
            helper.fail("a real non-colliding block must never be hidden by a foothold ghost");
            return;
        }
        if (!helper.getLevel().getBlockState(vegetation).is(Blocks.SHORT_GRASS)) {
            helper.fail("cloud-step must never write the real vegetation block");
            return;
        }
        helper.succeed();
    }

    /** ribbons belong to the stepping keeper: a nearby non-eligible player gets
     *  none, and the pair tracks the owner's shoulders rather than leaking onto
     *  or following the bystander */
    @GameTest(maxTicks = 80)
    public void cloudStepRibbonsFollowOwnerNotOtherPlayers(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer keeper = survivalPlayer(helper);
        ServerPlayer bystander = survivalPlayer(helper);
        rank(storage, keeper, 7);
        rank(storage, bystander, 6);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(keeper, base);
        standOn(bystander, base);
        poll(helper, 1);
        stepOff(keeper, base);
        poll(helper, 3);
        if (!StillCloudStep.isActive(keeper.getUUID())) {
            helper.fail("step never started");
            return;
        }
        if (StillCloudVisuals.ribbonCount(bystander.getUUID()) != 0) {
            helper.fail("a non-stepping bystander must never receive ribbons");
            return;
        }
        var ribbons = StillCloudVisuals.ribbonsForTest(keeper.getUUID());
        if (ribbons.size() != 2) {
            helper.fail("the stepping keeper should carry two ribbons");
            return;
        }
        for (var ribbon : ribbons) {
            if (!ribbon.entityTags().contains(StillCloudVisuals.OWNER_TAG + keeper.getUUID())) {
                helper.fail("ribbon ownership tag does not match the stepping keeper");
                return;
            }
            double ownerDistance = ribbon.position().distanceTo(keeper.position());
            double bystanderDistance = ribbon.position().distanceTo(bystander.position());
            if (ownerDistance > 1.9 || ownerDistance >= bystanderDistance) {
                helper.fail("ribbon follows the wrong player: owner=" + ownerDistance
                        + " bystander=" + bystanderDistance);
                return;
            }
        }
        helper.succeed();
    }

    /** logout-equivalent removal: once the player leaves the online list the
     *  same poll reap that drops the session also discards the real cosmetic
     *  entities, not just their bookkeeping references */
    @GameTest(maxTicks = 80)
    public void cloudStepLogoutReapsRibbons(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        var ribbons = StillCloudVisuals.ribbonsForTest(player.getUUID());
        if (ribbons.size() != 2) {
            helper.fail("step never carried ribbons");
            return;
        }
        helper.getLevel().getServer().getPlayerList().remove(player);
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("logout must end the cloud-step session");
            return;
        }
        if (StillCloudVisuals.ribbonCount(player.getUUID()) != 0
                || ribbons.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
            helper.fail("logout must discard both real shoulder-ribbon entities");
            return;
        }
        helper.succeed();
    }

    /** a dimension change ends the session in the new dimension and discards
     *  the ribbon entities left in the departure dimension - no cross-world leak */
    @GameTest(maxTicks = 80)
    public void cloudStepDimensionChangeReapsRibbons(GameTestHelper helper) {
        StillPath.ensureInitialized();
        StillCloudStep.resetForTests();
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        ServerPlayer player = survivalPlayer(helper);
        rank(storage, player, 7);
        BlockPos base = floor(helper, 1, 10, 1);
        standOn(player, base);
        poll(helper, 1);
        stepOff(player, base);
        poll(helper, 2);
        if (!StillCloudStep.isActive(player.getUUID())) {
            helper.fail("step never started");
            return;
        }
        var ribbons = StillCloudVisuals.ribbonsForTest(player.getUUID());
        if (ribbons.size() != 2) {
            helper.fail("step never carried ribbons");
            return;
        }
        var nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) {
            helper.fail("test server has no nether dimension");
            return;
        }
        player.teleportTo(nether, player.getX(), player.getY(), player.getZ(),
                java.util.Set.of(), player.getYRot(), player.getXRot(), false);
        poll(helper, 1);
        if (StillCloudStep.isActive(player.getUUID())) {
            helper.fail("dimension change must end the cloud-step session");
            return;
        }
        if (StillCloudVisuals.ribbonCount(player.getUUID()) != 0
                || ribbons.stream().anyMatch(net.minecraft.world.entity.Entity::isAlive)) {
            helper.fail("dimension change must discard both shoulder-ribbon entities");
            return;
        }
        helper.succeed();
    }

}
