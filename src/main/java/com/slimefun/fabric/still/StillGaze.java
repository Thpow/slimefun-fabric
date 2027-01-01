package com.slimefun.fabric.still;

import java.util.Random;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Mote gazing (design 4.3 {@code gaze}, rank 6): a single mote drifts on a
 * smooth random path through the garden. Every two seconds is a prompt: hit
 * when the crosshair is within 6 degrees of the mote. During blinks the mote
 * vanishes and the crosshair must be held still — moving it is a miss.
 */
public final class StillGaze implements StillPath.Practice {

    static final double HIT_DEGREES = 6.0;
    static final double BLINK_STILL_DEGREES = 2.0;
    static final int PROMPT_EVERY = 40;

    private final Vec3 centre;
    private final double radius;
    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private int tick;
    Vec3 mote; // package-visible for GameTest driving
    private Vec3 drift;
    private int hits;
    private int prompts;
    private int blinkUntil;
    private int nextBlink;
    private float blinkYaw;
    private float blinkPitch;

    public StillGaze(Vec3 centre, double radius, long seed, int lengthTicks,
            StillPractice.Breath.Listener stats) {
        this.centre = centre;
        this.radius = radius;
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
        this.nextBlink = 200 + rng.nextInt(200);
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
        if (mote == null) {
            mote = centre.add(rng.nextGaussian() * 2, 1.5 + rng.nextDouble(), rng.nextGaussian() * 2);
            drift = new Vec3(rng.nextGaussian(), rng.nextGaussian() * 0.3, rng.nextGaussian())
                    .normalize().scale(0.03);
            return;
        }
        // smooth random drift, bounded to the garden sphere
        drift = drift.add(rng.nextGaussian() * 0.01, rng.nextGaussian() * 0.004, rng.nextGaussian() * 0.01);
        if (drift.length() > 0.05) {
            drift = drift.normalize().scale(0.05);
        }
        mote = mote.add(drift);
        if (mote.distanceTo(centre) > radius) {
            drift = centre.subtract(mote).normalize().scale(0.04);
        }

        boolean blinking = tick < blinkUntil;
        if (!blinking && tick >= nextBlink) {
            blinkUntil = tick + 30 + rng.nextInt(30);
            nextBlink = blinkUntil + 200 + rng.nextInt(300);
            blinkYaw = player.getYRot();
            blinkPitch = player.getXRot();
        }

        if (tick % PROMPT_EVERY != 0) {
            return;
        }
        prompts++;
        if (blinking) {
            float dyaw = Math.abs(player.getYRot() - blinkYaw);
            float dpitch = Math.abs(player.getXRot() - blinkPitch);
            boolean held = dyaw <= BLINK_STILL_DEGREES && dpitch <= BLINK_STILL_DEGREES;
            if (held) {
                hits++;
            }
            record(held ? 300 : 2000.0, held);
        } else {
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            Vec3 to = mote.subtract(eye).normalize();
            double cos = Math.max(-1.0, Math.min(1.0, look.dot(to)));
            double deg = Math.toDegrees(Math.acos(cos));
            boolean hit = deg <= HIT_DEGREES;
            if (hit) {
                hits++;
            }
            record(hit ? 400 + deg * 50 : 2000.0, hit);
        }
        if (!Boolean.getBoolean("slimefun.gametest") && !blinking
                && player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, mote.x, mote.y, mote.z,
                    1, 0, 0, 0, 0);
        }
    }

    /** True while the mote is blinked out — package-visible for GameTest driving. */
    boolean blinking() {
        return tick < blinkUntil;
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
        return prompts == 0 ? 0 : (double) hits / prompts;
    }

    @Override
    public String title() {
        return "Gazing";
    }
}
