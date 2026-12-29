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
 * Raking practice (design 4.3 {@code rake}): the server picks one of twelve
 * line templates at random, rotates or mirrors it, and shows its per-cell
 * target motifs as ghost motes over every unfinished court block. Raking a
 * block ({@code STILL_RAKE} click)
 * cycles it through unraked and the four patterns; a click that lands a block
 * on the target pattern is a hit. Quality is the share of court blocks in the
 * target pattern when the practice ends.
 *
 * <p>The physical patterns are the synthetic carriers
 * {@code STILL_SAND_COURT_LINES_1..4} — swapped note-block states, never items
 * (owner decision 5). The twelve logical court templates are compositions of
 * those four cell motifs; each sitting also rotates and sometimes mirrors the
 * chosen template, so the same court does not solve identically twice.
 */
public final class StillRake implements StillPath.Practice {

    /** ordered visual states: index 0 unraked, 1-4 the rake patterns */
    public static final List<String> STATES = List.of(
            "STILL_SAND_COURT", "STILL_SAND_COURT_LINES_1", "STILL_SAND_COURT_LINES_2",
            "STILL_SAND_COURT_LINES_3", "STILL_SAND_COURT_LINES_4");

    private final List<BlockPos> court;
    private final String dim;
    private final int lengthTicks;
    private final int template;
    private final int rotation;
    private final boolean mirrored;
    private final int minX;
    private final int maxX;
    private final int minZ;
    private final int maxZ;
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
        Random rng = new Random(seed);
        this.template = rng.nextInt(12);
        this.rotation = rng.nextInt(4);
        this.mirrored = rng.nextBoolean();
        int loX = 0;
        int hiX = 0;
        int loZ = 0;
        int hiZ = 0;
        if (!court.isEmpty()) {
            loX = hiX = court.get(0).getX();
            loZ = hiZ = court.get(0).getZ();
            for (BlockPos pos : court) {
                loX = Math.min(loX, pos.getX());
                hiX = Math.max(hiX, pos.getX());
                loZ = Math.min(loZ, pos.getZ());
                hiZ = Math.max(hiZ, pos.getZ());
            }
        }
        this.minX = loX;
        this.maxX = hiX;
        this.minZ = loZ;
        this.maxZ = hiZ;
        this.stats = stats;
    }

    /** Which of the twelve base templates this sitting selected. Test-visible. */
    public int template() {
        return template;
    }

    /** Clockwise quarter-turns applied to the base template. Test-visible. */
    public int rotation() {
        return rotation;
    }

    /** Whether the base template is mirrored before rotation. Test-visible. */
    public boolean mirrored() {
        return mirrored;
    }

    /** Target visual state for one court cell after template rotation/mirroring. */
    public int targetIndex(BlockPos pos) {
        int x = grid(pos.getX(), minX, maxX);
        int z = grid(pos.getZ(), minZ, maxZ);
        return transformedTarget(template, x, z, rotation, mirrored);
    }

    /** Rotation/mirroring contract for one 5x5 template cell. Package-visible for tests. */
    static int transformedTarget(int template, int x, int z, int rotation, boolean mirrored) {
        if (mirrored) {
            x = 4 - x;
        }
        for (int i = 0; i < rotation; i++) {
            int oldX = x;
            x = z;
            z = 4 - oldX;
        }
        return templateCell(template, x, z);
    }

    private static int grid(int value, int min, int max) {
        if (max <= min) {
            return 2;
        }
        double scaled = (value - min) * 5.0 / (max - min + 1);
        return Math.max(0, Math.min(4, (int) Math.floor(scaled)));
    }

    /** Base-template cell before rotation/mirroring. Package-visible for tests. */
    static int templateCell(int template, int x, int z) {
        int cx = x - 2;
        int cz = z - 2;
        int ringDistance = Math.max(Math.abs(cx), Math.abs(cz));
        int manhattan = Math.abs(cx) + Math.abs(cz);
        return switch (Math.floorMod(template, 12)) {
            case 0 -> z % 2 == 0 ? 1 : 3;          // horizontal wake
            case 1 -> x % 2 == 0 ? 1 : 3;          // vertical wake
            case 2 -> (x + z) % 2 == 0 ? 3 : 1;    // diagonal current
            case 3 -> ringDistance == 2 ? 2 : ringDistance == 1 ? 1 : 2;
            case 4 -> cx == 0 || cz == 0 ? 2 : 4;  // cardinal halo
            case 5 -> (x + z) % 2 == 0 ? 2 : 4;    // ring/hatch checker
            case 6 -> cx * cz >= 0 ? 1 : 4;        // opposing quadrants
            case 7 -> Math.abs(cx) == Math.abs(cz) ? 2 : 3;
            case 8 -> manhattan <= 1 ? 2 : z < 2 ? 1 : 3;
            case 9 -> ringDistance == 0 ? 2 : x < 2 ? 3 : 4;
            case 10 -> x == 0 || x == 4 || z == 0 || z == 4 ? 2 : (x + z) % 2 == 0 ? 1 : 4;
            default -> spiralCell(x, z);
        };
    }

    private static int spiralCell(int x, int z) {
        if (z == 0) {
            return 1;
        }
        if (x == 4 || z == 4) {
            return 3;
        }
        if (x == 0) {
            return 1;
        }
        if (z == 1) {
            return 4;
        }
        if (x == 3 || z == 3) {
            return 2;
        }
        return 1;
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
        boolean correct = next == targetIndex(pos);
        if (correct) {
            done.add(pos.immutable());
            StillPracticeFx.rakeGlow(player, sl, pos, next);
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
            // ghost motes sketch the per-cell target over unfinished court blocks
            for (BlockPos pos : court) {
                if (!done.contains(pos)) {
                    sendTargetMotes(sl, pos, targetIndex(pos));
                }
            }
        }
    }

    private static void sendTargetMotes(ServerLevel level, BlockPos pos, int target) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.02 + target * 0.025;
        double cz = pos.getZ() + 0.5;
        double[][] offsets = moteOffsets(target);
        for (double[] offset : offsets) {
            level.sendParticles(ParticleTypes.END_ROD,
                    cx + offset[0], cy, cz + offset[1], 1, 0, 0, 0, 0);
        }
    }

    /** Stroke offsets of one cell's motif; package-visible so the rank-2
     *  raked-line glow can lay its strokes over the same pattern. */
    static double[][] moteOffsets(int target) {
        return switch (target) {
            case 1 -> new double[][]{{-0.22, 0}, {0.22, 0}};
            case 2 -> new double[][]{{0, -0.2}, {0.2, 0}, {0, 0.2}, {-0.2, 0}};
            case 3 -> new double[][]{{-0.2, -0.2}, {0, 0}, {0.2, 0.2}};
            default -> new double[][]{{-0.2, -0.2}, {0.2, 0.2}, {-0.2, 0.2}, {0.2, -0.2}};
        };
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
