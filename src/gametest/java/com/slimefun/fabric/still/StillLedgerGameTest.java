package com.slimefun.fabric.still;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/**
 * Behavioral tests for the sutra shelf's visible ledger projection: rank-up
 * projection creation, refresh idempotence without duplicate displays, and
 * shelf-break cleanup — driven through the real renunciation path.
 *
 * <p>Interference notes: the ritual scan is radius-based and test structures
 * in a batch land adjacent, so the lifecycle test ranks up to rank 2
 * (GOLD_24K x8) whose exact-match offering cannot collide with the slice-3/4
 * rank-1 bowl (MAGIC_LUMP_3 x1), and seeds the consecrated seat directly
 * instead of building the stone circle so no extra lanterns leak into the
 * walking practice's scan. Foreign rank-ups cannot record on this shelf
 * because the shelf only exists for the few ticks this test runs. The cap
 * test uses unregistered positions so no ritual scan can ever see them.
 */
public final class StillLedgerGameTest {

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

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "ledger-mock"), false);
        var player = new net.minecraft.server.level.ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static List<Display.ItemDisplay> ledgerDisplays(GameTestHelper helper, BlockPos shelf) {
        List<Display.ItemDisplay> out = new java.util.ArrayList<>();
        for (Display.ItemDisplay display : helper.getLevel().getEntitiesOfClass(
                Display.ItemDisplay.class, new AABB(shelf).inflate(4))) {
            if (display.entityTags().contains(StillLedger.TAG)) {
                out.add(display);
            }
        }
        return out;
    }

    /**
     * The full lifecycle through the real renunciation path: a rank-up in
     * range of the shelf records the sutra and projects it, refresh is
     * idempotent across reloads, and breaking the shelf removes the
     * projection.
     */
    @GameTest(maxTicks = 100)
    public void stillLedgerProjectionLifecycle(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos core = helper.absolutePos(new BlockPos(4, 1, 4));
        BlockPos shelf = helper.absolutePos(new BlockPos(1, 1, 5));
        placePhysical(helper, storage, dim, 1, 1, 5, "STILL_SUTRA_SHELF");
        ServerPlayer player = survivalPlayer(helper);
        Researches.unlockAll(player);
        player.setPos(core.getX() + 0.5, core.getY() + 1.0, core.getZ() + 1.5);

        // a consecrated tier-1 seat, seeded directly: the renunciation gate
        // reads only the seat key + tier, and skipping the stone circle keeps
        // this test's fixture count out of the walking practice's lantern scan
        placePhysical(helper, storage, dim, 4, 1, 4, "STILL_CUSHION");
        String coreKey = StillSanctuary.keyOf(dim, core);
        var coreState = storage.machineState(coreKey);
        coreState.putBoolean("consecrated", true);
        coreState.putInt("tier", 1);
        storage.touchMachines();
        storage.stillUpdate(player.getUUID(), still -> {
            still.putString("seat", coreKey);
            still.putInt("rank", 1);
            still.putLong("insight", 200);
        });

        // the rank-2 offering goes in through the bowl's real insertion path
        BlockPos bowl = helper.absolutePos(new BlockPos(2, 1, 2));
        placePhysical(helper, storage, dim, 2, 1, 2, "STILL_ALMS_BOWL");
        for (int i = 0; i < 8; i++) {
            ItemStack offering = SlimefunItems.stack("GOLD_24K", 1);
            helper.assertTrue(StillRituals.insertOffering(player, bowl, offering),
                    "the bowl must accept GOLD_24K");
        }

        helper.assertTrue(StillRituals.tryRenunciation(player, core),
                "the renunciation rank-up must be granted");
        helper.assertTrue(StillPath.rank(storage, player.getUUID()) == 2,
                "the rank must rise to 2, got " + StillPath.rank(storage, player.getUUID()));
        String shelfKey = StillSanctuary.keyOf(dim, shelf);
        var shelfState = storage.machineStateOrNull(shelfKey);
        helper.assertTrue(shelfState != null && shelfState.getListOrEmpty("sutras").size() == 1,
                "the shelf must record exactly one sutra entry");
        helper.assertTrue(!shelfState.getStringOr(StillLedger.PARTS_KEY, "").isEmpty(),
                "the shelf must record ledger part entities");

        // freshly spawned display entities are only queryable a tick later
        helper.runAfterDelay(2, () -> {
            var displays = ledgerDisplays(helper, shelf);
            helper.assertTrue(displays.size() == 1,
                    "one book must be projected for one sutra, got " + displays.size());
            helper.assertTrue("STILL_SUTRA_2".equals(SlimefunItems.idOf(displays.get(0).getSlot(0).get())),
                    "the projected book must be the rank-2 sutra, got "
                            + SlimefunItems.idOf(displays.get(0).getSlot(0).get()));
            String uuidsBefore = storage.machineState(shelfKey).getStringOr(StillLedger.PARTS_KEY, "");

            // a plain refresh (chunk reload with surviving entities) keeps the same displays
            StillLedger.refresh(level, shelf);
            helper.assertTrue(ledgerDisplays(helper, shelf).size() == 1,
                    "refresh must not duplicate displays");
            helper.assertTrue(uuidsBefore.equals(storage.machineState(shelfKey)
                            .getStringOr(StillLedger.PARTS_KEY, "")),
                    "refresh with living displays must not respawn them");

            // simulate the entities dying with an unloaded chunk: the rebuild
            // spawns exactly the ledger's worth of books, no more
            for (var display : ledgerDisplays(helper, shelf)) {
                display.discard();
            }
            StillLedger.refresh(level, shelf);
            helper.runAfterDelay(2, () -> {
                var rebuilt = ledgerDisplays(helper, shelf);
                helper.assertTrue(rebuilt.size() == 1,
                        "rebuild must spawn exactly one book, got " + rebuilt.size());
                helper.assertTrue("STILL_SUTRA_2".equals(SlimefunItems.idOf(rebuilt.get(0).getSlot(0).get())),
                        "the rebuilt book must still be the rank-2 sutra");

                // breaking the shelf removes the projection entirely
                helper.assertTrue(player.gameMode.destroyBlock(shelf), "breaking the shelf must work");
                helper.runAfterDelay(2, () -> {
                    int leftover = ledgerDisplays(helper, shelf).size();
                    helper.assertTrue(leftover == 0,
                            "the break must remove every ledger display, " + leftover + " left over");
                    helper.succeed();
                });
            });
        });
    }

    /**
     * The projection is capped at the bookshelf's six slots with the newest
     * entries first, and clearing the ledger retires the displays. The shelf
     * is registered as it is in production so the orphan sweep treats its
     * projections as owned.
     */
    @GameTest(maxTicks = 100)
    public void stillLedgerCapsAtSixSlots(GameTestHelper helper) {
        init();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos shelf = helper.absolutePos(new BlockPos(3, 1, 3));
        level.setBlockAndUpdate(shelf, net.minecraft.world.level.block.Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        String key = dim + ";" + shelf.getX() + ";" + shelf.getY() + ";" + shelf.getZ();
        // Register the shelf: the deferred chunk sweep rightly treats projections
        // at unregistered positions as orphans, which made this test depend on
        // whether an unrelated concurrent chunk sweep happened within two ticks.
        storage.putBlock(dim, shelf.getX(), shelf.getY(), shelf.getZ(), "STILL_SUTRA_SHELF");
        var state = storage.machineState(key);
        var sutras = new net.minecraft.nbt.ListTag();
        for (int rank = 1; rank <= 9; rank++) {
            var entry = new net.minecraft.nbt.CompoundTag();
            entry.putInt("rank", rank);
            entry.putString("player", "ledger-mock");
            entry.putLong("at", System.currentTimeMillis());
            sutras.add(entry);
        }
        state.put("sutras", sutras);
        storage.touchMachines();

        StillLedger.refresh(level, shelf);
        helper.runAfterDelay(2, () -> {
            var displays = ledgerDisplays(helper, shelf);
            helper.assertTrue(displays.size() == StillLedger.SLOT_CAP,
                    "nine entries must project only the six slots, got " + displays.size());
            // newest first: slots show ranks 9 down to 4, never the oldest three
            boolean sawNine = false;
            for (var display : displays) {
                String id = SlimefunItems.idOf(display.getSlot(0).get());
                helper.assertTrue(id != null && id.startsWith("STILL_SUTRA_"),
                        "every projection must be a sutra book, got " + id);
                int rank = Integer.parseInt(id.substring("STILL_SUTRA_".length()));
                helper.assertTrue(rank >= 4, "the newest six entries win, saw rank " + rank);
                sawNine |= rank == 9;
            }
            helper.assertTrue(sawNine, "the newest entry must be projected");

            // an emptied ledger retires every display
            state.remove("sutras");
            storage.touchMachines();
            StillLedger.refresh(level, shelf);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(ledgerDisplays(helper, shelf).isEmpty(),
                        "an emptied ledger must retire every display");
                helper.succeed();
            });
        });
    }

    /** The ledger chunk sweep must be deferred out of the chunk-load callback:
     *  reading the shelf block there can reenter the chunk pipeline and deadlock
     *  world startup. Once the chunk is queryable, the deferred sweep still
     *  rebuilds the missing projection. */
    @GameTest(maxTicks = 80)
    public void stillLedgerChunkSweepIsDeferredAndStillRebuilds(GameTestHelper helper) {
        init();
        StillLedger.registerOnce();
        var level = helper.getLevel();
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        BlockPos shelf = helper.absolutePos(new BlockPos(3, 1, 3));
        String shelfKey = placePhysical(helper, storage, dim, 3, 1, 3, "STILL_SUTRA_SHELF");
        var state = storage.machineState(shelfKey);
        var entry = new net.minecraft.nbt.CompoundTag();
        entry.putInt("rank", 1);
        entry.putString("player", "ledger-mock");
        entry.putLong("at", System.currentTimeMillis());
        var sutras = new net.minecraft.nbt.ListTag();
        sutras.add(entry);
        state.put("sutras", sutras);
        storage.touchMachines();

        var chunk = level.getChunkAt(shelf);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.invoker()
                .onChunkLoad(level, chunk, false);
        helper.assertTrue(state.getStringOr(StillLedger.PARTS_KEY, "").isEmpty(),
                "the sweep must not refresh inside the chunk-load callback");

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(!state.getStringOr(StillLedger.PARTS_KEY, "").isEmpty(),
                    "the deferred sweep must rebuild the missing projection");
            helper.assertTrue(ledgerDisplays(helper, shelf).size() == 1,
                    "the rebuilt projection must contain exactly one book");
            helper.succeed();
        });
    }
}
