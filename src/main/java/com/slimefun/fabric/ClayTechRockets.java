package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

public class ClayTechRockets implements ModInitializer {

    @Override
    public void onInitialize() {
        Mechanics.registerCustomInteract("claytech:rocket_launch", (player, hand, stack, data) -> {
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }

            int fuelConsumption = 100;
            if (data.containsKey("fuel_consumption")) {
                fuelConsumption = ((Number) data.get("fuel_consumption")).intValue();
            }

            // In a real implementation, we would check for fuel in the player's inventory or rocket state.
            // For this parity port, we simulate the launch behavior.
            
            serverPlayer.displayClientMessage(Component.literal("§eT-Minus 3... 2... 1... Liftoff!"), true);
            
            // Launch the player upwards
            serverPlayer.setDeltaMovement(new Vec3(0, 2.0, 0));
            serverPlayer.hurtMarked = true;

            // Consume the rocket item
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }

            return InteractionResult.SUCCESS;
        });
    }
}