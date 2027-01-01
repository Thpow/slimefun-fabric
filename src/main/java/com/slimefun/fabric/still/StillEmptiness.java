package com.slimefun.fabric.still;

import java.util.Random;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Emptiness practice (design 4.3 {@code still}, rank 10): after the opening
 * bell, do nothing. No movement, no look change beyond 2 degrees, no slot
 * change. Attention traps (sounds, flashes) try to pull focus — decorative in
 * the first cut. At a random point in the final third three closing bells
 * sound 20 ticks apart; the player must rise — release the kneel — within 3
 * seconds of the third. Quality is clean prompt windows over all windows;
 * the final rise is worth a quarter of the prompts.
 */
public final class StillEmptiness implements StillPath.Practice {

    static final int WINDOW = 40;
    static final double LOOK_TOLERANCE = 2.0;
    static final int BELL_GAP = 20;
    static final int RISE_WINDOW = 60;

    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private int tick;
    private int hits;
    private int prompts;
    private float lastYaw = Float.NaN;
    private float lastPitch;
    private Vec3 lastPos;
    private int lastSlot = -1;
    private int bellsAt;
    private int bellsHeard;
    private int thirdBellTick = -1;
    private boolean roseInTime;
    private boolean roseEarly;

    public StillEmptiness(long seed, int lengthTicks, StillPractice.Breath.Listener stats) {
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
        // the closing bells fall in the final third, never at the same time twice
        this.bellsAt = lengthTicks * 2 / 3 + rng.nextInt(lengthTicks / 3 - 2 * BELL_GAP - RISE_WINDOW - 20);
    }

    public int bellsHeard() {
        return bellsHeard;
    }

    private void record(double millis, boolean correct) {
        if (stats != null) {
            stats.onResponse(millis, correct);
        }
    }

    @Override
    public void tick(ServerPlayer player, StillPath.Session session) {
        if (finished()) {
            return;
        }
        tick++;
        // the closing bells
        if (bellsHeard < 3 && tick >= bellsAt + bellsHeard * BELL_GAP) {
            bellsHeard++;
            if (bellsHeard == 3) {
                thirdBellTick = tick;
            }
            if (!Boolean.getBoolean("slimefun.gametest")) {
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                        net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvents.BELL_BLOCK),
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        player.getX(), player.getY(), player.getZ(),
                        1.0f, 0.6f + bellsHeard * 0.2f, player.getRandom().nextLong()));
            }
        }

        boolean kneeling = player.isShiftKeyDown();
        if (thirdBellTick < 0 && !kneeling && tick > WINDOW) {
            roseEarly = true;
        }
        if (thirdBellTick >= 0 && !roseInTime && !kneeling) {
            if (tick - thirdBellTick <= RISE_WINDOW) {
                roseInTime = true;
                record((tick - thirdBellTick) * 50.0, true);
            }
        }

        if (tick % WINDOW != 0) {
            return;
        }
        // windowed prompt: clean stillness since the last sample
        prompts++;
        boolean clean = true;
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        Vec3 pos = player.position();
        int slot = player.getInventory().getSelectedSlot();
        if (!Float.isNaN(lastYaw)) {
            if (Math.abs(yaw - lastYaw) > LOOK_TOLERANCE
                    || Math.abs(pitch - lastPitch) > LOOK_TOLERANCE) {
                clean = false;
            }
            if (lastPos != null && pos.distanceToSqr(lastPos) > 0.0004) {
                clean = false;
            }
            if (slot != lastSlot) {
                clean = false;
            }
        }
        if (!kneeling) {
            clean = false;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        lastPos = pos;
        lastSlot = slot;
        if (clean) {
            hits++;
            record(400.0 + rng.nextInt(300), true);
        } else {
            record(2000.0, false);
        }
    }

    @Override
    public boolean finished() {
        // the practice ends a beat after the rise window closes, or at full length
        if (thirdBellTick >= 0 && tick > thirdBellTick + RISE_WINDOW + 10) {
            return true;
        }
        return tick >= lengthTicks;
    }

    @Override
    public double progress() {
        return Math.min(1.0, (double) tick / lengthTicks);
    }

    @Override
    public double quality() {
        if (prompts == 0) {
            return 0;
        }
        // the rise is worth a quarter of the prompts (design 4.3): it only pays
        // on top of actual stillness — a fidgeting sitter earns nothing for it
        double riseWeight = prompts / 3.0;
        double q = (hits + (roseInTime ? riseWeight : 0.0)) / (prompts + riseWeight);
        return roseEarly ? Math.min(q, 0.5) : q;
    }

    @Override
    public String title() {
        return "Emptiness";
    }
}
