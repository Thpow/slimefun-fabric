package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/**
 * SlimeTinker modification gameplay effects, verified against upstream
 * Modifications/dummy descriptions and listener implementations:
 * redstone haste ticking, lapis bonus block drops, quartz bonus damage
 * (via TinkerAttackMixin), diamond damage reflection, emerald bonus XP
 * (in TinkerProgression) and reinforced plate durability protection
 * (via TinkerDurabilityMixin). Lapis bonus entity drops are not yet ported.
 */
public final class TinkerModifierEffects {

    private static final int TICK_RATE = 40; // upstream RUNNABLE_TICK_RATE
    private static final EquipmentSlot[] ARMOUR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private TinkerModifierEffects() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % TICK_RATE == 0) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    tickHaste(player);
                }
            }
            TinkerTraitTick.tick(server);
            TinkerTraitInteract.KingsmanSpam.tick();
        });

        // Upstream PlayerInteractListener: right-clicking with a Tinker's tool
        // or while wearing Tinker's armour fires interaction traits.
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                    || !(player instanceof ServerPlayer serverPlayer)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            runInteractTraits(serverPlayer, TinkerTraits.Interaction.RIGHT, null);
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide() && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                    && player instanceof ServerPlayer serverPlayer) {
                runInteractTraits(serverPlayer, TinkerTraits.Interaction.RIGHT, null);
            }
            return net.minecraft.world.InteractionResult.PASS;
        });

        // Upstream BlockBreakListener: broken tools cannot break blocks when the
        // material combination does not work-when-broken.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            ItemStack held = player.getMainHandItem();
            if (isBrokenAndUseless(held)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "Your tool is broken, you should really repair it!"));
                return false;
            }
            return true;
        });

   }

    public static void onPunch(ServerPlayer player, BlockPos brokenTarget) {
        if (player.isSpectator() || player.containerMenu != player.inventoryMenu
                || (!TinkerProgression.isTool(player.getMainHandItem()) && !hasTinkerArmour(player))) {
            return;
        }
        if (brokenTarget != null) {
            runInteractTraits(player, TinkerTraits.Interaction.LEFT_BLOCK, brokenTarget);
            return;
        }
        var eye = player.getEyePosition();
        var look = player.getLookAngle();
        var block = player.level().clip(new ClipContext(eye,
                eye.add(look.scale(player.blockInteractionRange())),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double entityReach = player.entityInteractionRange();
        if (block.getType() == HitResult.Type.BLOCK) {
            entityReach = Math.min(entityReach, eye.distanceTo(block.getLocation()));
        }
        var ray = look.scale(entityReach);
        if (ProjectileUtil.getEntityHitResult(player, eye, eye.add(ray),
                player.getBoundingBox().expandTowards(ray).inflate(1),
                entity -> !entity.isSpectator() && entity.isPickable(), entityReach * entityReach) != null) {
            return;
        }
        if (block.getType() == HitResult.Type.BLOCK) {
            runInteractTraits(player, TinkerTraits.Interaction.LEFT_BLOCK, block.getBlockPos());
        } else {
            runInteractTraits(player, TinkerTraits.Interaction.LEFT_AIR, null);
        }
    }

    private static void runInteractTraits(ServerPlayer player, TinkerTraits.Interaction interaction, BlockPos pos) {
        ItemStack held = player.getMainHandItem();
        boolean tool = TinkerProgression.isTool(held);
        if (!tool && !hasTinkerArmour(player)) {
            return;
        }
        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        friend.interaction = interaction;
        friend.blockPos = pos;
        if (tool) {
            TinkerTraits.runToolEvent("INTERACT", friend, held);
        }
        for (EquipmentSlot slot : ARMOUR_SLOTS) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                TinkerTraits.runArmourEvent("INTERACT", friend, piece, slot);
            }
        }
        TinkerTraits.settlePotionEffects(friend);
    }

    private static boolean hasTinkerArmour(ServerPlayer player) {
        for (EquipmentSlot slot : ARMOUR_SLOTS) {
            if (TinkerProgression.isArmour(player.getItemBySlot(slot))) {
                return true;
            }
        }
        return false;
    }

    /** Upstream EffectTick#modRedstone: haste amplifier equal to the mod level,
     *  applied for RUNNABLE_TICK_RATE + 20 ticks every run. */
    private static void tickHaste(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!TinkerProgression.isTool(held)) {
            return;
        }
        int level = TinkerMods.state(held, "REDSTONE").level();
        if (level > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, TICK_RATE + 20, level, false, true, true));
        }
    }

    static boolean isBrokenAndUseless(ItemStack stack) {
        if (!TinkerProgression.isTool(stack) && !TinkerProgression.isArmour(stack)) {
            return false;
        }
        if (!isTinkersBroken(stack) || worksWhenBroken(stack)) {
            return false;
        }
        return true;
    }

    /** Upstream ItemUtils#isTinkersBroken: damage exactly at max - 1. */
    public static boolean isTinkersBroken(ItemStack stack) {
        return stack.getMaxDamage() > 0 && stack.getDamageValue() == stack.getMaxDamage() - 1;
    }

    /** Upstream ItemUtils#doesNotWorkWhenBroken negated: duralumin heads and
     *  titanium rods keep working when broken. */
    static boolean worksWhenBroken(ItemStack stack) {
        if (TinkerProgression.isTool(stack)) {
            return "DURALIUM".equals(TinkerTools.materialFromVisibleLore(stack, 'H'))
                    || "TITANIUM".equals(TinkerTools.materialFromVisibleLore(stack, 'R'));
        }
        return false;
    }

    /** Upstream BlockBreakListener#modCheckLapis: extra drops for
     *  fortune-affected drop types, calculated after fortune, 10% per level.
     *  Silk touch tools are excluded. */
    /** Upstream BlockBreakListener#modCheckLapis: the lapis bonus is composed
     *  into the event friend's additional drops, so it only applies when the
     *  drop-settling pipeline replaced the vanilla drops. */
    public static void lapisBonusInto(ServerLevel level, net.minecraft.world.entity.player.Player player,
            BlockState state, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity blockEntity,
            TinkerTraits.Friend friend) {
        ItemStack held = player.getMainHandItem();
        int level2 = TinkerMods.state(held, "LAPIS_LAZULI").level();
        if (level2 <= 0 || Talismans.enchantLevel(held, "silk_touch") > 0) {
            return;
        }

        // Upstream block.getDrops() evaluates drops without tool context; passing
        // ItemStack.EMPTY as a tool fails correct-tool loot conditions and silently
        // disables the bonus on every ore.
        List<ItemStack> base = Block.getDrops(state, level, pos, blockEntity);
        if (base.isEmpty()) {
            return;
        }
        ItemStack dummyFortune = new ItemStack(Items.DIAMOND_PICKAXE);
        var registry = level.getServer().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var fortuneKey = net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT,
                net.minecraft.resources.Identifier.withDefaultNamespace("fortune"));
        registry.get(fortuneKey).ifPresent(holder ->
                dummyFortune.enchant(holder, 3));
        List<ItemStack> fortuneDrops = Block.getDrops(state, level, pos, blockEntity, player, dummyFortune);

        List<net.minecraft.world.item.Item> fortuneAffected = new ArrayList<>();
        for (ItemStack drop : base) {
            for (ItemStack fortuneDrop : fortuneDrops) {
                if (fortuneDrop.getItem() == drop.getItem() && fortuneDrop.getCount() > drop.getCount()) {
                    fortuneAffected.add(drop.getItem());
                }
            }
        }

        for (ItemStack drop : Block.getDrops(state, level, pos, blockEntity, player, held)) {
            if (!fortuneAffected.contains(drop.getItem())) {
                continue;
            }
            int additional = (int) Math.floor(drop.getCount() * (level2 * 0.1));
            if (additional > 0) {
                friend.addDrops.add(drop.copyWithCount(additional));
            }
        }
    }
}
