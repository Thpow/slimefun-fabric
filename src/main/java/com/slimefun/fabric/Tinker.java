package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.crafting.SlimefunRecipes;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Recipe-backed subset of SlimeTinker's Smeltery flow.
 *
 * The upstream addon uses a fueled, multiblock GUI with a persistent molten
 * metal tank, alloying, and casts. Here the controller performs a single
 * source-defined melting recipe on the held item, while the Spout applies an
 * exact source-defined liquid-and-cast recipe from the two hands. The Tool
 * Table uses the upstream slot layout and assembles material-specific parts
 * into a visible-composition Tinker's tool. Other SlimeTinker stations are
 * intentionally left without fabricated behavior pending their own ports.
 */
public final class Tinker {

    private Tinker() {}

    public static void init() {
        // Recipe data is initialized by SlimefunMod before this class.
        TinkerSmeltery.init();
        SlimefunMod.LOGGER.info("Tinker: {} Smeltery single-input recipes, {} cast recipes",
                SlimefunRecipes.singleRecipes("SMELTERY").size(),
                SlimefunRecipes.gridRecipes("SMELTERY").size());
    }

    public static void register() {
        TinkerProgression.register();
        TinkerModifierEffects.register();
        UseBlockCallback.EVENT.register(Tinker::onUseBlock);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
                TinkerSmeltery::tick);
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register(
                (level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide() && level instanceof ServerLevel serverLevel
                    && ("TINKERS_TABLE".equals(SlimefunBlocks.idAt(level, pos))
                            || "TINKERS_ARMOUR_TABLE".equals(SlimefunBlocks.idAt(level, pos)))) {
                TinkerTableMenu.dropContents(serverLevel, pos,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), pos));
            } else if (!level.isClientSide() && level instanceof ServerLevel serverLevel2
                    && "TINKERS_MOD_STATION".equals(SlimefunBlocks.idAt(level, pos))) {
                TinkerModificationMenu.dropContents(serverLevel2, pos,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), pos));
            } else if (!level.isClientSide() && level instanceof ServerLevel serverLevel3
                    && "TINKERS_REPAIR_BENCH".equals(SlimefunBlocks.idAt(level, pos))) {
                TinkerStationMenu.dropContents(serverLevel3, pos,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), pos),
                        TinkerStationMenu.Kind.REPAIR);
            } else if (!level.isClientSide() && level instanceof ServerLevel serverLevel4
                    && "TINKERS_SWAPPING_STATION".equals(SlimefunBlocks.idAt(level, pos))) {
                TinkerStationMenu.dropContents(serverLevel4, pos,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), pos),
                        TinkerStationMenu.Kind.SWAP);
            } else if (!level.isClientSide() && level instanceof ServerLevel serverLevel5
                    && "SMELTERY_CONTROLLER".equals(SlimefunBlocks.idAt(level, pos))) {
                TinkerSmelteryMenu.dropContents(serverLevel5, pos,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), pos));
            }
        });
    }

    private static InteractionResult onUseBlock(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                || !(level instanceof ServerLevel sl) || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        String blockId = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (blockId == null) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        switch (blockId) {
            case "SMELTERY_CONTROLLER":
                if (!TinkerSmeltery.validMultiblock(sl, hit.getBlockPos())) {
                    sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "This multiblock has not been setup correctly."));
                    return InteractionResult.SUCCESS;
                }
                TinkerSmelteryMenu.open(sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Smeltery");
                return InteractionResult.SUCCESS;
            case "TINKERS_TABLE":
                TinkerTableMenu.openTool(sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Tool Table");
                return InteractionResult.SUCCESS;
            case "TINKERS_ARMOUR_TABLE":
                TinkerTableMenu.openArmour(sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Armour Table");
                return InteractionResult.SUCCESS;
            case "TINKERS_MOD_STATION":
                TinkerModificationMenu.open(sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Modification Station");
                return InteractionResult.SUCCESS;
            case "TINKERS_REPAIR_BENCH":
                TinkerStationMenu.open(TinkerStationMenu.Kind.REPAIR, sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Repair Bench");
                return InteractionResult.SUCCESS;
            case "TINKERS_SWAPPING_STATION":
                TinkerStationMenu.open(TinkerStationMenu.Kind.SWAP, sp,
                        com.slimefun.fabric.electric.Electric.posKey(
                                level.dimension().identifier().toString(), hit.getBlockPos()),
                        "Tinker's Swapping Station");
                return InteractionResult.SUCCESS;
            default:
                return InteractionResult.PASS;
        }
    }

}
