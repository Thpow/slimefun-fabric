package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SoulboundKeep;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pulls soulbound Slimefun items out of the inventory before death drops it. */
@Mixin(Player.class)
public abstract class PlayerSoulboundMixin {

    @Inject(method = "die", at = @At("HEAD"))
    private void slimefun$stashSoulbound(DamageSource source, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (!(self.level() instanceof net.minecraft.server.level.ServerLevel sl)
                || sl.getGameRules().get(GameRules.KEEP_INVENTORY)) {
            return;
        }
        Inventory inv = self.getInventory();
        List<ItemStack> kept = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (SoulboundKeep.isSoulbound(stack)) {
                kept.add(stack.copy());
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        if (!kept.isEmpty()) {
            SoulboundKeep.stash(self.getUUID(), kept);
        }
    }
}
