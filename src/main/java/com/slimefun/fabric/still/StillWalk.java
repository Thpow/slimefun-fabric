package com.slimefun.fabric.still;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Slow walking practice (design 4.3 {@code walk}): lanterns in the garden glow
 * one at a time in a server-random order. The player must reach each within a
 * 4 second window without sprinting, jumping or exceeding 2.5 blocks/s.
 * Every leg is one prompt; quality is hits over completed legs.
 */
public final class StillWalk implements StillPath.Practice {

    public static final double MAX_SPEED = 2.5;
    public static final int WINDOW_TICKS = 80;
    public static final double ARRIVE_DIST = 2.2;
    public static final int MIN_LANTERNS = 3;

    private final List<BlockPos> lanterns;
    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private int tick;
    BlockPos target; // package-visible for GameTest driving
    private int legStart;
    int hits; // package-visible for GameTest diagnostics
    int legs;
    int violations;
    int timeouts;
    private Vec3 lastPos;
    private boolean airborne;

    public StillWalk(List<BlockPos> lanterns, long seed, int lengthTicks,
            StillPractice.Breath.Listener stats) {
        this.lanterns = new ArrayList<>(lanterns);
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
    }

    /** All tracked stone lanterns within {@code radius} of {@code centre}. */
    public static List<BlockPos> lanternsNear(ServerLevel level, BlockPos centre, int radius) {
        var storage = com.slimefun.fabric.SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        List<BlockPos> out = new ArrayList<>();
        for (String key : storage.keysWithId("STILL_STONE_LANTERN")) {
            BlockPos pos = StillSanctuary.parseKey(key, dim);
            if (pos != null && pos.distSqr(centre) <= (double) radius * radius) {
                out.add(pos);
            }
        }
        return out;
    }

    private void nextLeg(int now, Vec3 from) {
        legs++;
        BlockPos previous = target;
        if (lanterns.size() == 1) {
            target = lanterns.get(0);
        } else {
            do {
                target = lanterns.get(rng.nextInt(lanterns.size()));
            } while (target.equals(previous));
        }
        legStart = now;
        // the window scales with the leg: a walker at 2 blocks/s with half again
        // for turning and pauses — fixed windows make spread gardens unwalkable
        double dist = horizontalDist(from, target);
        legWindow = Math.max(WINDOW_TICKS, (int) (dist / 2.0 * 20.0 * 1.5));
    }
    private int legWindow = WINDOW_TICKS;

    @Override
    public void tick(ServerPlayer player, StillPath.Session session) {
        if (finished()) {
            return;
        }
        tick++;
        Vec3 pos = player.position();
        if (target == null) {
            nextLeg(tick, pos);
            lastPos = pos;
            return;
        }
        // speed + gait violations fail the leg immediately
        double speed = lastPos == null ? 0 : pos.distanceTo(lastPos) * 20.0;
        boolean jumped = !player.onGround() && airborne && pos.y > lastPos.y + 0.05;
        airborne = !player.onGround();
        if (speed > MAX_SPEED || player.isSprinting() || jumped) {
            violations++;
            record(2000.0, false);
            nextLeg(tick, pos);
        } else if (horizontalDist(pos, target) <= ARRIVE_DIST) {
            record((tick - legStart) * 50.0, true);
            hits++;
            nextLeg(tick, pos);
        } else if (tick - legStart > legWindow) {
            timeouts++;
            record(2000.0, false);
            nextLeg(tick, pos);
        }
        lastPos = pos;
        // lantern highlight: a small flame column over the target
        if (!Boolean.getBoolean("slimefun.gametest") && tick % 8 == 0
                && player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLAME,
                    target.getX() + 0.5, target.getY() + 1.2, target.getZ() + 0.5,
                    1, 0.05, 0.1, 0.05, 0);
        }
    }

    private double horizontalDist(Vec3 pos, BlockPos lantern) {
        double dx = pos.x - (lantern.getX() + 0.5);
        double dz = pos.z - (lantern.getZ() + 0.5);
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void record(double millis, boolean correct) {
        if (stats != null) {
            stats.onResponse(millis, correct);
        }
    }

    @Override
    public boolean finished() {
        return tick >= lengthTicks;
    }

    @Override
    public double progress() {
        return Math.min(1.0, (double) tick / lengthTicks);
    }

    @Override
    public double quality() {
        // legs counts the leg just started; the unfinished current leg is ignored
        int completed = Math.max(0, legs - 1);
        return completed == 0 ? 0 : (double) hits / completed;
    }

    @Override
    public String title() {
        return "Walking";
    }
}
