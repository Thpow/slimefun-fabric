package com.slimefun.fabric.mixin;

import com.slimefun.fabric.Talismans;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Magician &amp; Wizard talismans hook the enchant table: the player is only
 * visible in {@code clickMenuButton}, so the talisman logic is deferred to the
 * private {@code getEnchantmentList} call that computes the applied enchants.
 */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantTalismanMixin {

    private static final ThreadLocal<Player> CLICKING = new ThreadLocal<>();

    @Inject(method = "clickMenuButton", at = @At("HEAD"))
    private void slimefun$trackPlayer(Player player, int button, CallbackInfoReturnable<Boolean> cir) {
        CLICKING.set(player);
    }

    @Inject(method = "clickMenuButton", at = @At("RETURN"))
    private void slimefun$untrackPlayer(Player player, int button, CallbackInfoReturnable<Boolean> cir) {
        CLICKING.remove();
    }

    @Inject(method = "getEnchantmentList", at = @At("RETURN"))
    private void slimefun$bonusEnchants(RegistryAccess access, ItemStack stack, int slot, int cost,
            CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        Player player = CLICKING.get();
        if (player != null) {
            Talismans.onEnchant(player, stack, cir.getReturnValue());
        }
    }
}
