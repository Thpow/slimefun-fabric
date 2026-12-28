package com.slimefun.fabric.still;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Bell round (design 4.3 {@code chant}, rank 8): the bells around the court
 * sound a short phrase; the player repeats it by striking the same bells in
 * order. Phrases lengthen from 3 toward 9 notes over the session. The listen
 * phase plays one note every 15 ticks; the response phase then waits for the
 * clicks. Quality is correct notes over prompted notes.
 */
public final class StillChant implements StillPath.Practice {

    static final int NOTE_TICKS = 15;
    static final int RESPONSE_WINDOW = 200;

    private final List<BlockPos> bells;
    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private int tick;
    private List<BlockPos> phrase = new ArrayList<>();
    int responseIndex; // package-visible for GameTest driving
    private int listenTicks;
    private boolean responding;
    private int responseStart;
    private int notesHit;
    private int notesPrompted;
    private int phraseLength = 3;
    private int phrasesDone;

    public StillChant(List<BlockPos> bells, long seed, int lengthTicks,
            StillPractice.Breath.Listener stats) {
        this.bells = new ArrayList<>(bells);
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
    }

    public List<BlockPos> phrase() {
        return phrase;
    }

    public boolean responding() {
        return responding;
    }

    private void newPhrase() {
        phrase = new ArrayList<>();
        int len = Math.min(9, 3 + phrasesDone / 2);
        for (int i = 0; i < len; i++) {
            phrase.add(bells.get(rng.nextInt(bells.size())));
        }
        phraseLength = len;
        listenTicks = 0;
        responding = false;
        responseIndex = 0;
    }

    /** one bell note: pitch keyed to the bell's index in the round so every
     *  bell sounds distinct and consistent within a sitting */
    private void ring(ServerPlayer player, BlockPos bell) {
        int index = bells.indexOf(bell);
        float pitch = 0.6f + Math.max(0, index) * 0.25f;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvents.BELL_BLOCK),
                net.minecraft.sounds.SoundSource.PLAYERS,
                bell.getX() + 0.5, bell.getY() + 0.5, bell.getZ() + 0.5,
                1.0f, pitch, player.getRandom().nextLong()));
    }

    private void record(double millis, boolean correct) {
        if (stats != null) {
            stats.onResponse(millis, correct);
        }
    }

    /** A bell click routed from the session: right bell advances, wrong misses. */
    public boolean onBellStrike(ServerPlayer player, BlockPos bell) {
        if (!responding || responseIndex >= phrase.size()) {
            return true;
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            ring(player, bell);
        }
        notesPrompted++;
        if (phrase.get(responseIndex).equals(bell)) {
            notesHit++;
            record((tick - responseStart) * 50.0, true);
        } else {
            record(2000.0, false);
        }
        responseIndex++;
        responseStart = tick;
        return true;
    }

    @Override
    public void tick(ServerPlayer player, StillPath.Session session) {
        if (finished()) {
            return;
        }
        tick++;
        if (phrase.isEmpty()) {
            newPhrase();
            return;
        }
        if (!responding) {
            listenTicks++;
            // the bells sound the phrase one note at a time — each bell keeps
            // its own pitch across the whole round so the player can tell them
            // apart, and the same pitch answers back on a strike
            if (!Boolean.getBoolean("slimefun.gametest")) {
                int note = listenTicks / NOTE_TICKS;
                int prev = (listenTicks - 1) / NOTE_TICKS;
                if (note != prev && note < phrase.size()) {
                    ring(player, phrase.get(note));
                }
            }
            if (listenTicks >= phrase.size() * NOTE_TICKS + 20) {
                responding = true;
                responseStart = tick;
            }
            return;
        }
        if (responseIndex >= phrase.size()) {
            phrasesDone++;
            newPhrase();
            return;
        }
        if (tick - responseStart > RESPONSE_WINDOW) {
            // the unanswered note is a miss; move on
            notesPrompted++;
            record(2000.0, false);
            responseIndex++;
            responseStart = tick;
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
        return notesPrompted == 0 ? 0 : (double) notesHit / notesPrompted;
    }

    @Override
    public String title() {
        return "Bell Round";
    }
}
