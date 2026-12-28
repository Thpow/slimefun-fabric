package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
    private static final Map<ServerPlayer, Integer> GLIDE_STOP_TICK = new WeakHashMap<>();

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
            if (server.getTickCount() % 20 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                normalizeInventory(player);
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
            ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
            String helmetId = SlimefunItems.idOf(helmet);
            boolean cap = "ELYTRA_CAP".equals(helmetId);
            if ((source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.FALL))
                    && (player.isFallFlying() || stoppedGlidingThisTick(player))
                    && isSlimefunArmorPieceId(helmetId)
                    && Researches.isUnlocked(player, helmetId) && !Addons.disabled(helmetId)
                    && (cap || hasSupremeArmor(player))) {
                playSound(player, SoundEvents.STONE_HIT);
                if (cap && !player.isCreative()) {
                    damageArmorLikeUpstream(player, helmet);
                }
                return false;
            }
            return true;
        });
    }


    /** dough ItemUtils.damageItem(item, 1, false), including its direct
     *  durability mutation of unbreakable items and its vanilla armor-style
     *  unbreaking chance (60% + 40% / (level + 1) per point). */
    private static void damageArmorLikeUpstream(ServerPlayer player, ItemStack armor) {
        if (armor.isEmpty() || armor.getMaxDamage() <= 0) {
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

    /** Normalize intrinsic gear flags and exact-match legacy presentation for
     *  every stack a player carries. */
    public static void normalizeInventory(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            normalizeGear(stack);
            LegacyCompat.normalizeStack(stack);
        }
        if (player.containerMenu != player.inventoryMenu) {
            for (net.minecraft.world.inventory.Slot slot : player.containerMenu.slots) {
                LegacyCompat.normalizeStack(slot.getItem());
            }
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

    public static void onGlideStopped(ServerPlayer player) {
        GLIDE_STOP_TICK.put(player, player.level().getServer().getTickCount());
    }

    private static boolean stoppedGlidingThisTick(ServerPlayer player) {
        return GLIDE_STOP_TICK.getOrDefault(player, -1) == player.level().getServer().getTickCount();
    }

    static void playSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound) {
        if (player.connection != null) {
            player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.PLAYERS,
                    player.getX(), player.getY(), player.getZ(), 1.0f, 1.0f, player.getRandom().nextLong()));
        }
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
            String id = SlimefunItems.idOf(player.getItemBySlot(slot));
            if (isSupremeArmorId(id) && !Addons.disabled(id) && Researches.isUnlocked(player, id)) {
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
