package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 *
 * <p>Integrator wiring: register this after {@code ArmorEffects.register()} so
 * the exact Supreme effect presentation flags below win over the generic armor
 * effect task.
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
    /** Previous-server-tick glide state (ElytraImpactListener's one-tick memory). */
    private static final Map<java.util.UUID, Boolean> WAS_GLIDING = new HashMap<>();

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
            boolean replaceEffects = server.getTickCount() % 200 == 0;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                normalizeInventory(player);
                trackGliding(player);
                applyExactSupremeArmorEffects(player, replaceEffects);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return true;
            }
            if (source.getEntity() instanceof Bee && hasSupremeArmor(player)) {
                // BeeListener: all four worn armor pieces are passed through
                // dough ItemUtils.damageItem(..., false), even though one
                // Supreme piece is enough for protection. That utility mutates
                // durability directly instead of using vanilla hurtAndBreak,
                // so it also affects items carrying the unbreakable flag.
                for (EquipmentSlot slot : new EquipmentSlot[] {
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    damageArmorLikeUpstream(player, player.getItemBySlot(slot));
                }
                return false;
            }
            String helmetId = SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.HEAD));
            if ((source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.FALL))
                    && (player.isFallFlying() || wasGlidingLastTick(player))
                    && isSlimefunArmorPieceId(helmetId)
                    && Researches.isUnlocked(player, helmetId)
                    && hasSupremeArmor(player)) {
                // ElytraImpactListener: impact/fall damage while gliding (or in
                // the same tick that gliding was toggled off) is cancelled and
                // BLOCK_STONE_HIT is played. The helmet only has to be a usable
                // Slimefun armor piece; the protection itself can come from any
                // one Supreme piece. Supreme armor does not implement
                // DamageableItem, so the helmet is not damaged.
                player.level().playSound(null, player.blockPosition(),
                        net.minecraft.sounds.SoundEvents.STONE_HIT,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                return false;
            }
            return true;
        });
    }

    /**
     * Applies Supreme armor effects with upstream's exact PotionEffect flags:
     * non-ambient, no particles and no inventory icon. Slimefun4's armor task
     * removes and reapplies effects every configured ten seconds (200 ticks),
     * which also replaces stronger externally applied effects of the same type.
     * The generic armor task runs every tick in this port, so the exact Supreme
     * instance is asserted every tick here and the upstream remove/reapply step
     * is retained on the same 200 tick cadence.
     */
    static void applyExactSupremeArmorEffects(ServerPlayer player, boolean replaceEffects) {
        for (EquipmentSlot slot : new EquipmentSlot[] {
                EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
            ItemStack worn = player.getItemBySlot(slot);
            String id = SlimefunItems.idOf(worn);
            if (!isSupremeArmorId(id) || !Researches.isUnlocked(player, id)) {
                continue;
            }
            SlimefunItems.SfItem def = SlimefunItems.get(id);
            if (def == null) {
                continue;
            }
            for (SlimefunItems.SfItem.Effect eff : def.armorEffects()) {
                var type = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                        .get(net.minecraft.resources.Identifier.withDefaultNamespace(eff.id()))
                        .orElse(null);
                if (type == null) {
                    continue;
                }
                if (replaceEffects) {
                    player.removeEffect(type);
                }
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        type, eff.duration(), eff.level() - 1, false, false, false));
            }
        }
    }

    /** dough ItemUtils.damageItem(item, 1, false), including its direct
     *  durability mutation of unbreakable items and its vanilla armor-style
     *  unbreaking chance (60% + 40% / (level + 1) per point). */
    private static void damageArmorLikeUpstream(ServerPlayer player, ItemStack armor) {
        if (armor.isEmpty()) {
            return;
        }
        int remove = 1;
        int unbreaking = Talismans.enchantLevel(armor, "unbreaking");
        if (unbreaking > 0
                && player.getRandom().nextDouble() * 100.0
                        <= 60 + Math.floorDiv(40, unbreaking + 1)) {
            remove--;
        }
        if (remove <= 0) {
            return;
        }
        int damage = armor.getDamageValue() + remove;
        if (damage > armor.getMaxDamage()) {
            armor.setCount(0);
        } else {
            armor.setDamageValue(damage);
        }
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
        addSupremeLore(stack, id);
    }

    static void trackGliding(ServerPlayer player) {
        WAS_GLIDING.put(player.getUUID(), player.isFallFlying());
    }

    static boolean wasGlidingLastTick(ServerPlayer player) {
        return WAS_GLIDING.getOrDefault(player.getUUID(), false);
    }

    /** SlimefunArmorPiece or one of its upstream subclasses. */
    private static boolean isSlimefunArmorPieceId(String id) {
        SlimefunItems.SfItem def = id == null ? null : SlimefunItems.get(id);
        String itemClass = def == null ? null : def.itemClass();
        return itemClass != null
                && (itemClass.endsWith("ArmorPiece") || "ElytraCap".equals(itemClass));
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

    private static void addSupremeLore(ItemStack stack, String id) {
        ItemLore existing = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new ArrayList<>(existing.lines());
        boolean changed = addLoreLine(lines, "Soulbound", net.minecraft.ChatFormatting.AQUA);
        if (isTieredArmorId(id)) {
            String amplifier = tieredLoreAmplifier(id);
            for (String effect : tieredArmorEffectNames(id)) {
                changed |= addLoreLine(lines, effect + amplifier, net.minecraft.ChatFormatting.DARK_PURPLE);
            }
        }
        if (changed) {
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
    }

    /** EnchantsAndEffectsUtil.buildLoreEffects: one-piece effect names, with
     *  upstream's lower-case-after-the-first-letter formatting. */
    private static String[] tieredArmorEffectNames(String id) {
        if (id.contains("HELMET")) {
            return new String[] {"Night vision", "Conduit power", "Water breathing"};
        }
        if (id.contains("CHESTPLATE")) {
            return new String[] {"Damage resistance", "Increase damage", "Saturation"};
        }
        if (id.contains("LEGGINGS")) {
            return new String[] {"Speed", "Fast digging", "Regeneration"};
        }
        return new String[] {"Dolphins grace", "Fire resistance"};
    }

    /** Upstream configured values are one higher than the zero-based potion
     *  amplifier, then buildLoreAmplifier renders the zero-based value as a
     *  Roman numeral: thornium/magic I, rare/epic II, legendary/supreme III. */
    private static String tieredLoreAmplifier(String id) {
        if (id.endsWith("_LEGENDARY") || id.endsWith("_SUPREME")) {
            return " III";
        }
        if (id.endsWith("_RARE") || id.endsWith("_EPIC")) {
            return " II";
        }
        return " I";
    }

    private static boolean isTieredArmorId(String id) {
        if (id == null) {
            return false;
        }
        for (String piece : new String[] {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"}) {
            for (String tier : TIERS) {
                if (id.equals("SUPREME_" + piece + "_" + tier)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean addLoreLine(List<Component> lines, String text,
            net.minecraft.ChatFormatting color) {
        for (Component line : lines) {
            if (text.equals(line.getString())) {
                return false;
            }
        }
        lines.add(Component.literal(text).withStyle(color));
        return true;
    }
}
