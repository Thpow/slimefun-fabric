package com.slimefun.fabric.addons;

import com.slimefun.fabric.Addons;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Source-based relic offhand uses and relic-voider behavior.
 *
 * <p>Register this class as a {@code slimefun:addon} Fabric entrypoint to
 * activate it. This isolated implementation deliberately does not hook generic
 * block-drop recipes; the imported addon JSON remains the source for those.
 */
public final class RelicsOfCthoniaMechanics implements SlimefunAddon {

    private static final String QUOTA_KEY = "relicsofcthonia:condition_quota";
    /** Game time of each player's last off-hand block click, so a follow-up use-item
     *  packet for the same click does not use a second relic. */
    private static final Map<UUID, Long> LAST_BLOCK_USE = new HashMap<>();
    private static final Map<String, Integer> RARITY = rarityRanks();
    private static final String[] VOIDERS = {
        "COMMON_RELIC_VOIDER",
        "UNCOMMON_RELIC_VOIDER",
        "RARE_RELIC_VOIDER",
        "EPIC_RELIC_VOIDER",
        "LEGENDARY_RELIC_VOIDER"
    };

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            Long blockUse = LAST_BLOCK_USE.get(player.getUUID());
            if (hand == InteractionHand.OFF_HAND && blockUse != null
                    && Math.abs(level.getGameTime() - blockUse) <= 1
                    && isRelic(player, hand)) {
                return InteractionResult.CONSUME;
            }
            return useItem(player, level, hand);
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != InteractionHand.OFF_HAND
                    || !(player instanceof ServerPlayer serverPlayer) || !isRelic(player, hand)
                    || player.isSpectator() || !Addons.isEnabled("relicsofcthonia")
                    // PASS leaves locked or disabled items to SlimefunBlocks' refusal
                    || !Researches.isUnlocked(player, SlimefunItems.idOf(player.getItemInHand(hand)))
                    || SlimefunItems.disabledFor(level.getServer(),
                            SlimefunItems.idOf(player.getItemInHand(hand)))) {
                return InteractionResult.PASS;
            }
            LAST_BLOCK_USE.put(player.getUUID(), level.getGameTime());
            useItem(player, level, hand);
            // the client predicts placing the relic head; undo that in its inventory
            serverPlayer.containerMenu.sendAllDataToRemote();
            return InteractionResult.CONSUME;
        });
    }

    private static boolean isRelic(net.minecraft.world.entity.player.Player player, InteractionHand hand) {
        String id = SlimefunItems.idOf(player.getItemInHand(hand));
        return id != null && RARITY.containsKey(id);
    }

    private static InteractionResult useItem(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            InteractionHand hand) {
        if (level.isClientSide() || hand != InteractionHand.OFF_HAND
                || !(player instanceof ServerPlayer serverPlayer)
                || !Addons.isEnabled("relicsofcthonia")) {
            return InteractionResult.PASS;
        }

        ItemStack relic = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(relic);
        if (id == null || !RARITY.containsKey(id)) {
            return InteractionResult.PASS;
        }

        switch (id) {
            case "COMMON_RELIC_CTHONIAN_PEARL" -> {
                BlockHitResult hit = targetBlock(player, 70);
                if (hit == null) {
                    return InteractionResult.PASS;
                }
                var pos = hit.getBlockPos();
                relic.shrink(1);
                player.teleportTo((ServerLevel) level, pos.getX() + 0.5, pos.getY() + 1.0,
                        pos.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
                tell(serverPlayer, "You have been teleported to your target location using Cthonian Pearl.");
            }
            case "COMMON_RELIC_HEALING_POTION" -> {
                if (player.getHealth() <= player.getMaxHealth() - 2.0F) {
                    relic.shrink(1);
                    player.setHealth(player.getHealth() + 2.0F);
                    tell(serverPlayer, "The Healing Potion restored 2 health.");
                } else {
                    tell(serverPlayer, "The Healing Potion cannot be used at your current health.");
                }
            }
            case "COMMON_RELIC_MUSHROOM" ->
                    consumeEffect(serverPlayer, relic, "nausea", 160, 1,
                            "The mushroom made you nauseous.");
            case "COMMON_RELIC_RING_OF_SUFFERING" ->
                    consumeEffect(serverPlayer, relic, "weakness", 160, 1,
                            "The Ring of Suffering punished you with weakness.");
            case "UNCOMMON_RELIC_AGED_WINE" ->
                    consumeEffect(serverPlayer, relic, "levitation", 100, 1,
                            "The Aged Wine gave you levitation.");
            case "UNCOMMON_RELIC_GRAY_BERRY" ->
                    consumeEffect(serverPlayer, relic, "blindness", 100, 1,
                            "The Gray Berry made you blind.");
            case "UNCOMMON_RELIC_PINK_SALT" ->
                    consumeEffect(serverPlayer, relic, "slow_falling", 120, 1,
                            "The Pink Salt gave you slow falling.");
            case "EPIC_RELIC_BOTTLE_O_POWER" -> {
                relic.shrink(1);
                addEffect(player, "resistance", 400, 1);
                addEffect(player, "strength", 400, 1);
                addEffect(player, "speed", 400, 0);
                tell(serverPlayer, "The Bottle o Power granted you special effects.");
            }
            case "EPIC_RELIC_VALIANT_TALISMAN" ->
                    consumeEffect(serverPlayer, relic, "health_boost", 420, 1,
                            "The Valiant Talisman granted you health boost.");
            case "LEGENDARY_RELIC_SKULL_OF_PROMETHEUS" ->
                    consumeEffect(serverPlayer, relic, "conduit_power", 500, 1,
                            "The Skull of Prometheus granted you conduit power.");
            case "EPIC_RELIC_THUNDER_IN_A_BOTTLE" -> {
                BlockHitResult hit = targetBlock(player, 70);
                if (hit == null || !(level instanceof ServerLevel serverLevel)) {
                    return InteractionResult.PASS;
                }
                var pos = hit.getBlockPos();
                LightningBolt bolt = new LightningBolt(
                        (net.minecraft.world.entity.EntityType<LightningBolt>)
                                (net.minecraft.world.entity.EntityType<?>)
                                        com.slimefun.fabric.EntityLookup.byId("lightning_bolt"),
                        serverLevel);
                bolt.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                serverLevel.addFreshEntity(bolt);
                relic.shrink(1);
                tell(serverPlayer, "You summoned lightning at the target location.");
            }
            case "LEGENDARY_RELIC_EYE_OF_SAURON" -> {
                List<ServerPlayer> nearby = level.getEntitiesOfClass(
                        ServerPlayer.class, player.getBoundingBox().inflate(100, 60, 100),
                        other -> other != player);
                for (ServerPlayer other : nearby) {
                    tell(serverPlayer, "Eye of Sauron found " + other.getName().getString()
                            + " at x: " + other.blockPosition().getX()
                            + " y: " + other.blockPosition().getY()
                            + " z: " + other.blockPosition().getZ() + ".");
                }
                if (nearby.isEmpty()) {
                    tell(serverPlayer, "Eye of Sauron did not find any nearby players.");
                }
                relic.shrink(1);
            }
            case "LEGENDARY_RELIC_MYSTERIOUS_HOLOCRON" -> {
                int revealed = 0;
                var glowing = BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace("glowing")).orElse(null);
                for (LivingEntity entity : level.getEntitiesOfClass(
                        LivingEntity.class, player.getBoundingBox().inflate(30),
                        entity -> !(entity instanceof ServerPlayer)
                                && (glowing == null || !entity.hasEffect(glowing)))) {
                    addEffect(entity, "glowing", 200, 1);
                    revealed++;
                }
                relic.shrink(1);
                tell(serverPlayer, revealed > 0
                        ? "The Mysterious Holocron revealed nearby creatures."
                        : "The Mysterious Holocron found no creatures to reveal.");
            }
            case "RARE_RELIC_BLAZE_ASHES" -> {
                if (level instanceof ServerLevel serverLevel) {
                    for (int i = 0; i < 360; i++) {
                        double angle = i;
                        serverLevel.sendParticles(ParticleTypes.ASH,
                                player.getX() + Math.cos(angle), player.getY() + angle / 180.0,
                                player.getZ() + Math.sin(angle), 1, 0, 0, 0, 0);
                    }
                }
                relic.shrink(1);
                tell(serverPlayer, "The Blaze Ashes released a strange effect.");
            }
            default -> tell(serverPlayer, inertMessage(id));
        }
        return InteractionResult.CONSUME;
    }

    private static BlockHitResult targetBlock(
            net.minecraft.world.entity.player.Player player, double range) {
        HitResult hit = player.pick(range, 0.0F, false);
        return hit instanceof BlockHitResult blockHit
                && hit.getType() == HitResult.Type.BLOCK
                && !player.level().getBlockState(blockHit.getBlockPos()).isAir()
                ? blockHit : null;
    }

    private static void consumeEffect(
            ServerPlayer player, ItemStack relic, String effectId,
            int duration, int amplifier, String message) {
        var effect = BuiltInRegistries.MOB_EFFECT
                .get(Identifier.withDefaultNamespace(effectId)).orElse(null);
        if (effect == null || player.hasEffect(effect)) {
            tell(player, "This relic cannot be used while that effect is already active.");
            return;
        }
        relic.shrink(1);
        player.addEffect(new MobEffectInstance(effect, duration, amplifier));
        tell(player, message);
    }

    private static void addEffect(LivingEntity entity, String effectId, int duration, int amplifier) {
        BuiltInRegistries.MOB_EFFECT
                .get(Identifier.withDefaultNamespace(effectId))
                .ifPresent(effect -> entity.addEffect(new MobEffectInstance(effect, duration, amplifier)));
    }

    private static String inertMessage(String id) {
        return switch (id) {
            case "COMMON_RELIC_FISHING_SACK" -> "The Fishing Sack can no longer store fish; trade it instead.";
            case "COMMON_RELIC_LEATHER_HELMET" -> "The Leather Helmet cannot be used anymore; trade it instead.";
            case "COMMON_RELIC_PETTY_MARBLE_BLOCK" -> "This marble block has no use beyond its value.";
            case "UNCOMMON_RELIC_SKULL_HAT" -> "The Skull Hat has no use; trade it to piglins.";
            case "UNCOMMON_RELIC_CTHONIAN_TOKEN" -> "The Cthonian Token may be worth trading to piglins.";
            case "UNCOMMON_RELIC_TANZANITE_BLOCK" -> "The Tanzanite Block can only be traded to piglins.";
            case "UNCOMMON_RELIC_BLUE_GLOWSTONE" -> "The Blue Glowstone has no use; trade it to piglins.";
            case "RARE_RELIC_CROSSED_SWORDS" -> "These old swords are too fragile for combat.";
            case "RARE_RELIC_CERULEAN_GEM" -> "This gem may be worth a fortune to a piglin trader.";
            case "RARE_RELIC_GOLDEN_JAR" -> "This jar may be worth trading to a piglin.";
            case "RARE_RELIC_HORN_OF_TAURUS" -> "This horn is worth trading to piglins.";
            case "RARE_RELIC_MARRIAGE_RING" -> "This historic ring should be traded to piglins.";
            case "RARE_RELIC_TERRACOTTA_POT" -> "This pot has historical value; trade it to piglins.";
            case "EPIC_RELIC_FERVOR_HELMET" -> "The Fervor Helmet cannot be used anymore; trade it instead.";
            case "EPIC_RELIC_FLAWLESS_AQUA_GEM" -> "This gem has no use beyond its value.";
            case "EPIC_RELIC_LUMINOUS_PEARL" -> "This pearl cannot be used anymore; trade it instead.";
            case "LEGENDARY_RELIC_GLAZING_PEARL" -> "Find a piglin trader to see what this pearl is worth.";
            case "LEGENDARY_RELIC_MAGMA_GAUNTLET" -> "The Magma Gauntlet is too hot to wield; trade it instead.";
            case "LEGENDARY_RELIC_SAPPHIRE_RING" -> "Piglin traders value this sapphire ring.";
            default -> "This relic has no documented right-click use.";
        };
    }

    /**
     * Upstream RelicVoiderListener#onScrollHotbar: sneak-scrolling off a voider keeps it
     * selected and steps its condition quota. Returns true to cancel the slot change.
     */
    public static boolean onHotbarChange(ServerPlayer player, int newSlot) {
        int previous = player.getInventory().getSelectedSlot();
        if (newSlot == previous || newSlot < 0 || newSlot >= 9 || !player.isShiftKeyDown()
                || !Addons.isEnabled("relicsofcthonia")) {
            return false;
        }
        ItemStack voider = player.getInventory().getItem(previous);
        if (!isVoider(SlimefunItems.idOf(voider))) {
            return false;
        }
        player.connection.send(new ClientboundSetHeldSlotPacket(previous));

        int delta = newSlot - previous;
        if (Math.abs(delta) >= 8) {
            delta = delta > 0 ? -1 : 1;
        } else {
            delta = delta > 0 ? 1 : -1;
        }
        int oldQuota = quota(voider);
        int quota = Math.max(1, Math.min(100, oldQuota + delta));
        if (quota != oldQuota) {
            setQuota(voider, quota);
            updateQuotaLore(voider, quota);
            tell(player, "Relic voider condition quota: " + quota + "%.");
        }
        return true;
    }

    /**
     * Upstream RelicVoiderListener#onItemPickup: discards a relic the player is about to
     * pick up when a carried voider covers its rarity and condition.
     */
    public static boolean voidOnPickup(ServerPlayer player, ItemEntity item) {
        ItemStack pickedUp = item.getItem();
        String relicId = SlimefunItems.idOf(pickedUp);
        Integer relicRank = relicId == null ? null : RARITY.get(relicId);
        // no room means no pickup, so nothing to intercept
        if (relicRank == null || !Addons.isEnabled("relicsofcthonia")
                || (player.getInventory().getFreeSlot() < 0
                        && player.getInventory().getSlotWithRemainingSpace(pickedUp) < 0)) {
            return false;
        }
        int condition = RelicDrops.conditionOf(pickedUp);
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack candidate = player.getInventory().getItem(slot);
            int tier = voiderTier(SlimefunItems.idOf(candidate));
            if (tier >= 0 && relicRank <= tier && condition <= quota(candidate)) {
                item.discard();
                var definition = SlimefunItems.get(relicId);
                tell(player, "Voided " + (definition == null
                        ? relicId : definition.name().getString()) + ".");
                return true;
            }
        }
        return false;
    }

    private static int quota(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 1 : Math.max(1, Math.min(100,
                data.copyTag().getIntOr(QUOTA_KEY, 1)));
    }

    private static void setQuota(ItemStack stack, int quota) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        tag.putInt(QUOTA_KEY, quota);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void updateQuotaLore(ItemStack stack, int quota) {
        ItemLore current = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new java.util.ArrayList<>(current.lines());
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getString().startsWith("Condition Quota:")) {
                lines.set(i, Component.literal("Condition Quota: " + quota + "%")
                        .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
                break;
            }
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private static boolean isVoider(String id) {
        return voiderTier(id) >= 0;
    }

    private static int voiderTier(String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < VOIDERS.length; i++) {
            if (VOIDERS[i].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal("Relics of Cthonia: " + message));
    }

    private static Map<String, Integer> rarityRanks() {
        Map<String, Integer> ranks = new HashMap<>();
        addRanks(ranks, 0, "COMMON_RELIC_",
                "CTHONIAN_PEARL", "RING_OF_SUFFERING", "FISHING_SACK", "PETTY_MARBLE_BLOCK",
                "HEALING_POTION", "LEATHER_HELMET", "MUSHROOM");
        addRanks(ranks, 1, "UNCOMMON_RELIC_",
                "PINK_SALT", "SKULL_HAT", "CTHONIAN_TOKEN", "AGED_WINE", "TANZANITE_BLOCK",
                "BLUE_GLOWSTONE", "GRAY_BERRY");
        addRanks(ranks, 2, "RARE_RELIC_",
                "MARRIAGE_RING", "BLAZE_ASHES", "CROSSED_SWORDS", "CERULEAN_GEM",
                "TERRACOTTA_POT", "GOLDEN_JAR", "HORN_OF_TAURUS");
        addRanks(ranks, 3, "EPIC_RELIC_",
                "LUMINOUS_PEARL", "VALIANT_TALISMAN", "FLAWLESS_AQUA_GEM", "BOTTLE_O_POWER",
                "FERVOR_HELMET", "THUNDER_IN_A_BOTTLE");
        addRanks(ranks, 4, "LEGENDARY_RELIC_",
                "MYSTERIOUS_HOLOCRON", "EYE_OF_SAURON", "SKULL_OF_PROMETHEUS",
                "MAGMA_GAUNTLET", "GLAZING_PEARL", "SAPPHIRE_RING");
        return Map.copyOf(ranks);
    }

    private static void addRanks(Map<String, Integer> ranks, int rank, String prefix, String... suffixes) {
        for (String suffix : suffixes) {
            ranks.put(prefix + suffix, rank);
        }
    }
}
