package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;

/**
 * Source-backed Alchimia Vitae Soul Collector drops and Condensed Soul dye
 * protection. This class is a standalone Fabric entrypoint.
 */
public final class AlchimiaVitaeMechanics implements ModInitializer {

    private static final String SOUL_COLLECTOR = "AV_SOUL_COLLECTOR";
    private static final String CONDENSED_SOUL = "AV_CONDENSED_SOUL";

    private static final Set<String> STATIONS = Set.of("AV_DIVINE_ALTAR", "AV_ORNATE_CAULDRON", "AV_ALTAR_OF_INFUSION");
    // Upstream CraftingBlock-family machines share the same 27-slot menu semantics
    // (left 3x3 input, center craft button, right 3x3 output). machine id -> addon gate.
    private static final java.util.Map<String, String> GENERIC_STATIONS = java.util.Map.of(
            "STORAGE_FORGE", "infinityexpansion",
            // upstream MobDataInfuser: a powered CraftingBlock (energy gate in AlchimiaMenu)
            "DATA_INFUSER", "infinityexpansion");
    // Not wired: GF_ASSEMBLY_TABLE + INFINITY_FORGE use 6x6 grids (need the big-grid
    // menu), UU_CRAFTER is wildcard pattern-crafting — all three documented deviations.
    private static boolean registered;

    @Override
    public void onInitialize() {
        register();
    }

    public static void register() {
        if (registered) return;
        registered = true;
        AlchimiaCombat.register();
        UseItemCallback.EVENT.register((p, level, hand) -> use(p, hand));
        UseBlockCallback.EVENT.register((p, level, hand, hit) -> {
            if (!(p instanceof ServerPlayer sp) || p.isSpectator()) return InteractionResult.PASS;
            var pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);
            String genericAddon = id == null ? null : GENERIC_STATIONS.get(id);
            if (genericAddon != null && Addons.isEnabled(genericAddon) && !p.isShiftKeyDown()) {
                if (!Researches.isUnlocked(p, id)) return InteractionResult.FAIL;
                sp.openMenu(new SimpleMenuProvider((sync, inv, player) -> new AlchimiaMenu(sync, player, pos, id),
                        com.slimefun.fabric.ComputerGui.windowTitle(com.slimefun.fabric.ComputerGui.prettifyId(id), "magic", 3)));
                return InteractionResult.SUCCESS;
            }
            if (!Addons.isEnabled("alchimiavitae")) return InteractionResult.PASS;
            if (id == null || !STATIONS.contains(id) || p.isShiftKeyDown()) {
                return p.isShiftKeyDown() && p.getItemInHand(hand).is(Items.TOTEM_OF_UNDYING)
                        ? use(p, hand) : InteractionResult.PASS;
            }
            if (!Researches.isUnlocked(p, id)) return InteractionResult.FAIL;
            sp.openMenu(new SimpleMenuProvider((sync, inv, player) -> new AlchimiaMenu(sync, player, pos, id),
                    com.slimefun.fabric.ComputerGui.windowTitle(com.slimefun.fabric.ComputerGui.prettifyId(id), "magic", 3)));
            return InteractionResult.SUCCESS;
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damage) -> {
            if (!(entity instanceof Player p) || !Addons.isEnabled("alchimiavitae") || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                    || !AlchimiaInfusion.changeCharge(p.getItemBySlot(EquipmentSlot.CHEST), -1)) return true;
            p.setHealth(1);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 2));
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 1));
            p.level().broadcastEntityEvent(p, (byte) 35);
            return false;
        });
        PlayerBlockBreakEvents.BEFORE.register((world, p, pos, state, be) -> {
            if (!(world instanceof ServerLevel level) || !Addons.isEnabled("alchimiavitae")
                    || AlchimiaInfusion.of(p.getMainHandItem()) != AlchimiaInfusion.AUTO_REPLANT) return true;
            var young = state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state) ? crop.getStateForAge(0)
                    : state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) == 3
                    ? Blocks.NETHER_WART.defaultBlockState() : null;
            if (young == null || !level.setBlockAndUpdate(pos, young)) return true;
            int fortune = EnchantmentHelper.getItemEnchantmentLevel(level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), p.getMainHandItem());
            int count = Math.max(1, fortune) * 2;
            if (state.is(Blocks.WHEAT)) {
                Block.popResource(level, pos, new ItemStack(Items.WHEAT, count));
                Block.popResource(level, pos, new ItemStack(Items.WHEAT_SEEDS, 2));
            } else for (var drop : Block.getDrops(young, level, pos, be, p, p.getMainHandItem())) {
                Block.popResource(level, pos, drop.copyWithCount(count));
            }
            return false;
        });
        UseEntityCallback.EVENT.register(AlchimiaVitaeMechanics::onUseEntity);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(AlchimiaVitaeMechanics::allowDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(AlchimiaVitaeMechanics::onDeath);
    }

    private static InteractionResult use(Player p, InteractionHand hand) {
        if (!(p instanceof ServerPlayer) || p.isSpectator() || !Addons.isEnabled("alchimiavitae")) return InteractionResult.PASS;
        ItemStack held = p.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND && p.isShiftKeyDown() && held.is(Items.TOTEM_OF_UNDYING)
                && ItemStack.isSameItemSameComponents(held, new ItemStack(Items.TOTEM_OF_UNDYING))
                && AlchimiaInfusion.changeCharge(p.getItemBySlot(EquipmentSlot.CHEST), 1)) {
            held.shrink(1);
            return InteractionResult.SUCCESS;
        }
        if (!"AV_POTION_OF_OSMOSIS".equals(SlimefunItems.idOf(held))) return InteractionResult.PASS;
        if (!Researches.isUnlocked(p, "AV_POTION_OF_OSMOSIS") || p.getActiveEffects().isEmpty()) return InteractionResult.FAIL;
        var effects = p.getActiveEffects().stream().map(MobEffectInstance::new).toList();
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.CUSTOM_NAME, Component.literal("Coruscating Potion"));
        potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0xff00ff), effects, Optional.empty()));
        p.removeAllEffects();
        p.setItemInHand(hand, potion);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult onUseEntity(
            Player player, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand, Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (!level.isClientSide()
                && Addons.isEnabled("alchimiavitae")
                && entity instanceof Sheep
                && CONDENSED_SOUL.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    private static boolean allowDamage(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source,
            float damageAmount) {
        return !(Addons.isEnabled("alchimiavitae")
                && entity instanceof Player
                && source.getEntity() instanceof Player attacker
                && SOUL_COLLECTOR.equals(SlimefunItems.idOf(attacker.getMainHandItem())));
    }

    private static void onDeath(
            LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level)
                || !Addons.isEnabled("alchimiavitae")
                || entity instanceof Player
                || !(entity.getKillCredit() instanceof Player killer)
                || !SOUL_COLLECTOR.equals(SlimefunItems.idOf(killer.getMainHandItem()))
                || level.getRandom().nextInt(3) != 0) {
            return;
        }

        int souls = 1;
        if (entity.getType() == net.minecraft.world.entity.EntityTypes.WITHER) {
            souls = 1 + level.getRandom().nextInt(15);
        } else if (entity.getType() == net.minecraft.world.entity.EntityTypes.WITHER_SKELETON) {
            souls = 1 + level.getRandom().nextInt(5);
        }
        ItemStack soul = SlimefunItems.stack(CONDENSED_SOUL);
        for (int i = 0; i < souls; i++) {
            entity.spawnAtLocation(level, soul.copy());
        }
    }
}
