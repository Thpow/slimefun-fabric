package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FarmerShoes: players wearing them never trample farmland. */
@Mixin(FarmlandBlock.class)
public abstract class FarmBlockMixin {

    @Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
    private void slimefun$farmerShoes(Entity entity, BlockState state, Level level,
            BlockPos pos, CallbackInfo ci) {
        if (entity instanceof Player player
                && "FARMER_SHOES".equals(
                        SlimefunItems.idOf(player.getItemBySlot(EquipmentSlot.FEET)))) {
            ci.cancel();
        }
    }
}
