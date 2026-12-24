package com.slimefun.fabric.item;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Radioactive items slowly raise a player's radiation exposure while carried
 * ({@code RadiationTask} port). Exposure decays by 1/s when no radioactive
 * items are held or when wearing the full hazmat set; symptom thresholds apply
 * the same potion effects as Slimefun's {@code RadiationSymptom} table.
 */
public final class Radiation {

    /** Exposure gained per second per item count (Radioactivity level). */
    private static final Map<String, Integer> EXPOSURE = Map.ofEntries(
            Map.entry("TINY_URANIUM", 1),
            Map.entry("SMALL_URANIUM", 2),
            Map.entry("URANIUM", 3),
            Map.entry("NETHER_ICE", 2),
            Map.entry("BLISTERING_INGOT", 3),
            Map.entry("BLISTERING_INGOT_2", 5),
            Map.entry("BLISTERING_INGOT_3", 5),
            Map.entry("ENRICHED_NETHER_ICE", 5),
            Map.entry("NEPTUNIUM", 3),
            Map.entry("PLUTONIUM", 5),
            Map.entry("BOOSTED_URANIUM", 5));

    private static final int TICK_INTERVAL = 20;
    private static final int EFFECT_DURATION = 40;
    private static final int MAX_EXPOSURE = 100;
    /** options.radiation-grace-period (15s), in ticks. */
    private static final int GRACE_TICKS = 15 * 20;
    /** SF4 RadiationTask.ACTIVE_GRACE_PERIODS (stored as tick deadlines). */
    private static final Map<java.util.UUID, Integer> GRACE_PERIODS = new java.util.HashMap<>();

    private Radiation() {}

    public static void register() {
        // SF4 RadioactivityListener: join and death both clear exposure and
        // grant a grace period with no radiation effects.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> addGracePeriod(handler.getPlayer(), server));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(
                (entity, source) -> {
                    if (entity instanceof ServerPlayer p) {
                        addGracePeriod(p, p.level().getServer());
                    }
                });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % TICK_INTERVAL != 0) {
                return;
            }
            SlimefunStorage storage = SlimefunStorage.get(server);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Integer graceEnd = GRACE_PERIODS.get(p.getUUID());
                if (graceEnd != null) {
                    if (server.getTickCount() < graceEnd) {
                        continue; // RadiationTask.withinGracePeriod
                    }
                    GRACE_PERIODS.remove(p.getUUID());
                }
                int before = storage.exposure(p.getUUID());
                boolean protected_ = p.isCreative() || p.isSpectator() || hasRadiationProtection(p);
                int delta;
                if (protected_) {
                    delta = -1;
                } else {
                    int total = 0;
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                        total += exposureOf(p.getInventory().getItem(i));
                    }
                    delta = total > 0 ? total : (before > 0 ? -1 : 0);
                }
                if (delta > 0) {
                    if (before == 0) {
                        // SF4 messages.radiation — first exposure warning.
                        p.sendSystemMessage(net.minecraft.network.chat.Component
                                .literal("You have been exposed to radiation!"));
                    }
                    storage.setExposure(p.getUUID(), Math.min(before + delta, MAX_EXPOSURE));
                } else if (before > 0 && delta < 0) {
                    storage.setExposure(p.getUUID(), Math.max(before + delta, 0));
                }
                int level = storage.exposure(p.getUUID());
                if (!protected_) {
                    // SF4 RadiationSymptom: every qualifying symptom applies.
                    if (level >= 100) {
                        p.addEffect(new MobEffectInstance(MobEffects.INSTANT_DAMAGE, EFFECT_DURATION, 49));
                    }
                    if (level >= 75) {
                        p.addEffect(new MobEffectInstance(MobEffects.WITHER, EFFECT_DURATION, 3));
                    }
                    if (level >= 50) {
                        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, EFFECT_DURATION, 4));
                    }
                    if (level >= 25) {
                        p.addEffect(new MobEffectInstance(MobEffects.WITHER, EFFECT_DURATION, 0));
                    }
                    if (level >= 10) {
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, EFFECT_DURATION, 3));
                    }
                    // SF4 actionbar.radiation: live exposure readout while irradiated.
                    if ((level > 0 || before > 0) && p.connection != null) {
                        p.sendOverlayMessage(net.minecraft.network.chat.Component
                                .literal("Radiation Level: " + level));
                    }
                }
            }
        });
        // SF4 BeeListener: a bee sting against a full hazmat set deals no damage
        // and wears 1 durability on every armor piece.
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, amount) -> {
                    if (!(entity instanceof ServerPlayer p)
                            || !(source.getEntity() instanceof net.minecraft.world.entity.animal.bee.Bee)) {
                        return true;
                    }
                    if (!hasHazmat(p)) {
                        return true;
                    }
                    for (EquipmentSlot slot : new EquipmentSlot[] {
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
                    }) {
                        p.getItemBySlot(slot).hurtAndBreak(1, p, slot);
                    }
                    return false;
                });
    }

    private static void addGracePeriod(ServerPlayer p, net.minecraft.server.MinecraftServer server) {
        SlimefunStorage.get(server).setExposure(p.getUUID(), 0); // RadiationUtils.clearExposure
        GRACE_PERIODS.put(p.getUUID(), server.getTickCount() + GRACE_TICKS);
    }

    private static int exposureOf(ItemStack item) {
        if (item.isEmpty()) {
            return 0;
        }
        String id = SlimefunItems.idOf(item);
        if (id == null) {
            return 0;
        }
        Integer exp = EXPOSURE.get(id);
        if (exp == null) {
            SlimefunItems.SfItem def = SlimefunItems.get(id);
            exp = def != null ? def.radioactive() : 0;
        }
        return exp * item.getCount();
    }

    public static boolean hasRadiationProtection(ServerPlayer p) {
        return hasHazmat(p) || com.slimefun.fabric.InfinityGearMechanics.wearsInfinityArmor(p)
                || com.slimefun.fabric.PowerSuitMechanics.wearsFullSuit(p);
    }

    /** Full-set radiation protection: SCUBA_HELMET + HAZMAT_CHESTPLATE/LEGGINGS/BOOTS. */
    private static boolean hasHazmat(ServerPlayer p) {
        return isHazmat(p.getItemBySlot(EquipmentSlot.HEAD))
                && isHazmat(p.getItemBySlot(EquipmentSlot.CHEST))
                && isHazmat(p.getItemBySlot(EquipmentSlot.LEGS))
                && isHazmat(p.getItemBySlot(EquipmentSlot.FEET));
    }

    private static boolean isHazmat(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return "SCUBA_HELMET".equals(id)
                || "HAZMAT_CHESTPLATE".equals(id)
                || "HAZMAT_LEGGINGS".equals(id)
                || "RUBBER_BOOTS".equals(id);
    }
}
