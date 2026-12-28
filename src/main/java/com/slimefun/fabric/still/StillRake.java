package com.slimefun.fabric.still;

import com.slimefun.fabric.Carriers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * Raking practice (design 4.3 {@code rake}): the server picks one of the four
 * raked-line patterns at random and shows it as ghost motes over every court
 * block that does not yet show it. Raking a block ({@code STILL_RAKE} click)
 * cycles it through unraked and the four patterns; a click that lands a block
 * on the target pattern is a hit. Quality is the share of court blocks in the
 * target pattern when the practice ends.
 *
 * <p>The physical patterns are the synthetic carriers
 * {@code STILL_SAND_COURT_LINES_1..4} — swapped note-block states, never items
 * (owner decision 5). Deviation from the design's template overlay: one whole-
 * court target pattern per practice instead of twelve rotated templates; the
 * prompt is still server-random per practice.
 */
public final class StillRake implements StillPath.Practice {

    /** ordered visual states: index 0 unraked, 1-4 the rake patterns */
    public static final List<String> STATES = List.of(
            "STILL_SAND_COURT", "STILL_SAND_COURT_LINES_1", "STILL_SAND_COURT_LINES_2",
            "STILL_SAND_COURT_LINES_3", "STILL_SAND_COURT_LINES_4");

    private final List<BlockPos> court;
    private final String dim;
    private final int lengthTicks;
    private final int targetIndex;
    private final StillPractice.Breath.Listener stats;
    private final java.util.Set<BlockPos> done = new java.util.HashSet<>();
    private int tick;
    private int lastClickTick = -1000;

    /** reverse lookup: (instrument, note) -> state index, built once */
    private static final Map<String, Integer> STATE_BY_CARRIER = new HashMap<>();

    static {
        for (int i = 0; i < STATES.size(); i++) {
            Carriers.Carrier c = Carriers.MAP.get(STATES.get(i));
            if (c != null) {
                STATE_BY_CARRIER.put(c.instrument() + ":" + c.note(), i);
            }
        }
    }

    public StillRake(List<BlockPos> court, String dim, long seed, int lengthTicks,
            StillPractice.Breath.Listener stats) {
        this.court = new ArrayList<>(court);
        this.dim = dim;
        this.lengthTicks = lengthTicks;
        this.targetIndex = 1 + new Random(seed).nextInt(4);
        this.stats = stats;
    }

    public int targetIndex() {
        return targetIndex;
    }

    /** Current visual state index of a court block, 0 when unraked or unreadable. */
    public static int stateIndex(BlockState state) {
        if (!state.is(Blocks.NOTE_BLOCK)) {
            return 0;
        }
        String key = state.getValue(NoteBlock.INSTRUMENT).getSerializedName().toLowerCase()
                + ":" + state.getValue(BlockStateProperties.NOTE);
        return STATE_BY_CARRIER.getOrDefault(key, 0);
    }

    /** Sets a court block's visual state by index. */
    public static void writeState(ServerLevel level, BlockPos pos, int index) {
        Carriers.Carrier c = Carriers.MAP.get(STATES.get(index));
        if (c == null) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.NOTE_BLOCK)) {
            return;
        }
        try {
            level.setBlock(pos, state
                    .setValue(NoteBlock.INSTRUMENT,
                            NoteBlockInstrument.valueOf(c.instrument().toUpperCase()))
                    .setValue(BlockStateProperties.NOTE, c.note())
                    .setValue(BlockStateProperties.POWERED, false), 3);
        } catch (IllegalArgumentException ignored) {
        }
    }

    /**
     * A rake click on a court block: cycles the visual pattern. Returns true when
     * the click was part of the practice (the block belongs to the court).
     */
    public boolean onRakeClick(ServerPlayer player, BlockPos pos) {
        if (!court.contains(pos) || finished() || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        int current = stateIndex(sl.getBlockState(pos));
        int next = (current + 1) % STATES.size();
        writeState(sl, pos, next);
        boolean correct = next == targetIndex;
        if (correct) {
            done.add(pos.immutable());
        } else {
            done.remove(pos);
        }
        long millis = Math.max(0, tick - Math.max(0, lastClickTick)) * 50L;
        if (stats != null) {
            stats.onResponse(Math.min(millis, 2000), correct);
        }
        lastClickTick = tick;
        return true;
    }

    /** Tracked sand court blocks within {@code radius} of {@code centre}. */
    public static List<BlockPos> courtNear(ServerLevel level, BlockPos centre, int radius) {
        var storage = com.slimefun.fabric.SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        List<BlockPos> out = new ArrayList<>();
        for (String key : storage.keysWithId("STILL_SAND_COURT")) {
            BlockPos pos = StillSanctuary.parseKey(key, dim);
            if (pos != null && pos.distSqr(centre) <= (double) radius * radius) {
                out.add(pos);
            }
        }
        return out;
    }

    @Override
    public void tick(ServerPlayer player, StillPath.Session session) {
        if (finished()) {
            return;
        }
        tick++;
        if (!Boolean.getBoolean("slimefun.gametest") && tick % 15 == 0
                && player.level() instanceof ServerLevel sl) {
            // ghost motes over blocks that do not yet carry the target pattern
            for (BlockPos pos : court) {
                if (done.contains(pos)) {
                    continue;
                }
                sl.sendParticles(ParticleTypes.END_ROD,
                        pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                        1, 0.15, 0.0, 0.15, 0);
            }
        }
    }

    @Override
    public boolean finished() {
        return tick >= lengthTicks || done.size() >= court.size();
    }

    @Override
    public double progress() {
        return Math.min(1.0, (double) tick / lengthTicks);
    }

    @Override
    public double quality() {
        return court.isEmpty() ? 0 : (double) done.size() / court.size();
    }

    @Override
    public String title() {
        return "Raking";
    }
}
