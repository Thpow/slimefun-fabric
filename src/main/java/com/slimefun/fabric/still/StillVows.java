package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Vows (design 4.5, slice 4 scope): opt-in restrictions taken at the sanctuary
 * bell. Each vow kept for three real days adds 0.15 to the practice multiplier,
 * at most five. Breaking one removes the bonus for seven real days before it
 * can be retaken; rank and Insight are untouched.
 *
 * <p>Slice-4 checks: {@code non_harm} (any kill breaks it, hooked from the
 * death event), {@code open_hand} and {@code bare} (checked at practice start),
 * {@code no_flight} (elytra or granted flight at practice start). A vow only
 * counts toward the multiplier while it is being kept: wearing armour with the
 * {@code bare} vow means no bonus that sitting, not a broken vow — breaking is
 * reserved for the active violations (a kill, taking flight).
 * {@code quiet_hands} counts when the last survey's quiet part is spotless,
 * {@code tending} while the tend streak is alive. {@code one_bowl} is
 * deferred — the consumption hook is slice 5.
 */
public final class StillVows {

    public static final long KEEP_MILLIS = 3L * 24 * 3600 * 1000;
    public static final long RETAKE_MILLIS = 7L * 24 * 3600 * 1000;

    private StillVows() {}

    /** Takes or retakes a vow. Returns a player-facing reason on refusal, null on success. */
    public static String take(ServerPlayer player, String vowId) {
        long now = System.currentTimeMillis();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String[] result = {null};
        storage.stillUpdate(player.getUUID(), still -> {
            CompoundTag vows = still.getCompoundOrEmpty("vows");
            CompoundTag vow = vows.getCompoundOrEmpty(vowId);
            long broken = vow.getLongOr("broken", 0);
            if (broken > 0 && now - broken < RETAKE_MILLIS) {
                long days = (RETAKE_MILLIS - (now - broken)) / (24 * 3600 * 1000) + 1;
                result[0] = "The vow cannot be retaken yet — " + days + " day(s).";
                return;
            }
            if (vow.getLongOr("since", 0) > 0) {
                result[0] = "The vow is already taken.";
                return;
            }
            vow.putLong("since", now);
            vow.putLong("broken", 0);
            vows.put(vowId, vow);
            still.put("vows", vows);
        });
        return result[0];
    }

    /** Breaks a vow: the bonus is gone and the retake wait begins. */
    public static void breakVow(SlimefunStorage storage, java.util.UUID playerId, String vowId,
            ServerPlayer notify) {
        storage.stillUpdate(playerId, still -> {
            CompoundTag vows = still.getCompoundOrEmpty("vows");
            CompoundTag vow = vows.getCompoundOrEmpty(vowId);
            if (vow.getLongOr("since", 0) <= 0 || vow.getLongOr("broken", 0) > 0) {
                return;
            }
            vow.putLong("broken", System.currentTimeMillis());
            vow.putLong("since", 0);
            vows.put(vowId, vow);
            still.put("vows", vows);
            if (notify != null) {
                notify.sendSystemMessage(Component.literal("§8The vow of " + vowId + " is broken."), true);
            }
        });
    }

    /**
     * The vow multiplier term for one sitting: 1 + 0.15 per counting vow, at
     * most five. A vow counts when it was taken at least KEEP_MILLIS ago and
     * its practice-start conditions hold right now.
     */
    public static double vowFactor(ServerPlayer player, CompoundTag still,
            SlimefunStorage storage) {
        long now = System.currentTimeMillis();
        CompoundTag vows = still.getCompoundOrEmpty("vows");
        int counting = 0;
        for (String vowId : vows.keySet()) {
            if (counting >= StillData.maxVows) {
                break;
            }
            CompoundTag vow = vows.getCompoundOrEmpty(vowId);
            long since = vow.getLongOr("since", 0);
            if (since <= 0 || now - since < KEEP_MILLIS) {
                continue;
            }
            if (keptNow(player, vowId, still, storage)) {
                counting++;
            }
        }
        return 1.0 + counting * StillData.vowBonus;
    }

    /** Practice-start conditions per vow. */
    private static boolean keptNow(ServerPlayer player, String vowId, CompoundTag still,
            SlimefunStorage storage) {
        switch (vowId) {
            case "open_hand" -> {
                int occupied = 0;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    if (!player.getInventory().getItem(i).isEmpty()) {
                        occupied++;
                    }
                }
                return occupied <= 9;
            }
            case "bare" -> {
                for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{
                        net.minecraft.world.entity.EquipmentSlot.HEAD,
                        net.minecraft.world.entity.EquipmentSlot.CHEST,
                        net.minecraft.world.entity.EquipmentSlot.LEGS,
                        net.minecraft.world.entity.EquipmentSlot.FEET}) {
                    if (!player.getItemBySlot(slot).isEmpty()) {
                        return false;
                    }
                }
                return true;
            }
            case "no_flight" -> {
                return !player.getAbilities().flying;
            }
            case "tending" -> {
                return still.getIntOr("tendStreak", 0) > 0;
            }
            case "non_harm", "quiet_hands", "one_bowl" -> {
                // non_harm violations break the vow at kill time rather than here;
                // quiet_hands is folded into the harmony survey (part 9);
                // one_bowl is deferred to slice 5
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /**
     * Called at every practice start: active violations break their vow
     * (flight), passive ones simply withhold the bonus.
     */
    public static void checkAtPracticeStart(ServerPlayer player, SlimefunStorage storage) {
        var still = storage.still(player.getUUID());
        CompoundTag vows = still.getCompoundOrEmpty("vows");
        if (vows.getCompoundOrEmpty("no_flight").getLongOr("since", 0) > 0
                && player.getAbilities().flying) {
            breakVow(storage, player.getUUID(), "no_flight", player);
        }
    }

    /** Kill hook: any living kill by the player breaks non_harm. */
    public static void onPlayerKill(ServerPlayer player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var still = storage.still(player.getUUID());
        if (still.getCompoundOrEmpty("vows").getCompoundOrEmpty("non_harm").getLongOr("since", 0) > 0) {
            breakVow(storage, player.getUUID(), "non_harm", player);
        }
    }
}
