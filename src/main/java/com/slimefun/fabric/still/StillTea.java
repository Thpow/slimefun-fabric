package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunItems;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;

/**
 * Tea ceremony (design 4.3 {@code tea}), a five-step server-prompted sequence
 * at the tea table:
 * <ol>
 *   <li>place a hand-picked leaf</li>
 *   <li>pour water (a water bottle is consumed)</li>
 *   <li>wait for the steam to turn from grey to white — acting early ruins the step</li>
 *   <li>whisk exactly as many times as the bell chimed (2-7, server random)</li>
 *   <li>serve with an empty hand inside the window</li>
 * </ol>
 * Quality is the weighted share of correct steps. A flawless ceremony leaves
 * one {@code STILL_CEREMONIAL_TEA} with the player — the only way the item is
 * ever made (no machine recipe exists, enforced by lint).
 *
 * <p>Deviation from the design: the "turn the bowl to face the guest seat"
 * motion is folded into the serve step (a bow — sneak — while serving), since
 * item-display bowl rotation is slice-5 rig work.
 */
public final class StillTea implements StillPath.Practice {

    public enum Step { LEAF, POUR, STEEP, WHISK, SERVE, DONE }

    private final BlockPos table;
    private final int lengthTicks;
    private final Random rng;
    private final StillPractice.Breath.Listener stats;
    private int tick;
    private Step step = Step.LEAF;
    private int stepStart;
    private int steepTicks;
    private int chimes;
    private int chimesPlayed;
    private int whiskCount;
    private int whiskWindow;
    private int serveWindow;
    private boolean steepedClean = true;
    private double stepScore;
    private int stepsScored;
    private boolean served;

    public StillTea(BlockPos table, long seed, int lengthTicks, StillPractice.Breath.Listener stats) {
        this.table = table.immutable();
        this.lengthTicks = lengthTicks;
        this.rng = new Random(seed);
        this.stats = stats;
        this.steepTicks = 200 + rng.nextInt(200);
        this.chimes = 2 + rng.nextInt(6);
    }

    public Step step() {
        return step;
    }

    public int chimes() {
        return chimes;
    }

    private void score(double value) {
        stepScore += value;
        stepsScored++;
    }

    private void advance(Step next) {
        step = next;
        stepStart = tick;
    }

    private void record(double millis, boolean correct) {
        if (stats != null) {
            stats.onResponse(millis, correct);
        }
    }

    /** true when the stack is a plain water bottle */
    public static boolean isWaterBottle(ItemStack stack) {
        if (!stack.is(Items.POTION)) {
            return false;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents != null && contents.potion().orElse(null) == Potions.WATER;
    }

    /**
     * Routes a table click into the ceremony. Returns true when the click was
     * consumed as a ceremony action (right or wrong).
     */
    public boolean onTableUse(ServerPlayer player, ItemStack held) {
        if (finished()) {
            return false;
        }
        String sfId = SlimefunItems.idOf(held);
        switch (step) {
            case LEAF -> {
                if ("STILL_HANDPICKED_LEAF".equals(sfId)) {
                    held.shrink(1);
                    record((tick - stepStart) * 50.0, true);
                    score(1.0);
                    advance(Step.POUR);
                    message(player, "§8The leaf settles. Pour the water.");
                    return true;
                }
            }
            case POUR -> {
                if (isWaterBottle(held)) {
                    held.shrink(1);
                    if (player.getInventory().add(new ItemStack(Items.GLASS_BOTTLE))) {
                        // bottle returned
                    }
                    record((tick - stepStart) * 50.0, true);
                    score(1.0);
                    advance(Step.STEEP);
                    message(player, "§8The steam is grey. Wait for white.");
                    return true;
                }
            }
            case STEEP -> {
                // any action during the steep ruins it
                steepedClean = false;
                record(2000.0, false);
                message(player, "§8Too eager. The steam scatters.");
                return true;
            }
            case WHISK -> {
                if ("STILL_WHISK".equals(sfId) && whiskWindow > 0) {
                    whiskCount++;
                    record((tick - stepStart) * 50.0, whiskCount <= chimes);
                    message(player, "§8Whisked " + whiskCount + ".");
                    return true;
                }
            }
            case SERVE -> {
                if (held.isEmpty()) {
                    boolean bowed = player.isShiftKeyDown();
                    score(bowed ? 1.0 : 0.5);
                    record((tick - stepStart) * 50.0, true);
                    served = true;
                    step = Step.DONE;
                    // audio identity: the closing breath of the ceremony — pure
                    // flourish, pack-layered; timing-cue bells stay vanilla
                    if (player.level() instanceof ServerLevel sl) {
                        com.slimefun.fabric.horizons.SnhSounds.play(sl, table, "still_breath");
                        var storage = com.slimefun.fabric.SlimefunStorage.get(player.level().getServer());
                        if (quality() >= 0.99 && StillPath.rank(storage, player.getUUID()) >= 4
                                && StillVisuals.on(storage, player.getUUID(), StillVisuals.Visual.WISPS)) {
                            StillWisps.spawnFlawless(sl, table);
                        }
                    }
                    if (quality() >= 0.99) {
                        player.getInventory().add(SlimefunItems.stack("STILL_CEREMONIAL_TEA", 1));
                        message(player, "§8A flawless ceremony. The tea is yours.");
                    } else {
                        message(player, "§8The tea is spent in practice.");
                    }
                    return true;
                }
            }
            default -> {
            }
        }
        return false;
    }

    private void message(ServerPlayer player, String text) {
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(text), true);
    }

    @Override
    public void tick(ServerPlayer player, StillPath.Session session) {
        if (finished()) {
            return;
        }
        tick++;
        if (player.level() instanceof ServerLevel sl && !Boolean.getBoolean("slimefun.gametest")) {
            particles(sl);
        }
        switch (step) {
            case STEEP -> {
                if (tick - stepStart >= steepTicks) {
                    // the steam turns white; the bell chimes the whisk count
                    if (steepedClean) {
                        score(1.0);
                    } else {
                        score(0.0);
                    }
                    advance(Step.WHISK);
                    chimesPlayed = 0;
                    whiskWindow = 160 + chimes * 12;
                    message(player, "§8White steam. Listen for the bell.");
                }
            }
            case WHISK -> {
                int elapsed = tick - stepStart;
                // chimes sound one per 12 ticks at the start of the step
                if (chimesPlayed < chimes && elapsed >= (chimesPlayed + 1) * 12) {
                    chimesPlayed++;
                    if (player.level() instanceof ServerLevel sl) {
                        sl.playSound(null, table, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.8f,
                                1.2f + chimesPlayed * 0.05f);
                    }
                }
                if (--whiskWindow <= 0) {
                    int diff = Math.abs(whiskCount - chimes);
                    score(diff == 0 ? 1.0 : Math.max(0.0, 1.0 - (double) diff / chimes));
                    advance(Step.SERVE);
                    serveWindow = 100;
                    message(player, "§8Bow and serve with an empty hand.");
                }
            }
            case SERVE -> {
                if (--serveWindow <= 0) {
                    score(0.0);
                    step = Step.DONE;
                }
            }
            default -> {
            }
        }
    }

    private void particles(ServerLevel sl) {
        if (step == Step.STEEP) {
            boolean white = tick - stepStart >= steepTicks - 20;
            var type = white ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.SMOKE;
            if (tick % 10 == 0) {
                sl.sendParticles(type, table.getX() + 0.5, table.getY() + 1.1,
                        table.getZ() + 0.5, 1, 0.02, 0.05, 0.02, 0);
            }
        }
    }

    @Override
    public boolean finished() {
        return step == Step.DONE || tick >= lengthTicks;
    }

    @Override
    public double progress() {
        return Math.min(1.0, (double) tick / lengthTicks);
    }

    @Override
    public double quality() {
        // five scored steps; unscored steps count zero once done
        return stepScore / 5.0;
    }

    public boolean served() {
        return served;
    }

    @Override
    public String title() {
        return "Tea";
    }
}
