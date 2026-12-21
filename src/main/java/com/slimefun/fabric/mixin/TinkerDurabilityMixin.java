package com.slimefun.fabric.mixin;

import com.slimefun.fabric.TinkerMods;
import com.slimefun.fabric.TinkerTraits;
import com.slimefun.fabric.TinkerProgression;
import com.slimefun.fabric.TinkerTools;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Upstream DurabilityListener: reinforced plate modification cancels damage
 *  with a 10%-per-level chance (doubled for reinforced-alloy tools), and any
 *  damage that would break a Tinker's item instead caps it at max - 1 so the
 *  item survives in its broken state. */
@Mixin(ItemStack.class)
public abstract class TinkerDurabilityMixin {

    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerDurability(int amount, ServerLevel level, ServerPlayer player,
            java.util.function.Consumer<ItemStack> onBreak, CallbackInfo ci) {
        ItemStack stack = (ItemStack) (Object) this;
        slimefun$runDurabilityPipeline(stack, amount, level, player, ci);
    }

    @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;)V",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerDurabilityHand(int amount, net.minecraft.world.entity.LivingEntity entity,
            net.minecraft.world.InteractionHand hand, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        slimefun$runDurabilityPipeline((ItemStack) (Object) this, amount, level, player, ci);
    }

    @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V",
            at = @At("HEAD"), cancellable = true)
    private void slimefun$tinkerDurabilitySlot(int amount, net.minecraft.world.entity.LivingEntity entity,
            net.minecraft.world.entity.EquipmentSlot slot, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        slimefun$runDurabilityPipeline((ItemStack) (Object) this, amount, level, player, ci);
    }

    /** Upstream DurabilityListener: durability traits compose a durabilityMod
     *  scaling the damage taken or cancel it outright, the plate modification
     *  cancels with a 10%-per-level chance (doubled for reinforced tools), and
     *  lethal damage caps the item at max - 1 in its broken state. */
    private static void slimefun$runDurabilityPipeline(ItemStack stack, int amount, ServerLevel level,
            ServerPlayer player, CallbackInfo ci) {
        if (!TinkerProgression.isTool(stack) && !TinkerProgression.isArmour(stack)) {
            return;
        }

        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        if (TinkerProgression.isTool(stack)) {
            TinkerTraits.runToolEvent("DURABILITY", friend, stack);
        } else {
            TinkerTraits.runArmourEvent("DURABILITY", friend, stack);
        }
        TinkerTraits.settlePotionEffects(friend);
        if (friend.cancelEvent) {
            ci.cancel();
            return;
        }
        amount = (int) Math.ceil(amount * friend.durabilityMod);

        int plateLevel = TinkerMods.state(stack, "MOD_PLATE").level();
        if (plateLevel > 0) {
            if (isReinforced(stack)) {
                plateLevel *= 2;
            }
            if (level.getRandom().nextInt(10) < plateLevel) {
                ci.cancel();
                return;
            }
        }
        // Tinker's items never break (lethal damage caps at max - 1), so the
        // scaled damage is applied directly and the vanilla path cancelled.
        if (amount <= 0) {
            ci.cancel();
            return;
        }
        if (stack.getDamageValue() + amount >= stack.getMaxDamage()) {
            stack.setDamageValue(stack.getMaxDamage() - 1);
        } else {
            stack.setDamageValue(stack.getDamageValue() + amount);
        }
        ci.cancel();
    }

    /** Upstream ItemUtils#isReinforced: reinforced-alloy rod (tools) or
     *  plates (armour). */
    private static boolean isReinforced(ItemStack stack) {
        if (TinkerProgression.isTool(stack)) {
            return "REINFORCED_ALLOY".equals(TinkerTools.materialFromVisibleLore(stack, 'R'));
        }
        return "REINFORCED_ALLOY".equals(TinkerTools.materialFromVisibleLore(stack, 'P'));
    }
}
