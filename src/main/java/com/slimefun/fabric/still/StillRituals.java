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
 * burst at the bowl. The sutra shelf's visible ledger projection lives in
 * {@link StillLedger}.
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

    /**
     * Release ritual (design 8): a FILLED soul jar or a captured-entity item
     * opened at the bowl frees the mob alive in SOUL particles and pays as a
     * high-value offering — inside the same budget, novelty and multiplier
     * path as practices. Returns true when the held item was a release.
     */
    public static boolean tryRelease(ServerPlayer player, net.minecraft.core.BlockPos bowl,
            net.minecraft.world.item.ItemStack held) {
        String id = com.slimefun.fabric.SlimefunItems.idOf(held);
        // the bowl honors the same release gates as the normal Mob Capturer
        // path — a disabled or research-locked egg must not hatch anywhere
        if (id != null && id.startsWith("MOB_EGG_")
                && player.level() instanceof ServerLevel level0
                && (com.slimefun.fabric.SlimefunItems.disabledFor(level0.getServer(), id)
                        || !com.slimefun.fabric.Researches.isUnlocked(player, id))) {
            // the egg stays in hand — returning true here keeps it out of the
            // offering slot, where it would be destroyed with its captured mob
            player.sendSystemMessage(Component.literal(
                    "§8The bowl will not take this creature."), true);
            return true;
        }
        String mobId = null;
        boolean jar = false;
        if (id != null && id.startsWith("FILLED_") && id.endsWith("_SOUL_JAR")) {
            mobId = id.substring("FILLED_".length(), id.length() - "_SOUL_JAR".length())
                    .toLowerCase(java.util.Locale.ROOT);
            jar = true;
        }
        net.minecraft.nbt.CompoundTag savedMob = null;
        if (mobId == null) {
            var data = held.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (data != null) {
                var tag = data.copyTag();
                if (tag.contains("captured_entity")) {
                    mobId = tag.getStringOr("captured_entity", "");
                } else if (tag.contains("mobcapturer_entity")) {
                    // Mob Capturer eggs carry the full mob NBT — the freed mob
                    // comes back exactly as it was caught
                    var saved = tag.getCompound("mobcapturer_entity").orElse(null);
                    if (saved != null && saved.contains("id")) {
                        mobId = saved.getStringOr("id", "");
                        savedMob = saved;
                    }
                }
            }
        }
        if (mobId == null || mobId.isEmpty()) {
            return false;
        }
        var type = com.slimefun.fabric.EntityLookup.byId(mobId);
        if (type == null || !(player.level() instanceof net.minecraft.server.level.ServerLevel sl)) {
            return false;
        }
        var entity = type.create(sl, net.minecraft.world.entity.EntitySpawnReason.NATURAL);
        if (entity == null) {
            return false;
        }
        if (savedMob != null) {
            entity.load(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING, entity.registryAccess(), savedMob));
        }
        entity.snapTo(bowl.getX() + 0.5, bowl.getY() + 1.2, bowl.getZ() + 0.5);
        if (!sl.addFreshEntity(entity)) {
            return false;
        }
        held.shrink(1);
        if (jar) {
            String emptyId = id.substring("FILLED_".length());
            var empty = com.slimefun.fabric.SlimefunItems.stack(emptyId, 1);
            if (!empty.isEmpty() && !player.getInventory().add(empty)) {
                player.drop(empty, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                    bowl.getX() + 0.5, bowl.getY() + 1.0, bowl.getZ() + 0.5,
                    24, 0.3, 0.4, 0.3, 0.02);
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        storage.stillUpdate(player.getUUID(), still -> {
            com.slimefun.fabric.still.StillBudget.rollover(still,
                    StillPath.dayOf(player.level()));
            double quality = 1.0;
            if (com.slimefun.fabric.still.StillBudget.grasping(still)) {
                quality *= 0.25;
            }
            StillData.load();
            StillData.PracticeDef def = StillData.practices.get("offer");
            double base = def != null ? def.base() + 10.0 : 16.0;
            double budgetFactor = com.slimefun.fabric.still.StillBudget.budgetFactor(still);
            double noveltyFactor = com.slimefun.fabric.still.StillBudget.noveltyFactor(still, "offer");
            double multiplier = StillPath.multiplier(player, still, storage);
            long gain = Math.round(base * quality * budgetFactor * noveltyFactor * multiplier);
            if (gain > 0) {
                still.putLong("insight", still.getLongOr("insight", 0) + gain);
                still.putLong("insightTotal", still.getLongOr("insightTotal", 0) + gain);
                com.slimefun.fabric.still.StillBudget.recordPractice(still, "offer", base);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "§8The creature goes free. +" + gain + " Insight."), true);
            }
        });
        return true;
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
            return tryKalpa(player, seat);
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
            if (next.rank() == 13 && !ceremonies.containsKey(player.getUUID())) {
                // the ascension must begin at the consecrated seat — a sitting
                // finished elsewhere neither starts the ceremony nor spends the
                // offering, or a keeper who never moved would forfeit everything
                var seatPos0 = seatKey.isEmpty() ? null
                        : StillSanctuary.parseKey(seatKey,
                                player.level().dimension().identifier().toString());
                BlockPos anchor0 = seatPos0 != null ? seatPos0 : seat;
                if (player.blockPosition().distSqr(anchor0) > 16.0 * 16.0) {
                    player.sendSystemMessage(Component.literal(
                            "§8The final ascension must be taken at the consecrated seat."), true);
                    return false;
                }
            }
            state.remove("offerings");
            storage.touchMachines();
            if (next.rank() == 13 && !ceremonies.containsKey(player.getUUID())) {
                // the final ascension is a ten-breath ceremony, not a moment:
                // the offering and the Insight are spent now, the rank is
                // granted only when the player stays with it to the end
                storage.stillUpdate(player.getUUID(), still ->
                        still.putLong("insight", still.getLongOr("insight", 0) - costInsight));
                BlockPos anchor = seat;
                var seatPos = seatKey.isEmpty() ? null
                        : StillSanctuary.parseKey(seatKey,
                                player.level().dimension().identifier().toString());
                if (seatPos != null) {
                    anchor = seatPos;
                }
                ceremonies.put(player.getUUID(), new Ceremony(
                        player.tickCount + 200, anchor.immutable(), bowl.immutable(), next));
                if (player.level() instanceof ServerLevel sl) {
                    FxTimeline.start(sl, Vec3.atCenterOf(seat), "still_ascension");
                    FxTimeline.start(sl, Vec3.atCenterOf(bowl), "still_renunciation");
                }
                player.sendSystemMessage(Component.literal(
                        "§6The offering rises. §fStay with it — ten breaths."));
                return true;
            }
            storage.stillUpdate(player.getUUID(), still -> {
                still.putLong("insight", still.getLongOr("insight", 0) - costInsight);
                still.putInt("rank", current + 1);
            });
            // the sutra shelf gains a book — recorded on the nearest shelf's
            // machine state and projected into the world by StillLedger
            String shelfKey = null;
            for (String shelfScan : storage.keysWithId("STILL_SUTRA_SHELF")) {
                net.minecraft.core.BlockPos shelfPos = StillSanctuary.parseKey(shelfScan,
                        player.level().dimension().identifier().toString());
                if (shelfPos != null && shelfPos.distSqr(seat) <= 32.0 * 32.0) {
                    shelfKey = shelfScan;
                    break;
                }
            }
            if (shelfKey != null) {
                var shelfState = storage.machineState(shelfKey);
                var sutras = shelfState.getListOrEmpty("sutras");
                var entry = new net.minecraft.nbt.CompoundTag();
                entry.putInt("rank", current + 1);
                entry.putString("player", player.getName().getString());
                entry.putLong("at", System.currentTimeMillis());
                sutras.add(entry);
                shelfState.put("sutras", sutras);
                storage.touchMachines();
                net.minecraft.core.BlockPos shelfPos = StillSanctuary.parseKey(shelfKey,
                        player.level().dimension().identifier().toString());
                if (shelfPos != null && player.level() instanceof ServerLevel shelfLevel) {
                    StillLedger.refresh(shelfLevel, shelfPos);
                }
            }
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

    /**
     * Post-rank-13 Kalpa ritual (design 9.3): same alms-bowl renunciation
     * grammar as ranks, but the single demanded high-tier offering is chosen
     * deterministically by the server from data. No new power is granted —
     * only the prestige count whose small cosmetic effects are read elsewhere.
     */
    private static boolean tryKalpa(ServerPlayer player, BlockPos seat) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        var view = storage.still(player.getUUID());
        if (view.getIntOr("rank", 0) < 13) {
            return false;
        }
        int currentKalpa = view.getIntOr("kalpa", 0);
        StillData.RenounceItem demand = StillData.kalpaRenunciation(player.getUUID(), currentKalpa);
        if (demand == null) {
            return false;
        }
        Map<String, Integer> needed = Map.of(demand.sfId(), demand.count());
        String dim = player.level().dimension().identifier().toString();
        int radius = 48;
        for (String key : storage.keysWithId("STILL_ALMS_BOWL")) {
            BlockPos bowl = StillSanctuary.parseKey(key, dim);
            if (bowl == null || bowl.distSqr(seat) > (double) radius * radius) {
                continue;
            }
            CompoundTag state = storage.machineState(key);
            if (!offerings(state).equals(needed)) {
                continue;
            }
            long costInsight = StillData.kalpaCost(currentKalpa);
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
            if (seatTier < 7) {
                player.sendSystemMessage(Component.literal(
                        "§8A Kalpa needs the consecrated Empty Seat."), true);
                return false;
            }
            state.remove("offerings");
            storage.touchMachines();
            int completed = currentKalpa + 1;
            storage.stillUpdate(player.getUUID(), still -> {
                still.putLong("insight", still.getLongOr("insight", 0) - costInsight);
                still.putInt("kalpa", completed);
                still.putInt("wonderSlots", completed);
                still.putString("name", player.getName().getString());
                still.putLong("lastKalpaAt", System.currentTimeMillis());
            });
            if (player.level() instanceof ServerLevel sl) {
                FxTimeline.start(sl, Vec3.atCenterOf(bowl), "still_renunciation");
                FxTimeline.start(sl, Vec3.atCenterOf(bowl), "still_rank_up");
            }
            player.sendSystemMessage(Component.literal("§6The offering falls silent. "
                    + "§fKalpa " + completed + " §6is inscribed."));
            for (ServerPlayer other : player.level().players()) {
                if (other != player && other.blockPosition().distSqr(seat) <= 48.0 * 48.0) {
                    other.sendSystemMessage(Component.literal("§6" + player.getName().getString()
                            + " has completed Kalpa " + completed + "."));
                }
            }
            StillHall.updateHolograms(player.level().getServer());
            return true;
        }
        return false;
    }

    private record Ceremony(int endTick, BlockPos seat, BlockPos bowl, StillData.RankDef next) {}

    private static final Map<java.util.UUID, Ceremony> ceremonies = new HashMap<>();

    /**
     * Once-per-second driver for the final ascension ceremony. The rank is
     * granted when the player is still near the seat at the end; stepping
     * away abandons the ceremony — the offering is already spent either way.
     */
    public static void tickCeremony(ServerPlayer player) {
        Ceremony c = ceremonies.get(player.getUUID());
        if (c == null) {
            return;
        }
        boolean near = player.blockPosition().distSqr(c.seat()) <= 16.0 * 16.0;
        if (!near) {
            ceremonies.remove(player.getUUID());
            player.sendSystemMessage(Component.literal(
                    "§8You rose before the end. The offering does not return."), true);
            return;
        }
        if (player.level() instanceof ServerLevel sl && player.tickCount % 40 == 0) {
            FxTimeline.start(sl, Vec3.atCenterOf(c.bowl()), "still_rank_up");
        }
        if (player.tickCount >= c.endTick()) {
            ceremonies.remove(player.getUUID());
            storage0(player).stillUpdate(player.getUUID(), still -> still.putInt("rank", 13));
            if (player.level() instanceof ServerLevel sl) {
                FxTimeline.start(sl, Vec3.atCenterOf(c.seat()), "still_rank_up");
                FxTimeline.start(sl, Vec3.atCenterOf(c.seat()), "still_renunciation");
            }
            player.sendSystemMessage(Component.literal(
                    "§6It is finished. §fYou are now " + c.next().name() + "§6, rank 13."));
            // the whole sanctuary sees it
            for (ServerPlayer other : player.level().players()) {
                if (other != player && other.blockPosition().distSqr(c.seat()) <= 48.0 * 48.0) {
                    other.sendSystemMessage(Component.literal("§6" + player.getName().getString()
                            + " has become " + c.next().name() + "."));
                }
            }
        }
    }

    private static SlimefunStorage storage0(ServerPlayer player) {
        return SlimefunStorage.get(player.level().getServer());
    }
}
