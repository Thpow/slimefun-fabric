package com.slimefun.fabric.item;

import com.google.gson.JsonObject;
import com.slimefun.fabric.ItemCharge;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Chargeable gadgets: Jetpacks (sneak-thrust), JetBoots (sneak-boost),
 * Infused Magnet (sneak item-vacuum), Parachute (sneak slow-descent) and
 * MultiTools (sneak-click cycles mode, click invokes the selected gadget).
 * Visible charge lore is authoritative; max charge per item comes
 * from electric.json gadgets (extracted ctor args). Faithful port of
 * GadgetsListener + Jetpack/JetBoots/Parachute/InfusedMagnet tasks.
 */
public final class Gadgets {

    private static final String CHARGE_KEY = "charge";
    private static final String MODE_KEY = "multitool_mode";
    private static final float JETPACK_COST = 0.08f;   // per 3-tick thrust
    private static final float JETBOOTS_COST = 0.075f; // per 2-tick boost
    private static final float MULTITOOL_COST = 0.3f;
    private static final double MAGNET_RADIUS = 6.0;
    private static final String[] MULTITOOL_MODES = {
            "PORTABLE_CRAFTER", "MAGIC_EYE_OF_ENDER", "STAFF_ELEMENTAL_WIND", "GRAPPLING_HOOK"};

    private record Gadget(float power, float capacity) {}

    private static Map<String, Gadget> gadgets = Map.of();

    /** Immutable maps throw NPE on get(null) — idOf() returns null for vanilla items. */
    private static Gadget gadgetOf(net.minecraft.world.item.ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id == null ? null : gadgets.get(id);
    }

    public static void load(JsonObject electric) {
        Map<String, Gadget> map = new HashMap<>();
        JsonObject g = electric.getAsJsonObject("gadgets");
        for (var e : g.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            if (!o.has("capacity")) {
                continue; // e.g. SolarHelmet only carries chargeRate
            }
            float power = (float) (o.has("thrust") ? o.get("thrust").getAsDouble()
                    : o.has("speed") ? o.get("speed").getAsDouble() : 0);
            map.put(e.getKey(), new Gadget(power, (float) o.get("capacity").getAsDouble()));
        }
        gadgets = Map.copyOf(map);
    }

    // ---------------- item charge ----------------

    public static float capacity(ItemStack stack) {
        Gadget gadget = gadgetOf(stack);
        return gadget == null ? ItemCharge.capacityOf(stack) : gadget.capacity();
    }

    public static float charge(ItemStack stack) {
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return ItemCharge.getCharge(stack, data != null ? data.copyTag().getFloatOr(CHARGE_KEY, 0) : 0);
    }

    public static void setCharge(ItemStack stack, float charge, float max) {
        if (gadgetOf(stack) == null) {
            float capacity = ItemCharge.capacityOf(stack);
            if (capacity > 0) {
                ItemCharge.setCharge(stack, Math.min(Math.max(charge, 0), Math.min(max, capacity)), capacity);
                return;
            }
        }
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        float clamped = Math.min(Math.max(charge, 0), max);
        tag.putFloat(CHARGE_KEY, clamped);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.of(tag));
        updateChargeLore(stack, clamped, max);
    }

    /** Charge lore line, like Slimefun's "&8⇨ &e⚡ &7{cur} / {max} J". */
    private static void updateChargeLore(ItemStack stack, float cur, float max) {
        var loreComp = stack.getOrDefault(
                net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY);
        java.util.List<net.minecraft.network.chat.Component> lines =
                new java.util.ArrayList<>(loreComp.lines());
        lines.removeIf(l -> l.getString().contains("⚡"));
        Gadget g = gadgetOf(stack);
        if (g != null) {
            float cap = max == Float.MAX_VALUE ? g.capacity() : max;
            lines.add(net.minecraft.network.chat.Component.literal(
                    "⇨ ⚡ " + new BigDecimal(Float.toString(cur)).stripTrailingZeros().toPlainString()
                            + " / " + Math.round(cap) + " J")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
    }

    public static boolean removeCharge(ItemStack stack, float cost) {
        float current = charge(stack);
        if (current < cost) {
            return false;
        }
        setCharge(stack, current - cost, Float.MAX_VALUE);
        return true;
    }

    public static boolean isRechargeable(ItemStack stack) {
        return capacity(stack) > 0;
    }

    public static boolean addCharge(ItemStack stack, float amount) {
        float capacity = capacity(stack);
        if (capacity <= 0) {
            return false;
        }
        float current = charge(stack);
        float next = Math.min(current + amount, capacity);
        if (!(next > current)) {
            return false;
        }
        setCharge(stack, next, capacity);
        return true;
    }

    // ---------------- registration ----------------

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int tick = server.getTickCount();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                boolean sneaking = p.isShiftKeyDown();
                if (!sneaking) {
                    continue;
                }
                if (tick % 3 == 0) {
                    jetpackThrust(p);
                    parachuteDescent(p);
                }
                if (tick % 2 == 0) {
                    jetbootsBoost(p);
                }
                if (tick % 8 == 0) {
                    magnetPull(p);
                }
            }
        });
    }

    /** Right-click dispatch for MultiTool use (sneak = cycle mode). */
    public static boolean multiToolUse(ServerPlayer p, Level level, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        if (id == null || !id.endsWith("_MULTI_TOOL")) {
            return false;
        }
        CompoundTag tag = tagOf(stack);
        int mode = tag.getIntOr(MODE_KEY, 0);
        if (p.isShiftKeyDown()) {
            mode = (mode + 1) % MULTITOOL_MODES.length;
            tag.putInt(MODE_KEY, mode);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.of(tag));
            SlimefunItems.SfItem def = SlimefunItems.get(MULTITOOL_MODES[mode]);
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Mode: ")
                    .append(def != null ? def.name()
                            : net.minecraft.network.chat.Component.literal(MULTITOOL_MODES[mode])));
            return true;
        }
        if (!removeCharge(stack, MULTITOOL_COST)) {
            return true;
        }
        switch (MULTITOOL_MODES[mode]) {
            case "PORTABLE_CRAFTER" -> PortableCrafter.openMenu(p);
            case "MAGIC_EYE_OF_ENDER" -> magicEye(p);
            case "STAFF_ELEMENTAL_WIND" -> Behaviors.dash(p);
            case "GRAPPLING_HOOK" -> Behaviors.grapple(p, level);
            default -> {
            }
        }
        return true;
    }

    private static CompoundTag tagOf(ItemStack stack) {
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag() : new CompoundTag();
    }

    private static void magicEye(ServerPlayer p) {
        boolean suited = "ENDER_HELMET".equals(SlimefunItems.idOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)))
                && "ENDER_CHESTPLATE".equals(SlimefunItems.idOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)))
                && "ENDER_LEGGINGS".equals(SlimefunItems.idOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS)))
                && "ENDER_BOOTS".equals(SlimefunItems.idOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET)));
        if (!suited) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Wear full ender armor to fire a pearl."));
            return;
        }
        Vec3 dir = p.getLookAngle();
        var pearl = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl(
                p.level(), p, net.minecraft.world.item.ItemStack.EMPTY);
        pearl.setDeltaMovement(dir.scale(1.5));
        p.level().addFreshEntity(pearl);
    }

    // ---------------- sneak behaviors ----------------

    private static void jetpackThrust(ServerPlayer p) {
        ItemStack chest = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        Gadget g = gadgetOf(chest);
        if (g == null || g.power() <= 0.2 || !isJetpack(SlimefunItems.idOf(chest))) {
            return;
        }
        if (!removeCharge(chest, JETPACK_COST)) {
            return;
        }
        Vec3 dir = p.getLookAngle().scale(0.2);
        p.setDeltaMovement(dir.x, g.power(), dir.z);
        p.fallDistance = 0;
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
        p.level().playSound(null, p.blockPosition(),
                net.minecraft.sounds.SoundEvents.BLAZE_SHOOT,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.3f, 1.4f);
    }

    private static void jetbootsBoost(ServerPlayer p) {
        ItemStack boots = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET);
        Gadget g = gadgetOf(boots);
        if (g == null || g.power() <= 0.2 || !isJetboots(SlimefunItems.idOf(boots))) {
            return;
        }
        if (!removeCharge(boots, JETBOOTS_COST)) {
            return;
        }
        double accuracy = Math.abs(g.power() - 0.7);
        double offset = p.getRandom().nextBoolean() ? accuracy : -accuracy;
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * g.power() + offset, 0.04, look.z * g.power() - offset);
        p.fallDistance = 0;
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static void parachuteDescent(ServerPlayer p) {
        if (!"PARACHUTE".equals(SlimefunItems.idOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)))
                || !Researches.isUnlocked(p, "PARACHUTE") || p.onGround()) {
            return;
        }
        p.setDeltaMovement(0, -0.1, 0);
        p.fallDistance = 0;
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static void magnetPull(ServerPlayer p) {
        // SF4 InfusedMagnetTask: works while sneaking with the magnet anywhere
        // in the inventory (SlimefunUtils.containsSimilarItem).
        if (p.isSpectator() || !Researches.isUnlocked(p, "INFUSED_MAGNET")) {
            return;
        }
        boolean has = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if ("INFUSED_MAGNET".equals(SlimefunItems.idOf(p.getInventory().getItem(i)))) {
                has = true;
                break;
            }
        }
        if (!has) {
            return;
        }
        AABB box = p.getBoundingBox().inflate(MAGNET_RADIUS);
        for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, box)) {
            if (item.hasPickUpDelay()
                    || item.position().distanceToSqr(p.getEyePosition()) < 0.3) {
                continue;
            }
            item.setPos(p.getX(), p.getY(), p.getZ());
        }
    }

    private static boolean isJetpack(String id) {
        return id != null && id.endsWith("JETPACK");
    }

    private static boolean isJetboots(String id) {
        return id != null && id.endsWith("JETBOOTS");
    }
}
