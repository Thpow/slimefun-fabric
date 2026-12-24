package com.slimefun.fabric.item;

import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Slimefun armor pieces apply their potion effects while worn (ArmorTask port);
 * the Solar Helmet recharges chargeable armor/hand items in direct sunlight. */
public final class ArmorEffects {

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    /** RainbowArmorPiece dye cycle (red, orange, yellow, lime, light blue, purple, magenta). */
    private static final int[] RAINBOW = {
            net.minecraft.world.item.DyeColor.RED.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.ORANGE.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.YELLOW.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.LIME.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.LIGHT_BLUE.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.PURPLE.getTextureDiffuseColor(),
            net.minecraft.world.item.DyeColor.MAGENTA.getTextureDiffuseColor()};
    private static int rainbowIndex;

    private ArmorEffects() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 60 == 0) {
                rainbowIndex++;
            }
            // effect durations are seconds-scale, so applying every 20 ticks is
            // behaviorally identical to per-tick and cuts the per-player scan cost 20x
            boolean effectTick = server.getTickCount() % 20 == 0;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (effectTick) {
                    applyWornEffects(p);
                }
                solarCharge(p);
                beeWings(p);
                if (server.getTickCount() % 60 == 0) {
                    for (EquipmentSlot slot : SLOTS) {
                        rainbowArmor(p.getItemBySlot(slot));
                    }
                }
            }
        });
    }

    /** Applies all slimefun armor effects for one player — extracted so tests can
     *  exercise the real logic (GameTest mock players are not in the server player list). */
    public static void applyWornEffects(net.minecraft.world.entity.player.Player p) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack worn = p.getItemBySlot(slot);
            String id = SlimefunItems.idOf(worn);
            if (id == null) {
                continue;
            }
            SlimefunItems.SfItem def = SlimefunItems.get(id);
            if (def == null || def.armorEffects().isEmpty()
                    || com.slimefun.fabric.SupremeGearAbilities.isSupremeArmorId(id)
                    || !Researches.isUnlocked(p, id)) {
                continue;
            }
            for (SlimefunItems.SfItem.Effect eff : def.armorEffects()) {
                var type = BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(eff.id())).orElse(null);
                if (type != null) {
                    p.addEffect(new MobEffectInstance(type, eff.duration(), eff.level() - 1,
                            true, false, true));
                }
            }
        }
    }

    /** BeeWings: while gliding and descending within 4 blocks of ground, slow fall (BeeWingsTask port). */
    private static void beeWings(ServerPlayer p) {
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!"BEE_WINGS".equals(SlimefunItems.idOf(chest)) || !p.isFallFlying()
                || p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) || p.getDeltaMovement().y >= 0) {
            return;
        }
        Level world = p.level();
        BlockPos pos = p.blockPosition();
        for (int i = 1; i <= 4; i++) {
            if (world.getBlockState(pos.below(i)).isSolidRender()) {
                p.fallDistance = 0;
                p.addEffect(new MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SLOW_FALLING, 60, 0, true, false, true));
                return;
            }
        }
    }

    private static void rainbowArmor(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id != null && id.startsWith("RAINBOW_")
                && stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR)) {
            stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                    new net.minecraft.world.item.component.DyedItemColor(
                            RAINBOW[rainbowIndex % RAINBOW.length]));
        }
    }

    private static void solarCharge(ServerPlayer p) {
        ItemStack helmet = p.getItemBySlot(EquipmentSlot.HEAD);
        if (!"SOLAR_HELMET".equals(SlimefunItems.idOf(helmet))
                || !Researches.isUnlocked(p, "SOLAR_HELMET") || !hasSunlight(p)) {
            return;
        }
        // Charge rate comes from gadgets data (SOLAR_HELMET chargeRate).
        for (EquipmentSlot slot : new EquipmentSlot[] {
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            Gadgets.addCharge(p.getItemBySlot(slot), solarRate());
        }
    }

    private static float solarRate() {
        var helmet = com.slimefun.fabric.SlimefunData.electric
                .getAsJsonObject("gadgets").getAsJsonObject("SOLAR_HELMET");
        return helmet != null && helmet.has("chargeRate") ? helmet.get("chargeRate").getAsFloat() : 0;
    }

    /** Overworld daylight + skylight 15 at the player's eye (SF4 hasSunlight). */
    private static boolean hasSunlight(ServerPlayer p) {
        Level world = p.level();
        if (world.dimension() != Level.OVERWORLD) {
            return false;
        }
        long time = world.getDefaultClockTime() % 24000L;
        return (time < 12300 || time > 23850)
                && world.getBrightness(net.minecraft.world.level.LightLayer.SKY, p.blockPosition().above()) == 15;
    }
}
