package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.horizons.FxTimeline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Rituals (design section 8, slice 4 scope): the alms bowl collects the
 * renunciation offering set, and completing a sitting within the sanctuary
 * consumes it — the rank gate is a state change on the player, never an item.
 *
 * <p>The bowl's contents live in its {@code machineState} as an
 * {@code offerings} list of {@code sfid:count} strings (counts folded by id).
 * Right-clicking the bowl with an item inserts one; right-clicking with an
 * empty hand reports the contents. There is no way to take items back out —
 * that is the point of an offering.
 *
 * <p>Deviation from the design: the rising item display and the walking
 * consecration ring are slice-5 rig work; the dissolution is an FxTimeline
 * burst at the bowl. The sutra shelf record is deferred with it.
 */
public final class StillRituals {

    private StillRituals() {}

    /** One item inserted into the bowl. Returns true when consumed from the hand. */
    public static boolean insertOffering(ServerPlayer player, BlockPos bowl, ItemStack held) {
        String sfId = SlimefunItems.idOf(held);
        if (sfId == null) {
            // vanilla items are offerings too, keyed by their registry id
            var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem());
            sfId = key == null ? null : key.toString().toUpperCase().replace(':', '_');
        }
        if (sfId == null) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        String key = bowlKey(player, bowl);
        CompoundTag state = storage.machineState(key);
        ListTag offerings = state.getListOrEmpty("offerings");
        List<String> folded = fold(offerings);
        boolean merged = false;
        for (int i = 0; i < folded.size(); i++) {
            String[] parts = folded.get(i).split(":");
            if (parts[0].equals(sfId)) {
                folded.set(i, sfId + ":" + (Integer.parseInt(parts[1]) + 1));
                merged = true;
                break;
            }
        }
        if (!merged) {
            folded.add(sfId + ":1");
        }
        ListTag out = new ListTag();
        for (String entry : folded) {
            out.add(StringTag.valueOf(entry));
        }
        state.put("offerings", out);
        storage.touchMachines();
        held.shrink(1);
        player.sendSystemMessage(Component.literal("§8The bowl accepts " + sfId + "."), true);
        return true;
    }

    /** Contents of the bowl as sfid -> count. */
    public static Map<String, Integer> offerings(CompoundTag state) {
        Map<String, Integer> out = new HashMap<>();
        for (String entry : fold(state.getListOrEmpty("offerings"))) {
            String[] parts = entry.split(":");
            if (parts.length == 2) {
                out.merge(parts[0], Integer.parseInt(parts[1]), Integer::sum);
            }
        }
        return out;
    }

    private static List<String> fold(ListTag list) {
        List<String> out = new ArrayList<>();
        for (Tag t : list) {
            t.asString().ifPresent(out::add);
        }
        return out;
    }

    public static String bowlKey(ServerPlayer player, BlockPos bowl) {
        return StillSanctuary.keyOf(player.level().dimension().identifier().toString(), bowl);
    }

    /**
     * Called when a practice completes: if the player's next rank's renunciation
     * set exactly matches the contents of any alms bowl within the sanctuary
     * radius, the offering is consumed and the rank is granted. Insight is still
     * spent. Returns true when a rank was granted.
     */
    public static boolean tryRenunciation(ServerPlayer player, BlockPos seat) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var view = storage.still(player.getUUID());
        int current = view.getIntOr("rank", 0);
        StillData.RankDef next = StillData.rank(current + 1);
        if (next == null) {
            return false;
        }
        Map<String, Integer> needed = new HashMap<>();
        for (StillData.RenounceItem cost : next.renunciation()) {
            needed.put(cost.sfId(), cost.count());
        }
        if (needed.isEmpty()) {
            return false;
        }
        String dim = player.level().dimension().identifier().toString();
        int radius = 48;
        for (String key : storage.keysWithId("STILL_ALMS_BOWL")) {
            BlockPos bowl = StillSanctuary.parseKey(key, dim);
            if (bowl == null || bowl.distSqr(seat) > (double) radius * radius) {
                continue;
            }
            CompoundTag state = storage.machineState(key);
            Map<String, Integer> contents = offerings(state);
            if (!contents.equals(needed)) {
                continue;
            }
            // exact match: attempt the rank-up through the shared cost path
            long costInsight = next.cost();
            if (view.getLongOr("insight", 0) < costInsight) {
                player.sendSystemMessage(Component.literal(
                        "§8The offering is complete, but the Insight is not — "
                                + costInsight + " needed."), true);
                return false;
            }
            String seatKey = view.getStringOr("seat", "");
            var seatState = seatKey.isEmpty() ? null : storage.machineStateOrNull(seatKey);
            int seatTier = seatState != null && seatState.getBooleanOr("consecrated", false)
                    ? seatState.getIntOr("tier", 0) : 0;
            if (seatTier < next.seat()) {
                player.sendSystemMessage(Component.literal(
                        "§8The offering is complete, but this rank needs a consecrated tier "
                                + next.seat() + " sanctuary."), true);
                return false;
            }
            state.remove("offerings");
            storage.touchMachines();
            storage.stillUpdate(player.getUUID(), still -> {
                still.putLong("insight", still.getLongOr("insight", 0) - costInsight);
                still.putInt("rank", current + 1);
            });
            if (player.level() instanceof ServerLevel sl) {
                FxTimeline.start(sl, Vec3.atCenterOf(bowl), "still_renunciation");
                FxTimeline.start(sl, Vec3.atCenterOf(bowl), "still_rank_up");
            }
            player.sendSystemMessage(Component.literal("§6The offering rises and is gone. "
                    + "§fYou are now " + next.name() + "§6, rank " + next.rank() + "."));
            return true;
        }
        return false;
    }
}
