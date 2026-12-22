package com.slimefun.fabric.claytech;

import com.slimefun.fabric.crafting.Machines;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

public class RocketLaunchPad implements Machines.InteractHandler {
    @Override
    public InteractionResult onInteract(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Rocket Launch Sequence Initiated!"), true);
            // Logic for rocket launch would trigger here
        }
        return InteractionResult.SUCCESS;
    }
}