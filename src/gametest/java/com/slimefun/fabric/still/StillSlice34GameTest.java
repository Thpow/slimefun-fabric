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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Behavioral tests for Still Path slices 3-4: fixture rig cleanup, the
 * renunciation ritual, hand-picked tea, and the walk/rake/tea practices —
 * all driven through the real interaction and payout paths with time compressed.
 */
public final class StillSlice34GameTest {

    private static void init() {
        StillPath.ensureInitialized();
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

    private static String placePhysicalAt(GameTestHelper helper, SlimefunStorage storage,
            String dim, BlockPos abs, String id) {
        var def = SlimefunItems.get(id);
        if (def != null && def.base() instanceof net.minecraft.world.item.BlockItem bi) {
            helper.getLevel().setBlockAndUpdate(abs, bi.getBlock().defaultBlockState());
        }
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), id);
        return dim + ";" + abs.getX() + ";" + abs.getY() + ";" + abs.getZ();
    }

    /** Walk tests must be vertically isolated: the practice intentionally scans
     *  sixteen blocks through the shared storage index, and adjacent parallel
     *  GameTest structures are much closer than that horizontally. */
    private static BlockPos isolatedGardenPos(GameTestHelper helper, int x, int y, int z) {
        return isolatedGardenPos(helper, x, y, z, 80);
    }

    private static BlockPos isolatedGardenPos(GameTestHelper helper, int x, int y, int z, int lift) {
        return helper.absolutePos(new BlockPos(x, y, z)).above(lift);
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

    private static ServerPlayer playerNear(GameTestHelper helper, BlockPos absPos) {
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        player.setPos(absPos.getX() + 0.5, absPos.getY() + 1.0, absPos.getZ() + 1.5);
        return player;
    }

    private static InteractionResult click(GameTestHelper helper, ServerPlayer player,
            BlockPos absPos, InteractionHand hand) {
        var hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
        return UseBlockCallback.EVENT.invoker()
                .interact(player, helper.getLevel(), hand, hit);
    }

    private static void give(ServerPlayer player, String sfId) {
        player.getInventory().setItem(player.getInventory().getSelectedSlot(),
                SlimefunItems.stack(sfId, 1));
    }

    /** drives the active session's ticks until it ends; returns the insight delta */
    private static long drive(GameTestHelper helper, ServerPlayer player, Runnable perTick) {
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        var server = helper.getLevel().getServer();
        int guard = 0;
        while (StillPath.SESSIONS.containsKey(player.getUUID()) && guard++ < 8000) {
            if (perTick != null) {
                perTick.run();
            }
            StillPath.tickSessions(server);
        }
        StillPath.SESSIONS.remove(player.getUUID());
        return storage.still(player.getUUID()).getLongOr("insight", 0) - before;
    }

    /** Humanlike breath input, shared with the slice-1 driver logic. */
    private static long driveBreath(GameTestHelper helper, ServerPlayer player) {
        var storage = SlimefunStorage.get(helper.getLevel().getServer());
        long before = storage.still(player.getUUID()).getLongOr("insight", 0);
        var server = helper.getLevel().getServer();
        var jitter = new java.util.Random(System.nanoTime());
        boolean lastPhase = true;
        int delay = 0;
        boolean skippedOnce = false;
        boolean skipping = false;
        int guard = 0;
        while (StillPath.SESSIONS.containsKey(player.getUUID()) && guard++ < 8000) {
            var session = StillPath.SESSIONS.get(player.getUUID());
            boolean phase = session.breath.swelling();
            if (phase != lastPhase) {
                skipping = !skippedOnce && session.breath.phaseTicksLeft() >= 45;
                if (skipping) {
                    skippedOnce = true;
                }
                delay = 2 + jitter.nextInt(6);
                lastPhase = phase;
            }
            if (!skipping) {
                if (delay > 0) {
                    delay--;
                    if (delay == 0) {
                        player.setShiftKeyDown(phase);
                    }
                } else {
                    player.setShiftKeyDown(phase);
                }
            }
            StillPath.tickSessions(server);
        }
        StillPath.SESSIONS.remove(player.getUUID());
        return storage.still(player.getUUID()).getLongOr("insight", 0) - before;
    }

    /** cushion core at (4,1,4), standing stones at the corners of a 3x3 square, one lantern. */
    private static void buildStoneSeat(GameTestHelper helper, SlimefunStorage storage, String dim) {
        placePhysical(helper, storage, dim, 4, 1, 4, "STILL_CUSHION");
        placePhysical(helper, storage, dim, 3, 1, 3, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 6, 1, 3, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 3, 1, 6, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 6, 1, 6, "STILL_STANDING_STONE");
        placePhysical(helper, storage, dim, 4, 1, 7, "STILL_STONE_LANTERN");
    }

    /** Test 9: breaking a rig-carrying fixture removes every display entity. */
    @GameTest(maxTicks = 60)
    public void stillFixtureDisplaysCleanedOnBreak(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var player = (ServerPlayer) helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, Blocks.MOSS_CARPET.defaultBlockState());
        System.setProperty("slimefun.gametest.rigs", "true");
        try {
            com.slimefun.fabric.SlimefunBlocks.onExactPlacement(
                    level, pos, "STILL_CUSHION", player.getUUID(), null, 0f, null, null);
        } finally {
            System.clearProperty("slimefun.gametest.rigs");
        }
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        var state = storage.machineStateOrNull(key);
        helper.assertTrue(state != null && !state.getStringOr("rig_parts", "").isEmpty(),
                "the cushion fixture must record rig part entities");
        var box = new AABB(pos).inflate(6);
        int spawned = level.getEntitiesOfClass(
                net.minecraft.world.entity.Display.ItemDisplay.class, box).size();
        helper.assertTrue(spawned >= 1, "the cushion rig must spawn at least one display");

        helper.assertTrue(player.gameMode.destroyBlock(pos), "breaking the cushion must work");
        helper.runAfterDelay(2, () -> {
            int leftover = level.getEntitiesOfClass(
                    net.minecraft.world.entity.Display.ItemDisplay.class, box).size();
            helper.assertTrue(leftover == 0,
                    "break must remove every fixture display, " + leftover + " left over");
            helper.succeed();
        });
    }

    /** Test 7: the renunciation offering in the alms bowl is consumed by a
     *  completed sitting, the rank rises, nothing drops. */
    @GameTest(maxTicks = 100)
    public void stillRenunciationConsumesItem(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        buildStoneSeat(helper, storage, dim);
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        ServerPlayer player = playerNear(helper, core);

        // consecrate the seat through the survey path, then seed the rank-1 gate
        give(player, "STILL_SEAL_1");
        StillSanctuary.consecrate(player, core, StillData.sanctuaries.get(1));
        var coreKey = StillSanctuary.keyOf(dim, core);
        helper.assertTrue(storage.machineState(coreKey).getBooleanOr("consecrated", false),
                "the stone seat must consecrate");
        storage.stillUpdate(player.getUUID(), still -> {
            still.putLong("insight", 30);
        });
        // place the alms bowl inside the radius and offer one MAGIC_LUMP_3
        BlockPos bowl = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_ALMS_BOWL");
        give(player, "MAGIC_LUMP_3");
        var insert = click(helper, player, bowl, InteractionHand.MAIN_HAND);
        helper.assertTrue(insert == InteractionResult.SUCCESS, "the bowl must accept the offering");
        var heldAfter = player.getInventory().getItem(player.getInventory().getSelectedSlot());
        helper.assertTrue(heldAfter.isEmpty() || !"MAGIC_LUMP_3".equals(SlimefunItems.idOf(heldAfter)),
                "the offered item must leave the hand");
        var contents = StillRituals.offerings(storage.machineState(
                StillSanctuary.keyOf(dim, bowl)));
        helper.assertTrue(contents.getOrDefault("MAGIC_LUMP_3", 0) == 1,
                "the bowl must hold exactly one MAGIC_LUMP_3, got " + contents);

        int itemsBefore = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new AABB(core).inflate(12)).size();
        // the sitting starts through the cushion and completes the ritual
        BlockPos cushion = helper.absolutePos(new BlockPos(4, 1, 4));
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        var sit = click(helper, player, cushion, InteractionHand.MAIN_HAND);
        helper.assertTrue(sit == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "the ritual sitting must start");
        driveBreath(helper, player);

        helper.assertTrue(StillPath.rank(storage, player.getUUID()) == 1,
                "the rank must rise to 1, got " + StillPath.rank(storage, player.getUUID()));
        helper.assertTrue(storage.still(player.getUUID()).getLongOr("insight", 0) < 30,
                "the rank cost must be spent from insight");
        var after = StillRituals.offerings(storage.machineState(StillSanctuary.keyOf(dim, bowl)));
        helper.assertTrue(after.isEmpty(), "the offering must be consumed, still holding " + after);
        int itemsAfter = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new AABB(core).inflate(12)).size();
        helper.assertTrue(itemsAfter <= itemsBefore,
                "the ritual must not drop item entities, " + (itemsAfter - itemsBefore) + " extra");
        helper.succeed();
    }

    /** A ripe TEA_LEAF_BUSH: oak leaves at (3,1,3), tracked, ripe flag set. */
    private static BlockPos plantRipeTeaBush(GameTestHelper helper, SlimefunStorage storage,
            String dim) {
        BlockPos abs = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.getLevel().setBlockAndUpdate(abs, Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        storage.putBlock(dim, abs.getX(), abs.getY(), abs.getZ(), "TEA_LEAF_BUSH");
        String key = "plant:" + dim + ";" + abs.getX() + ";" + abs.getY() + ";" + abs.getZ();
        var state = storage.machineState(key);
        state.putBoolean("ripe", true);
        storage.touchMachines();
        return abs;
    }

    private static int countDrops(GameTestHelper helper, BlockPos near, String sfId) {
        int count = 0;
        for (var entity : helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new AABB(near).inflate(6))) {
            if (sfId.equals(SlimefunItems.idOf(entity.getItem()))) {
                count += entity.getItem().getCount();
            }
        }
        return count;
    }

    /** Test 8: shears in hand give the hand-picked leaf; any other harvest gives plain. */
    @GameTest(maxTicks = 60)
    public void stillHandpickedOnlyByHand(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();

        // with tea shears: hand-picked
        BlockPos bush = plantRipeTeaBush(helper, storage, dim);
        ServerPlayer player = playerNear(helper, bush);
        player.setPos(bush.getX() + 0.5, bush.getY() + 1.0, bush.getZ() + 1.5);
        give(player, "STILL_SHEARS");
        var r1 = click(helper, player, bush, InteractionHand.MAIN_HAND);
        helper.assertTrue(r1 == InteractionResult.SUCCESS, "the shears harvest must interact");
        int handpickedAfterShears = countDrops(helper, bush, "STILL_HANDPICKED_LEAF");
        helper.assertTrue(handpickedAfterShears >= 1,
                "shears must yield STILL_HANDPICKED_LEAF");
        helper.assertTrue(countDrops(helper, bush, "TEA_LEAF") == 0,
                "the shears harvest must not yield plain TEA_LEAF");

        // bare hand: plain tea leaf
        BlockPos bush2 = plantRipeTeaBush(helper, storage, dim);
        helper.getLevel().setBlockAndUpdate(bush2, Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        String key2 = "plant:" + dim + ";" + bush2.getX() + ";" + bush2.getY() + ";" + bush2.getZ();
        storage.machineState(key2).putBoolean("ripe", true);
        storage.touchMachines();
        storage.putBlock(dim, bush2.getX(), bush2.getY(), bush2.getZ(), "TEA_LEAF_BUSH");
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        int plainBefore = countDrops(helper, bush2, "TEA_LEAF");
        var r2 = click(helper, player, bush2, InteractionHand.MAIN_HAND);
        helper.assertTrue(r2 == InteractionResult.SUCCESS, "the bare harvest must interact");
        helper.assertTrue(countDrops(helper, bush2, "TEA_LEAF") > plainBefore,
                "a bare harvest must yield plain TEA_LEAF");
        helper.assertTrue(countDrops(helper, bush2, "STILL_HANDPICKED_LEAF") == handpickedAfterShears,
                "a bare harvest must never yield the hand-picked leaf");
        helper.succeed();
    }

    /** Walking practice: lanterns glow in sequence; walking to each pays out. */
    @GameTest(maxTicks = 100)
    public void stillWalkPaysForGlowingLanterns(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos l1 = isolatedGardenPos(helper, 1, 1, 1);
        placePhysicalAt(helper, storage, dim, l1, "STILL_STONE_LANTERN");
        placePhysicalAt(helper, storage, dim, isolatedGardenPos(helper, 5, 1, 1), "STILL_STONE_LANTERN");
        placePhysicalAt(helper, storage, dim, isolatedGardenPos(helper, 3, 1, 5), "STILL_STONE_LANTERN");
        ServerPlayer player = playerNear(helper, l1);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 1));

        var result = click(helper, player, l1, InteractionHand.MAIN_HAND);
        helper.assertTrue(result == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "clicking a lantern must start the walk");
        StillWalk theWalk = (StillWalk) StillPath.SESSIONS.get(player.getUUID()).logic;
        // walk the legs: shuffle toward the glowing target each tick, never fast
        boolean[] arrivedOnce = {false};
        var gait = new java.util.Random(System.nanoTime());
        int[] pause = {0};
        int[] legSeen = {-1};
        boolean[] skippingLeg = {false};
        long gain = drive(helper, player, () -> {
            var session = StillPath.SESSIONS.get(player.getUUID());
            if (session == null || !(session.logic instanceof StillWalk walk) || walk.target == null) {
                return;
            }
            if (theWalk.legs != legSeen[0]) {
                // a human walker sometimes stands wool-gathering while a lantern
                // glows itself out — zero misses in 200+ responses is a bot
                legSeen[0] = theWalk.legs;
                skippingLeg[0] = gait.nextInt(5) == 0;
            }
            if (skippingLeg[0]) {
                return;
            }
            if (pause[0] > 0) {
                pause[0]--;
                return;
            }
            if (gait.nextInt(40) == 0) {
                pause[0] = 1 + gait.nextInt(4); // a wanderer hesitates
                return;
            }
            Vec3 target = Vec3.atCenterOf(walk.target);
            Vec3 pos = player.position();
            double dx = target.x - pos.x;
            double dz = target.z - pos.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double stepSize = 0.07 + gait.nextDouble() * 0.05; // 1.4-2.4 b/s, jittered
            if (dist > stepSize) {
                // teleportTo is authoritative server-side movement — plain setPos
                // gets corrected back for a ServerPlayer
                player.teleportTo(pos.x + dx / dist * stepSize, pos.y, pos.z + dz / dist * stepSize);
            }
            // measure post-move: the practice observes positions after the step
            Vec3 after = player.position();
            double dxA = target.x - after.x;
            double dzA = target.z - after.z;
            if (Math.sqrt(dxA * dxA + dzA * dzA) <= StillWalk.ARRIVE_DIST) {
                arrivedOnce[0] = true;
            }
        });
        System.out.println("WALKSTATS hits=" + theWalk.hits + " legs=" + theWalk.legs
                + " violations=" + theWalk.violations + " timeouts=" + theWalk.timeouts
                + " quality=" + theWalk.quality());
        helper.assertTrue(arrivedOnce[0], "the walker must reach a lantern");
        helper.assertTrue(gain >= 5,
                "careful walking must pay most of the base 8, got " + gain);
        player.getInventory().clearContent();
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** Raking practice: cycling the court onto the target pattern pays out. */
    @GameTest(maxTicks = 100)
    public void stillRakePaysForCorrectPattern(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        // a 3x3 court
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                placePhysical(helper, storage, dim, x, 1, z, "STILL_SAND_COURT");
            }
        }
        BlockPos centre = helper.absolutePos(new BlockPos(2, 1, 2));
        ServerPlayer player = playerNear(helper, centre);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 2));
        give(player, "STILL_RAKE");

        var result = click(helper, player, centre, InteractionHand.MAIN_HAND);
        helper.assertTrue(result == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "raking the court must start the practice");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillRake, "a rake session must be live");
        StillRake rake = (StillRake) session.logic;
        long insightBefore = storage.still(player.getUUID()).getLongOr("insight", 0);
        // rake every court block onto the target pattern through the real click path
        var server = level.getServer();
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                BlockPos abs = helper.absolutePos(new BlockPos(x, 1, z));
                for (int safety = 0; safety < 6; safety++) {
                    int current = StillRake.stateIndex(level.getBlockState(abs));
                    if (current == rake.targetIndex(abs)) {
                        break;
                    }
                    click(helper, player, abs, InteractionHand.MAIN_HAND);
                    StillPath.tickSessions(server);
                }
            }
        }
        drive(helper, player, null);
        long gain = storage.still(player.getUUID()).getLongOr("insight", 0) - insightBefore;
        helper.assertTrue(gain >= 6,
                "a correctly raked court must pay most of the base 8, got " + gain);
        helper.succeed();
    }

    /** Rake templates: twelve distinct logical layouts, plus rotation/mirroring. */
    @GameTest(maxTicks = 20)
    public void stillRakeTemplatesAreDistinctAndTransformPerCell(GameTestHelper helper) {
        init();
        java.util.Set<String> signatures = new java.util.HashSet<>();
        for (int template = 0; template < 12; template++) {
            StringBuilder signature = new StringBuilder();
            for (int z = 0; z < 5; z++) {
                for (int x = 0; x < 5; x++) {
                    int target = StillRake.templateCell(template, x, z);
                    if (target < 1 || target > 4) {
                        helper.fail("template " + template + " produced invalid visual state " + target);
                        return;
                    }
                    signature.append(target);
                }
            }
            signatures.add(signature.toString());
        }
        helper.assertTrue(signatures.size() == 12,
                "the rake practice must have twelve distinct templates, got " + signatures.size());

        int template = 11;
        int x = 1;
        int z = 3;
        helper.assertTrue(StillRake.transformedTarget(template, x, z, 0, false)
                        == StillRake.templateCell(template, x, z),
                "unrotated/unmirrored sampling must use the base template");
        helper.assertTrue(StillRake.transformedTarget(template, x, z, 0, true)
                        == StillRake.templateCell(template, 4 - x, z),
                "mirroring must flip the template horizontally");
        helper.assertTrue(StillRake.transformedTarget(template, x, z, 1, false)
                        == StillRake.templateCell(template, z, 4 - x),
                "rotation must rotate the sampled template cell");
        helper.assertTrue(StillRake.transformedTarget(template, x, z, 1, true)
                        == StillRake.templateCell(template, z, x),
                "mirroring must compose with rotation");

        java.util.List<BlockPos> court = new java.util.ArrayList<>();
        for (int cx = 0; cx < 5; cx++) {
            for (int cz = 0; cz < 5; cz++) {
                court.add(new BlockPos(cx, 0, cz));
            }
        }
        StillRake rake = new StillRake(court, "test", 42, 100, null);
        helper.assertTrue(rake.template() >= 0 && rake.template() < 12,
                "selected template out of range: " + rake.template());
        helper.assertTrue(rake.rotation() >= 0 && rake.rotation() < 4,
                "selected rotation out of range: " + rake.rotation());
        java.util.Set<Integer> selectedTargets = new java.util.HashSet<>();
        for (BlockPos pos : court) {
            int target = rake.targetIndex(pos);
            helper.assertTrue(target >= 1 && target <= 4,
                    "per-cell target out of range: " + target);
            selectedTargets.add(target);
        }
        helper.assertTrue(selectedTargets.size() > 1,
                "a five-by-five court must use a spatial pattern rather than one uniform target");
        helper.succeed();
    }

    /** Tea ceremony: the full five-step sequence at the table. */
    @GameTest(maxTicks = 120)
    public void stillTeaCeremonyPaysAndBrews(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos table = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_TEA_TABLE");
        ServerPlayer player = playerNear(helper, table);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 4));

        long teaInsightBefore = storage.still(player.getUUID()).getLongOr("insight", 0);
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        var result = click(helper, player, table, InteractionHand.MAIN_HAND);
        helper.assertTrue(result == InteractionResult.SUCCESS
                        && StillPath.SESSIONS.containsKey(player.getUUID()),
                "clicking the tea table must start the ceremony");
        var session = StillPath.SESSIONS.get(player.getUUID());
        helper.assertTrue(session.logic instanceof StillTea, "a tea session must be live");
        StillTea tea = (StillTea) session.logic;

        var server = level.getServer();
        // step LEAF: click with the hand-picked leaf
        give(player, "STILL_HANDPICKED_LEAF");
        click(helper, player, table, InteractionHand.MAIN_HAND);
        helper.assertTrue(tea.step() == StillTea.Step.POUR, "the leaf must advance the ceremony");
        // step POUR: a water bottle
        var bottle = new ItemStack(Items.POTION);
        bottle.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                net.minecraft.world.item.alchemy.PotionContents.EMPTY.withPotion(
                        net.minecraft.world.item.alchemy.Potions.WATER));
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), bottle);
        click(helper, player, table, InteractionHand.MAIN_HAND);
        helper.assertTrue(tea.step() == StillTea.Step.STEEP, "the pour must start the steep");
        // steep: wait it out, patient
        int guard = 0;
        while (tea.step() == StillTea.Step.STEEP && guard++ < 600) {
            StillPath.tickSessions(server);
        }
        helper.assertTrue(tea.step() == StillTea.Step.WHISK, "the steep must end in the whisk step");
        // whisk exactly the chimed count
        int chimes = tea.chimes();
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        give(player, "STILL_WHISK");
        for (int i = 0; i < chimes; i++) {
            click(helper, player, table, InteractionHand.MAIN_HAND);
            StillPath.tickSessions(server);
        }
        // serve: empty hand, bowed
        guard = 0;
        while (tea.step() == StillTea.Step.WHISK && guard++ < 400) {
            StillPath.tickSessions(server);
        }
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        click(helper, player, table, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        drive(helper, player, null);
        long gain = storage.still(player.getUUID()).getLongOr("insight", 0) - teaInsightBefore;
        helper.assertTrue(gain >= 11,
                "a correct ceremony must pay most of the base 14, got " + gain);
        boolean hasTea = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if ("STILL_CEREMONIAL_TEA".equals(SlimefunItems.idOf(player.getInventory().getItem(i)))) {
                hasTea = true;
            }
        }
        helper.assertTrue(hasTea, "a flawless ceremony must produce the ceremonial tea");
        helper.assertTrue(StillWisps.countNearby(level, table) == 3,
                "a flawless rank-4 ceremony must project three steam wisps");
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(StillWisps.countNearby(level, table) == 0,
                    "tea steam wisps must expire instead of accumulating");
            helper.succeed();
        });
    }

    /** Worlds saved before steam wisps became non-persistent can contain one
     *  legacy vanilla item-display copy. The load hook must reap exactly that
     *  persistent tagged copy while fresh non-persistent wisps remain live. */
    @GameTest(maxTicks = 20)
    public void stillTeaWispsReapLegacyPersistentCopies(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        BlockPos table = helper.absolutePos(new BlockPos(2, 1, 2));
        StillWisps.spawnFlawless(level, table);
        helper.assertValueEqual(StillWisps.countNearby(level, table), 3,
                "fresh control wisps must be live non-persistent displays");

        @SuppressWarnings("unchecked")
        var type = (net.minecraft.world.entity.EntityType<net.minecraft.world.entity.Display.ItemDisplay>)
                (net.minecraft.world.entity.EntityType<?>) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getValue(net.minecraft.resources.Identifier.withDefaultNamespace("item_display"));
        var legacy = new net.minecraft.world.entity.Display.ItemDisplay(type, level);
        legacy.snapTo(table.getX() + 0.5, table.getY() + 1.2, table.getZ() + 0.5);
        legacy.addTag(StillWisps.TAG);
        level.addFreshEntity(legacy);

        helper.assertTrue(legacy.isRemoved(),
                "a persistent tagged display from an old save must be discarded when it loads");
        helper.assertValueEqual(StillWisps.countNearby(level, table), 3,
                "the legacy reap must not remove fresh non-persistent wisps");
        helper.succeed();
    }

    /** Direct ceremony sequences prove the wisp flourish is gated on both
     *  flawless quality and the rank-4 tea-keeper unlock. */
    @GameTest(maxTicks = 40)
    public void stillTeaWispsRequireFlawlessRank4(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        BlockPos table = helper.absolutePos(new BlockPos(2, 1, 2));

        ServerPlayer rank3 = playerNear(helper, table);
        storage.stillUpdate(rank3.getUUID(), still -> still.putInt("rank", 3));
        StillTea flawlessLowRank = runDirectTea(rank3, table, true);
        helper.assertTrue(flawlessLowRank.quality() >= 0.99,
                "the direct flawless ceremony control must be flawless");
        helper.assertTrue(StillWisps.countNearby(level, table) == 0,
                "rank 3 must not project the rank-4 steam wisps");

        ServerPlayer rank4 = playerNear(helper, table);
        storage.stillUpdate(rank4.getUUID(), still -> still.putInt("rank", 4));
        StillTea imperfect = runDirectTea(rank4, table, false);
        helper.assertTrue(imperfect.quality() < 0.99,
                "the unbowed direct ceremony control must be imperfect");
        helper.assertTrue(StillWisps.countNearby(level, table) == 0,
                "an imperfect rank-4 ceremony must not project steam wisps");
        helper.succeed();
    }

    /** Drives the real StillTea step machine directly with correct timing.
     *  {@code bowed} controls only the final serve quality. */
    private static StillTea runDirectTea(ServerPlayer player, BlockPos table, boolean bowed) {
        StillTea tea = new StillTea(table, 7L, 10_000, null);
        tea.onTableUse(player, SlimefunItems.stack("STILL_HANDPICKED_LEAF", 1));
        var bottle = new ItemStack(Items.POTION);
        bottle.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                net.minecraft.world.item.alchemy.PotionContents.EMPTY.withPotion(
                        net.minecraft.world.item.alchemy.Potions.WATER));
        tea.onTableUse(player, bottle);
        int guard = 0;
        while (tea.step() == StillTea.Step.STEEP && guard++ < 600) {
            tea.tick(player, null);
        }
        for (int i = 0; i < tea.chimes(); i++) {
            tea.onTableUse(player, SlimefunItems.stack("STILL_WHISK", 1));
            tea.tick(player, null);
        }
        guard = 0;
        while (tea.step() == StillTea.Step.WHISK && guard++ < 400) {
            tea.tick(player, null);
        }
        player.setShiftKeyDown(bowed);
        tea.onTableUse(player, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        return tea;
    }

    /** Walk refusal: fewer than three lanterns means no practice. */
    @GameTest(maxTicks = 40)
    public void stillWalkNeedsThreeLanterns(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos l1 = isolatedGardenPos(helper, 1, 1, 1, 160);
        placePhysicalAt(helper, storage, dim, l1, "STILL_STONE_LANTERN");
        placePhysicalAt(helper, storage, dim, isolatedGardenPos(helper, 3, 1, 1, 160), "STILL_STONE_LANTERN");
        ServerPlayer player = playerNear(helper, l1);
        storage.stillUpdate(player.getUUID(), still -> still.putInt("rank", 1));
        click(helper, player, l1, InteractionHand.MAIN_HAND);
        helper.assertTrue(!StillPath.SESSIONS.containsKey(player.getUUID()),
                "two lanterns must not start the walk");
        player.getInventory().clearContent();
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
