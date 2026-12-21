package com.slimefun.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slimefun.fabric.TinkerProgression;
import com.slimefun.fabric.TinkerTraits;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Upstream EntityKilledListener: killing with Tinker's equipment grants the
 * tool and each armour piece experience scaled by their trait-composed exp
 * modifiers, scales the dropped experience orbs by playerExpMod, and a
 * metal-check rod absorbs the dropped experience into tool experience
 * instead of dropping orbs.
 */
@Mixin(LivingEntity.class)
public abstract class TinkerKillXpMixin {

    private static final Map<UUID, TinkerTraits.Friend> slimefun$killFriends = new HashMap<>();

    @Inject(method = "dropExperience", at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerKillPipeline(ServerLevel level, Entity killer, CallbackInfo ci) {
        LivingEntity victim = (LivingEntity) (Object) this;
        if (!(killer instanceof ServerPlayer player)) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        boolean tool = TinkerProgression.isTool(held);
        boolean anyArmour = false;
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            if (TinkerProgression.isArmour(player.getItemBySlot(slot))) {
                anyArmour = true;
                break;
            }
        }
        if (!tool && !anyArmour) {
            return;
        }

        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        friend.damagedEntity = victim;
        if (tool) {
            TinkerTraits.runToolEvent("ENTITY_DAMAGED", friend, held);
        }
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                TinkerTraits.runArmourEvent("ENTITY_DAMAGED", friend, piece, slot);
            }
        }
        TinkerTraits.settlePotionEffects(friend);

        int rawExp = victim.getExperienceReward(level, killer);
        // Upstream provideKillExp: tool and each worn armour piece gain
        // baseAmount x their composed experience modifier.
        if (tool) {
            TinkerProgression.addExp(held, (int) (rawExp * friend.toolExpMod), player, false);
        }
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                String element = switch (slot) {
                    case HEAD -> "head";
                    case CHEST -> "chest";
                    case LEGS -> "legs";
                    default -> "feet";
                };
                TinkerProgression.addExp(piece, (int) (rawExp * friend.pieceExpMod(element)), player, false);
            }
        }

        if (friend.metalCheck && rawExp > 0) {
            TinkerProgression.addExp(held, (int) Math.ceil(rawExp / 10.0), player, true);
            ci.cancel();
            return;
        }
        slimefun$killFriends.put(victim.getUUID(), friend);
    }

    @WrapOperation(method = "dropExperience",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int slimefun$scaleDroppedExperience(LivingEntity victim, ServerLevel level, Entity killer,
            Operation<Integer> original) {
        int xp = original.call(victim, level, killer);
        TinkerTraits.Friend friend = slimefun$killFriends.remove(victim.getUUID());
        if (friend == null) {
            return xp;
        }
        return (int) Math.ceil(xp * friend.playerExpMod);
    }
}
