package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SoulboundKeep;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pulls soulbound Slimefun items out of the inventory before death drops it. */
@Mixin(ServerPlayer.class)
public abstract class PlayerSoulboundMixin {

    @Inject(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;dropAllDeathLoot("
                    + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void slimefun$stashSoulbound(DamageSource source, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.level().getGameRules().get(GameRules.KEEP_INVENTORY)) {
            return;
        }
        Inventory inv = self.getInventory();
        // rank 12 (Unbound): death keeps the whole inventory — everything is
        // pulled out before the drop, exactly like soulbound pieces
        boolean keepAll = com.slimefun.fabric.still.StillPath.rank(
                com.slimefun.fabric.SlimefunStorage.get(self.level().getServer()), self.getUUID()) >= 12;
        List<ItemStack> kept = new ArrayList<>();
        java.util.Map<Integer, ItemStack> slotted = new java.util.HashMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (keepAll && !stack.isEmpty()) {
                slotted.put(i, stack.copy());
                inv.setItem(i, ItemStack.EMPTY);
            } else if (SoulboundKeep.isSoulbound(stack)) {
                kept.add(stack.copy());
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        if (!kept.isEmpty()) {
            SoulboundKeep.stash(self.getUUID(), kept);
        }
        if (!slotted.isEmpty()) {
            SoulboundKeep.stashSlotted(self.getUUID(), slotted);
        }
    }
}
