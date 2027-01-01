package com.slimefun.fabric.still;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Offering practice (design 4.3 {@code offer}, rank 4): light incense at the
 * burner, place an offering in the alms bowl, then follow three bows — each
 * cued by a bell tone, a bow is pitch down past 60 degrees held for a breath
 * and released. The offering is destroyed when the practice completes; its
 * count adds to the payout (design: base 6 + offering value, value 1 per item,
 * capped at 10 — documented deviation, the design does not price items).
 */
public final class StillOffer implements StillPath.Practice {

    public enum Step {INCENSE, OFFERING, BOWS, DONE}

    static final int BOW_HOLD_TICKS = 20;
    static final int BOW_WINDOW = 100;
    static final double BOW_PITCH = 60.0;
    static final int MAX_OFFERING_VALUE = 10;

    private final BlockPos burner;
    private final BlockPos bowl;
    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private Step step = Step.INCENSE;
    private int tick;
    private int bows;
    private long cueAt;
    int bowPhase; // package-visible for GameTest driving: 0 awaiting dip, 1 dipping, 2 awaiting rise
    private int dipTicks;
    private int hits;
    private int prompts;
    private int offeringValue;

    public StillOffer(BlockPos burner, BlockPos bowl, long seed, int lengthTicks,
            StillPractice.Breath.Listener stats) {
        this.burner = burner;
        this.bowl = bowl;
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
    }

    public Step step() {
        return step;
    }

    /** Incense click on the burner during step 1. */
    public boolean onIncense(ServerPlayer player, ItemStack held) {
        if (step != Step.INCENSE) {
            return false;
        }
        String id = com.slimefun.fabric.SlimefunItems.idOf(held);
        if (id == null || !id.startsWith("STILL_INCENSE_") || "STILL_INCENSE_BURNER".equals(id)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("§7The burner wants stick incense."), true);
            return true;
        }
        held.shrink(1);
        step = Step.OFFERING;
        hits++;
        prompts++;
        record(800, true);
        if (!Boolean.getBoolean("slimefun.gametest") && player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    burner.getX() + 0.5, burner.getY() + 1.0, burner.getZ() + 0.5,
                    4, 0.05, 0.15, 0.05, 0.01);
        }
        return true;
    }

    /** Offering click on the bowl during step 2 — the item is inserted now and
     *  destroyed at completion (never returned; a broken practice keeps it in
     *  the bowl, matching the renunciation semantics). */
    public boolean onOffering(ServerPlayer player, ItemStack held) {
        if (step != Step.OFFERING || held.isEmpty()) {
            return false;
        }
        // the offering is destroyed as it is given (deviation from the
        // bowl-hold-until-completion sequencing; the payout is identical)
        int count = Math.min(held.getCount(), MAX_OFFERING_VALUE);
        offeringValue = count;
        held.shrink(count);
        step = Step.BOWS;
        hits++;
        prompts++;
        record(800, true);
        cueAt = tick + 40 + rng.nextInt(40);
        return true;
    }

    public int offeringValue() {
        return offeringValue;
    }

    /** True while a bow cue is sounding and unanswered — package-visible for GameTest driving. */
    boolean cueActive() {
        return step == Step.BOWS && bowPhase == 0 && tick >= cueAt;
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
        if (step == Step.BOWS && bows < 3) {
            if (tick == cueAt && bowPhase == 0 && !Boolean.getBoolean("slimefun.gametest")) {
                // the bow cue is a bell tone at the burner (design 4.3)
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                        net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvents.BELL_BLOCK),
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        burner.getX() + 0.5, burner.getY() + 0.5, burner.getZ() + 0.5,
                        1.0f, 0.5f + bows * 0.2f, player.getRandom().nextLong()));
            }
            if (tick >= cueAt && bowPhase == 0) {
                // the tone has sounded; the dip window runs
                if (player.getXRot() >= BOW_PITCH) {
                    bowPhase = 1;
                    dipTicks = 0;
                    record((tick - cueAt) * 50.0, true);
                } else if (tick - cueAt > BOW_WINDOW) {
                    prompts++;
                    bowPhase = 0;
                    cueAt = tick + 60 + rng.nextInt(60);
                    record(2000.0, false);
                }
            } else if (bowPhase == 1) {
                if (player.getXRot() >= BOW_PITCH) {
                    dipTicks++;
                    if (dipTicks >= BOW_HOLD_TICKS) {
                        bowPhase = 2;
                    }
                } else {
                    // rose too early: the bow is broken
                    prompts++;
                    bowPhase = 0;
                    cueAt = tick + 60 + rng.nextInt(60);
                    record(2000.0, false);
                }
            } else if (bowPhase == 2) {
                if (player.getXRot() < BOW_PITCH - 15) {
                    bows++;
                    hits++;
                    prompts++;
                    bowPhase = 0;
                    cueAt = tick + 60 + rng.nextInt(80);
                }
            }
        }
    }

    @Override
    public boolean finished() {
        return step == Step.BOWS && bows >= 3 || tick >= lengthTicks;
    }

    @Override
    public double progress() {
        return Math.min(1.0, (double) tick / lengthTicks);
    }

    @Override
    public double quality() {
        // steps incense+offering are 2 of 5 prompts; the three bows the rest
        int total = Math.max(5, prompts);
        return Math.min(1.0, (double) hits / total);
    }

    /** Extra payout units from the offering's value (design: base + offering value). */
    public double bonusBase() {
        return Math.min(MAX_OFFERING_VALUE, offeringValue);
    }

    @Override
    public String title() {
        return "Offering";
    }
}
