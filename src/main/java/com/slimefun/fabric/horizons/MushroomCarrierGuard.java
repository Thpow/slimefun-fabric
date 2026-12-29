package com.slimefun.fabric.horizons;

import com.slimefun.fabric.MushroomCarriers;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.HashMap;
import java.util.Map;

/**
 * Mushroom-block multipart carriers (second custom-block capacity family).
 *
 * Vanilla HugeMushroomBlock.updateShape rewrites the face toward any adjacent
 * same-type mushroom block to false, and never restores it - so adjacent
 * carrier blocks (casing walls!) would permanently corrupt each other. The
 * clean fix is the MushroomCarrierMixin, which suppresses the vanilla face
 * update for any slimefun-allocated carrier state (wiring: one line in
 * slimefun.mixins.json, integrator-owned). Until that is registered, this
 * guard is the fallback: every few ticks it scans the positions of
 * mushroom-carrier slimefun blocks and reasserts corrupted face bits. The
 * reassert uses the client-only update flag so it cannot trigger further
 * neighbour corruption itself - two adjacent carriers with faces toward each
 * other would otherwise corrupt each other in an endless loop.
 */
public final class MushroomCarrierGuard implements ModInitializer {

    /** Face bit order mirrors snh/mushrooms.py: north, east, south, west, up, down. */
    private static final BooleanProperty[] FACE_PROPS = {
            BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
            BlockStateProperties.WEST, BlockStateProperties.UP, BlockStateProperties.DOWN
    };

    private static final Map<String, Block> TYPE_BLOCKS = Map.of(
            "brown", Blocks.BROWN_MUSHROOM_BLOCK,
            "red", Blocks.RED_MUSHROOM_BLOCK,
            "stem", Blocks.MUSHROOM_STEM);

    /** Manual expectations registered outside the slimefun block tracker —
     *  the GameTest corruption/reassertion path uses this; production
     *  positions are discovered through SlimefunStorage. */
    private static final Map<String, Map<BlockPos, Integer>> EXPECTED = new HashMap<>();

    private static int tickCounter;
    private static boolean registered;

    /** Idempotent: safe for the integrator, for GameTests and for lazy call sites. */
    public static void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (MushroomCarriers.MAP.isEmpty() && EXPECTED.isEmpty()) {
                return;
            }
            tickCounter++;
            if (tickCounter % 4 != 0) {
                return;
            }
            for (var level : server.getAllLevels()) {
                String dim = level.dimension().identifier().toString();
                scanStoragePositions(level, dim);
                scanExpected(level, dim);
            }
        });
    }

    @Override
    public void onInitialize() {
        registerOnce();
    }

    private static void scanStoragePositions(Level level, String dim) {
        var storage = com.slimefun.fabric.SlimefunStorage.get(level.getServer());
        if (storage == null) {
            return;
        }
        var blocks = storage.blockMap();
        String dimPrefix = dim + ";";
        // one indexed pass for the whole carrier family instead of a
        // per-id index scan plus a string split per key
        for (String key : storage.keysWithAnyId(MushroomCarriers.MAP.keySet())) {
            if (!key.startsWith(dimPrefix)) {
                continue;
            }
            MushroomCarriers.Carrier carrier = MushroomCarriers.MAP.get(blocks.get(key));
            long packed = com.slimefun.fabric.ChunkGate.packedPos(key);
            if (carrier == null || packed == com.slimefun.fabric.ChunkGate.INVALID_POS) {
                continue;
            }
            reassert(level, BlockPos.of(packed), carrier);
        }
    }

    private static void scanExpected(Level level, String dim) {
        var forDim = EXPECTED.get(dim);
        if (forDim == null) {
            return;
        }
        var it = forDim.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (!level.isLoaded(e.getKey())) {
                continue; // never load dormant chunks for a visual correction
            }
            BlockState current = level.getBlockState(e.getKey());
            if (!TYPE_BLOCKS.containsValue(current.getBlock())) {
                it.remove();
                continue;
            }
            int bits = faceBits(current);
            if (bits != e.getValue()) {
                level.setBlock(e.getKey(), withFaces(current, e.getValue()), 2);
            }
        }
    }

    /** Test-visible hook: watch a position and keep its mushroom face bits at
     *  the expected value. Production positions come from the slimefun block
     *  tracker instead; this exists so the corruption/reassertion behaviour
     *  can be GameTested before the first real allocation ships. */
    public static void expect(Level level, BlockPos pos, int bits) {
        registerOnce();
        EXPECTED.computeIfAbsent(level.dimension().identifier().toString(),
                d -> new HashMap<>()).put(pos.immutable(), bits);
    }

    public static void clearExpectations() {
        EXPECTED.clear();
    }

    private static void reassert(Level level, BlockPos pos, MushroomCarriers.Carrier carrier) {
        if (!level.isLoaded(pos)) {
            return; // never load dormant chunks for a visual correction
        }
        BlockState current = level.getBlockState(pos);
        Block expected = TYPE_BLOCKS.get(carrier.block());
        if (!current.is(expected)) {
            return;
        }
        if (faceBits(current) != carrier.bits()) {
            level.setBlock(pos, withFaces(current, carrier.bits()), 2);
        }
    }

    /** The mushroom carrier state for a slimefun id, or null when the id is
     *  not allocated in the mushroom family. */
    public static BlockState stateFor(String sfId) {
        var carrier = MushroomCarriers.MAP.get(sfId);
        if (carrier == null) {
            return null;
        }
        return withFaces(TYPE_BLOCKS.get(carrier.block()).defaultBlockState(), carrier.bits());
    }

    /** True when the state is exactly a slimefun-allocated mushroom carrier
     *  state — the mixin's protection check. */
    public static boolean isCarrierState(BlockState state) {
        for (var carrier : MushroomCarriers.MAP.values()) {
            if (state.is(TYPE_BLOCKS.get(carrier.block())) && faceBits(state) == carrier.bits()) {
                return true;
            }
        }
        return false;
    }

    public static int faceBits(BlockState state) {
        int bits = 0;
        for (int i = 0; i < FACE_PROPS.length; i++) {
            if (state.getValue(FACE_PROPS[i])) {
                bits |= 1 << i;
            }
        }
        return bits;
    }

    public static BlockState withFaces(BlockState state, int bits) {
        for (int i = 0; i < FACE_PROPS.length; i++) {
            state = state.setValue(FACE_PROPS[i], (bits & (1 << i)) != 0);
        }
        return state;
    }
}
