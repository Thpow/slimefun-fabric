package com.slimefun.fabric.still;

import java.util.Random;

/**
 * Prompt generators and scorers for the practices. Pure logic with an injectable
 * RNG so GameTests are deterministic; no world access. The server drives one
 * {@link Breath} per sitting and feeds it the player's observed sneak state.
 */
public final class StillPractice {

    private StillPractice() {}

    /**
     * Sitting practice: a breath ring swells and shrinks with a drifting period of
     * 3.5-6.5 s. Correct input: sneak held while swelling, released while shrinking.
     * Every tick is a sample; quality is the share of correct samples, scaled by a
     * timing-error penalty for slow corrections after each phase flip.
     */
    public static final class Breath {
        public static final int MIN_HALF_PERIOD = 35;  // 1.75 s half period -> 3.5 s cycle
        public static final int MAX_HALF_PERIOD = 65;  // 6.5 s cycle

        private final Random rng;
        private final int lengthTicks;
        private int tick = 0;
        private boolean swelling = true;
        private int phaseTicksLeft;
        private int correct = 0;
        private int samples = 0;
        private int sinceFlip = 0;
        private boolean flipAnswered = true;
        private long lastFlipStartTick = -1;
        private int responseCount = 0;
        private double timingPenaltySum = 0;

        // callbacks into the session for rolling stats
        public interface Listener {
            void onResponse(double millis, boolean correct);
            /** visual phase change so the session can animate the ring */
            void onPhase(boolean swelling, int phaseTicks);
        }

        private final Listener listener;

        public Breath(long seed, int lengthTicks, Listener listener) {
            this.rng = new Random(seed);
            this.lengthTicks = lengthTicks;
            this.listener = listener;
            this.phaseTicksLeft = nextHalfPeriod();
        }

        private int nextHalfPeriod() {
            return MIN_HALF_PERIOD + rng.nextInt(MAX_HALF_PERIOD - MIN_HALF_PERIOD + 1);
        }

        public boolean swelling() {
            return swelling;
        }

        int phaseTicksLeft() {
            return phaseTicksLeft;
        }

        public int tick() {
            return tick;
        }

        public boolean finished() {
            return tick >= lengthTicks;
        }

        public double progress() {
            return Math.min(1.0, (double) tick / lengthTicks);
        }

        /** Fraction of the current phase elapsed, 0..1 — the ring's swell animation. */
        public double phaseProgress(int phaseLen) {
            return phaseLen <= 0 ? 0 : 1.0 - (double) phaseTicksLeft / phaseLen;
        }

        /** quality so far, 0..1 */
        public double quality() {
            if (samples == 0) {
                return 0;
            }
            double accuracy = (double) correct / samples;
            double penalty = responseCount == 0 ? 0 : timingPenaltySum / responseCount;
            return Math.max(0.0, accuracy * (1.0 - Math.min(0.5, penalty)));
        }

        /**
         * Advances one server tick. {@code sneakHeld} is the player's observed state.
         * {@code responded} must be true on any tick the player changed input state
         * (drives the idle-timeout: no input change for 20 s ends the sitting).
         */
        public void advance(boolean sneakHeld) {
            if (finished()) {
                return;
            }
            tick++;
            samples++;
            boolean expect = swelling;
            if (sneakHeld == expect) {
                correct++;
                if (!flipAnswered) {
                    flipAnswered = true;
                    double millis = sinceFlip * 50.0;
                    responseCount++;
                    // slow corrections cost up to 0.5 quality share at 2+ seconds
                    timingPenaltySum += Math.min(1.0, sinceFlip / 40.0) * 0.5;
                    if (listener != null) {
                        listener.onResponse(millis, true);
                    }
                }
            } else if (!flipAnswered && sinceFlip > 40) {
                // never corrected within 2 s of the flip: count as a missed response once
                flipAnswered = true;
                responseCount++;
                timingPenaltySum += 0.5;
                if (listener != null) {
                    listener.onResponse(2000.0, false);
                }
            }
            sinceFlip++;
            phaseTicksLeft--;
            if (phaseTicksLeft <= 0) {
                swelling = !swelling;
                phaseTicksLeft = nextHalfPeriod();
                sinceFlip = 0;
                flipAnswered = false;
                lastFlipStartTick = tick;
                if (listener != null) {
                    listener.onPhase(swelling, phaseTicksLeft);
                }
            }
        }
    }
}
