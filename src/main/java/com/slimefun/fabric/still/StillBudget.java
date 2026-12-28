package com.slimefun.fabric.still;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Daily budget, rested bank, novelty decay and rolling response-time statistics.
 * Pure logic over the player's persisted {@code still} compound — no world access,
 * so GameTests drive it directly.
 *
 * Rested semantics (documented deviation, owner decision 6): a day's full-rate
 * allowance is {@code base + rested}. Whatever of that allowance is left unspent
 * at day rollover becomes the new rested bank, capped at {@code restedCapDays}
 * days of base budget.
 */
public final class StillBudget {

    private StillBudget() {}

    /** Rolls the stored state over to the given epoch day; returns true when the day changed. */
    public static boolean rollover(CompoundTag still, int day) {
        int last = still.getIntOr("day", -1);
        if (last == day) {
            return false;
        }
        if (last >= 0) {
            int allowance = StillData.budget.base() + still.getIntOr("rested", 0);
            int spent = still.getIntOr("spentToday", 0);
            int unused = Math.max(0, allowance - spent);
            int cap = StillData.budget.base() * StillData.budget.restedCapDays();
            // skipped days forfeit the banked remainder beyond one rollover: the cap
            // already bounds it, so only today's unused converts.
            still.putInt("rested", Math.min(cap, unused));
        }
        still.putInt("spentToday", 0);
        still.putInt("day", day);
        return true;
    }

    /** Full-rate allowance remaining today, in base Insight. */
    public static int allowance(CompoundTag still) {
        return StillData.budget.base() + still.getIntOr("rested", 0);
    }

    /** Budget multiplier for a gain starting at the player's current spend. */
    public static double budgetFactor(CompoundTag still) {
        int spent = still.getIntOr("spentToday", 0);
        int allow = allowance(still);
        if (spent < allow) {
            return 1.0;
        }
        if (spent < allow + StillData.budget.halfRate()) {
            return StillData.budget.halfFactor();
        }
        return StillData.budget.diminishedFactor();
    }

    /** Repetition decay: same practice twice in a row pays repeat2, three times repeat3. */
    public static double noveltyFactor(CompoundTag still, String practiceId) {
        List<String> recent = novelty(still);
        if (!recent.isEmpty() && recent.get(recent.size() - 1).equals(practiceId)) {
            if (recent.size() >= 2 && recent.get(recent.size() - 2).equals(practiceId)) {
                return StillData.noveltyRepeat3;
            }
            return StillData.noveltyRepeat2;
        }
        return 1.0;
    }

    public static List<String> novelty(CompoundTag still) {
        List<String> out = new ArrayList<>();
        for (Tag t : still.getListOrEmpty("novelty")) {
            t.asString().ifPresent(out::add);
        }
        return out;
    }

    /** Records a completed practice: base spend, novelty rotation. */
    public static void recordPractice(CompoundTag still, String practiceId, double baseSpent) {
        still.putInt("spentToday", still.getIntOr("spentToday", 0) + (int) Math.ceil(baseSpent));
        List<String> recent = new ArrayList<>(novelty(still));
        recent.add(practiceId);
        while (recent.size() > StillData.noveltyMemory) {
            recent.remove(0);
        }
        ListTag list = new ListTag();
        for (String id : recent) {
            list.add(StringTag.valueOf(id));
        }
        still.put("novelty", list);
    }

    /**
     * Rolling response-time statistics. Returns true when the player looks like a
     * machine: standard deviation under 15 ms over the last 40+ responses, or
     * perfect accuracy across more than 200 responses.
     */
    public static boolean grasping(CompoundTag still) {
        CompoundTag timing = still.getCompoundOrEmpty("timing");
        int n = timing.getIntOr("n", 0);
        if (n < 40) {
            return false;
        }
        double mean = timing.getDoubleOr("mean", 0);
        double var = timing.getDoubleOr("var", 0);
        if (Math.sqrt(var) < 15.0) {
            return true;
        }
        return n > 200 && timing.getIntOr("misses", 0) == 0 && mean >= 0;
    }

    /** Welford update of the rolling timing stats; {@code correct} false counts a miss. */
    public static void recordResponse(CompoundTag still, double millis, boolean correct) {
        CompoundTag timing = still.getCompoundOrEmpty("timing");
        int n = timing.getIntOr("n", 0);
        double mean = timing.getDoubleOr("mean", 0);
        double m2 = timing.getDoubleOr("var", 0) * Math.max(0, n - 1);
        n++;
        double delta = millis - mean;
        mean += delta / n;
        m2 += delta * (millis - mean);
        timing.putInt("n", n);
        timing.putDouble("mean", mean);
        timing.putDouble("var", n > 1 ? m2 / (n - 1) : 0);
        if (!correct) {
            timing.putInt("misses", timing.getIntOr("misses", 0) + 1);
        }
        still.put("timing", timing);
    }
}
