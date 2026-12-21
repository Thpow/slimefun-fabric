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
        SlimefunMod.LOGGER.info("Tinker: {} Smeltery single-input recipes, {} cast recipes",
                SlimefunRecipes.singleRecipes("SMELTERY").size(),
                SlimefunRecipes.gridRecipes("SMELTERY").size());
    }

    public static void register() {
        TinkerProgression.register();
        UseBlockCallback.EVENT.register(Tinker::onUseBlock);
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
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        switch (blockId) {
            case "SMELTERY_CONTROLLER":
                return meltFromRecipe(sp, sl, held);
            case "SPOUT":
                return castFromRecipe(sp, sl);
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

    private static InteractionResult meltFromRecipe(ServerPlayer player, ServerLevel level,
            ItemStack held) {
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        for (SlimefunRecipes.SingleRecipe recipe : SlimefunRecipes.singleRecipes("SMELTERY")) {
            Ingredient output = recipe.out();
            if (output.sfId() == null || !output.sfId().endsWith("_LIQUID")
                    || !recipe.in().matches(held)
                    || SlimefunItems.get(output.sfId()) == null) {
                continue;
            }
            ItemStack result = output.stack();
            held.shrink(recipe.in().count());
            giveOrDrop(player, result);
            level.sendParticles(ParticleTypes.FLAME,
                    player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
            level.playSound(null, player.blockPosition(), SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS, 1.0f, 1.0f);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult castFromRecipe(ServerPlayer player, ServerLevel level) {
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        for (SlimefunRecipes.GridRecipe recipe : SlimefunRecipes.gridRecipes("SMELTERY")) {
            Ingredient liquid = null;
            Ingredient cast = null;
            int nonNull = 0;
            for (Ingredient ingredient : recipe.grid()) {
                if (ingredient == null) {
                    continue;
                }
                nonNull++;
                if (ingredient.sfId() != null && ingredient.sfId().endsWith("_LIQUID")) {
                    liquid = ingredient;
                } else if (ingredient.sfId() != null && ingredient.sfId().startsWith("CAST_")) {
                    cast = ingredient;
                }
            }
            if (nonNull != 2 || liquid == null || cast == null
                    || recipe.out().sfId() == null || SlimefunItems.get(recipe.out().sfId()) == null) {
                continue;
            }
            boolean mainIsLiquid = liquid.matches(main) && cast.matches(off);
            boolean offIsLiquid = liquid.matches(off) && cast.matches(main);
            if (!mainIsLiquid && !offIsLiquid) {
                continue;
            }
            if (mainIsLiquid) {
                main.shrink(liquid.count());
                off.shrink(cast.count());
            } else {
                off.shrink(liquid.count());
                main.shrink(cast.count());
            }
            giveOrDrop(player, recipe.out().stack());
            level.sendParticles(ParticleTypes.LAVA,
                    player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.2, 0.1, 0.2, 0);
            level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL_LAVA,
                    SoundSource.BLOCKS, 0.8f, 1.2f);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack result) {
        if (!player.getInventory().add(result)) {
            player.drop(result, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }
}
