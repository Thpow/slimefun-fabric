package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.addons.ClayTechAirlocks;
import com.slimefun.fabric.gps.Gps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stepping on a Slimefun plate opens its interface (TeleporterListener port). */
@Mixin(BasePressurePlateBlock.class)
public abstract class PressurePlateMixin {

    @Inject(method = "entityInside", at = @At("HEAD"))
    private void slimefun$plateStep(BlockState state, Level level, BlockPos pos,
            Entity entity, InsideBlockEffectApplier applier, boolean flag, CallbackInfo ci) {
        if (level.isClientSide() || !(entity instanceof Player player)) {
            return;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id != null) {
            Gps.onPlateStep(player, level, pos, id);
            if (level instanceof ServerLevel serverLevel && state.hasProperty(BlockStateProperties.POWERED)
                    && !state.getValue(BlockStateProperties.POWERED) && !player.isIgnoringBlockTriggers()
                    && !player.isSpectator()) {
                ClayTechAirlocks.step(serverLevel, pos, id);
            }
        }
    }
}
