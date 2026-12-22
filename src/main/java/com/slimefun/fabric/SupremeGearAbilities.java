package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Supreme god-tier gear behavior which is intrinsic to the items rather than
 * crafting-machine behavior: Soulbound retention, the upstream unbreakable
 * Thornium-tier flag, and per-piece protective-armor damage immunity.
 *
 * <p>Upstream references: {@code AbstractArmor}, {@code AbstractWeapons},
 * {@code AbstractTools}, {@code EnchantsAndEffectsUtil}, and Slimefun4's
 * {@code BeeListener}/{@code ElytraImpactListener}. Every armor piece protects
 * by itself because Supreme sets {@code isFullSetRequired() == false}.
 */
public final class SupremeGearAbilities implements ModInitializer {

    private static final String[] TIERED_PIECES = {
            "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "SWORD", "BOW", "SHIELD",
            "AXE", "PICKAXE", "SHOVEL"};
    private static final String[] TIERS = {
            "THORNIUM", "MAGIC", "RARE", "EPIC", "LEGENDARY", "SUPREME"};
    private static final String[] BASIC_MATERIALS = {"ADAMANTIUM", "AURUM", "TITANIUM"};
    private static final String[] BASIC_PIECES = {
            "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "SWORD", "AXE", "PICKAXE", "SHOVEL"};

    @Override
    public void onInitialize() {
        register();
    }

    private static boolean registered;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Normalization is cheap because unchanged stacks are not rewritten;
            // running every tick avoids a one-second window in which a newly
            // acquired soulbound item could be dropped by death.
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                normalizeInventory(player);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return true;
            }
            if (source.getEntity() instanceof Bee && hasSupremeArmor(player)) {
                // BeeListener: all four worn armor pieces lose one durability,
                // even though one Supreme piece is enough for protection.
                for (EquipmentSlot slot : new EquipmentSlot[] {
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack armor = player.getItemBySlot(slot);
                    if (!armor.isEmpty()) {
                        armor.hurtAndBreak(1, player, slot);
                    }
                }
                return false;
            }
            String helmetId = SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.HEAD));
            if ((source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.FALL))
                    && player.isFallFlying()
                    && helmetId != null
                    && Researches.isUnlocked(player, helmetId)
                    && hasSupremeArmor(player)) {
                // ElytraImpactListener: impact/fall damage while gliding is
                // cancelled and BLOCK_STONE_HIT is played. Supreme armor does
                // not implement DamageableItem, so the helmet is not damaged.
                player.level().playSound(null, player.blockPosition(),
                        net.minecraft.sounds.SoundEvents.STONE_HIT,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                return false;
            }
            return true;
        });
    }

    /** Normalize every Supreme gear stack a player carries. */
    public static void normalizeInventory(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            normalizeGear(player.getInventory().getItem(i));
        }
    }

    /**
     * Applies intrinsic upstream item flags to a stack. This is done at the
     * inventory boundary because shared item construction is owned by the
     * integrator; the method itself is deterministic and idempotent.
     */
    public static void normalizeGear(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (!isSupremeGear(id)) {
            return;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag();
        if (!tag.getBooleanOr("soulbound", false)) {
            tag.putBoolean("soulbound", true);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        if (isTieredGear(id) && !stack.has(DataComponents.UNBREAKABLE)) {
            stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
        }
        addSoulboundLore(stack);
    }

    /** All Supreme armor/weapons/tools implement upstream {@code Soulbound}. */
    public static boolean isSupremeGear(String id) {
        return isTieredGear(id) || isBasicGear(id);
    }

    /** Thornium-line gear (the six upgrade tiers) is unbreakable upstream. */
    public static boolean isTieredGear(String id) {
        if (id == null) {
            return false;
        }
        for (String piece : TIERED_PIECES) {
            for (String tier : TIERS) {
                if (id.equals("SUPREME_" + piece + "_" + tier)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Adamantium/aurum/titanium gear is soulbound but deliberately breakable. */
    public static boolean isBasicGear(String id) {
        if (id == null) {
            return false;
        }
        for (String material : BASIC_MATERIALS) {
            for (String piece : BASIC_PIECES) {
                if (id.equals("SUPREME_" + material + "_" + piece)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when any worn piece is a Supreme armor piece (not weapon/tool). */
    public static boolean hasSupremeArmor(ServerPlayer player) {
        for (EquipmentSlot slot : new EquipmentSlot[] {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (isSupremeArmorId(SlimefunItems.idOf(player.getItemBySlot(slot)))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSupremeArmorId(String id) {
        if (id == null) {
            return false;
        }
        for (String piece : new String[] {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"}) {
            for (String tier : TIERS) {
                if (id.equals("SUPREME_" + piece + "_" + tier)) {
                    return true;
                }
            }
            for (String material : BASIC_MATERIALS) {
                if (id.equals("SUPREME_" + material + "_" + piece)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Integration predicate for the shared Radiation implementation. */
    public static boolean protectsAgainstRadiation(ServerPlayer player) {
        return hasSupremeArmor(player);
    }

    private static void addSoulboundLore(ItemStack stack) {
        ItemLore existing = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new ArrayList<>(existing.lines());
        for (Component line : lines) {
            if ("Soulbound".equals(line.getString())) {
                return;
            }
        }
        lines.add(Component.literal("Soulbound").withStyle(net.minecraft.ChatFormatting.AQUA));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }
}
