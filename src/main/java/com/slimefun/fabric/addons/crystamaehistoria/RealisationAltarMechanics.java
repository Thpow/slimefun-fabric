package com.slimefun.fabric.addons.crystamaehistoria;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.mechanics.Mechanics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Realisation Altar mechanics for Crystamae Historia.
 * Multi-block structure for spell crafting and tier upgrades.
 * Gaps: Stave slots beyond right-click, spell tiers 2+.
 */
public class RealisationAltarMechanics {

    private static final String ALTAR_STATE_KEY = "crystamae_altar_state";
    private static final String ALTAR_PROGRESS_KEY = "crystamae_altar_progress";
    private static final String ALTAR_RECIPE_KEY = "crystamae_altar_recipe";
    private static final String ALTAR_OWNER_KEY = "crystamae_altar_owner";

    // Altar states
    private static final int STATE_IDLE = 0;
    private static final int STATE_CRAFTING = 1;
    private static final int STATE_COMPLETE = 2;

    private static final Map<BlockPos, AltarData> activeAltars = new HashMap<>();

    public static void initialize() {
        // Register altar interaction
        Mechanics.registerBlockInteract((player, level, pos, hand, stack) -> {
            BlockState state = level.getBlockState(pos);
            if (isRealisationAltarCore(state)) {
                return handleAltarInteraction(player, level, pos, hand, stack);
            }
            return InteractionResult.PASS;
        });

        // Register altar ticking
        Mechanics.registerBlockTicker((level, pos, state) -> {
            if (isRealisationAltarCore(state)) {
                tickAltar(level, pos, state);
            }
        });
    }

    private static boolean isRealisationAltarCore(BlockState state) {
        // Check if this is the realisation altar core block
        return state.getBlock() == SlimefunBlocks.getBlock("crystamaehistoria:realisation_altar_core");
    }

    private static InteractionResult handleAltarInteraction(ServerPlayer player, Level level, BlockPos pos, InteractionHand hand, ItemStack stack) {
        AltarData data = activeAltars.computeIfAbsent(pos, p -> new AltarData());

        if (data.state == STATE_IDLE) {
            // Check if player is holding a stave/plate to insert
            if (SpellMechanics.isStaveOrPlate(stack)) {
                return insertStave(player, level, pos, hand, stack, data);
            }
            // Check if player is holding crafting materials
            else if (isCraftingMaterial(stack)) {
                return insertMaterial(player, level, pos, hand, stack, data);
            }
            // Open altar GUI
            else if (stack.isEmpty()) {
                openAltarGui(player, pos, data);
                return InteractionResult.SUCCESS;
            }
        } else if (data.state == STATE_COMPLETE) {
            // Take result
            return takeResult(player, level, pos, data);
        }

        return InteractionResult.PASS;
    }

    private static InteractionResult insertStave(ServerPlayer player, Level level, BlockPos pos, InteractionHand hand, ItemStack stack, AltarData data) {
        // Insert stave into altar for tier upgrade or spell modification
        // This is where "stave slots beyond right-click" would be implemented
        // Currently only supports right-click insertion (single slot)

        data.insertedStave = stack.copy();
        data.insertedStave.setCount(1);
        stack.shrink(1);

        // Start crafting process if valid recipe
        if (findRecipe(data)) {
            data.state = STATE_CRAFTING;
            data.progress = 0;
            level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0f, 1.0f);
        }

        return InteractionResult.SUCCESS;
    }

    private static InteractionResult insertMaterial(ServerPlayer player, Level level, BlockPos pos, InteractionHand hand, ItemStack stack, AltarData data) {
        // Insert crafting material
        // Simplified - would need multiple slots for full implementation
        data.materials.add(stack.copy());
        stack.shrink(1);

        if (findRecipe(data)) {
            data.state = STATE_CRAFTING;
            data.progress = 0;
        }

        return InteractionResult.SUCCESS;
    }

    private static boolean findRecipe(AltarData data) {
        // Find matching recipe for inserted items
        // Placeholder - would check against recipe registry
        return data.insertedStave != null && !data.materials.isEmpty();
    }

    private static void tickAltar(Level level, BlockPos pos, BlockState state) {
        AltarData data = activeAltars.get(pos);
        if (data == null || data.state != STATE_CRAFTING) return;

        data.progress++;
        int requiredTime = 100; // ticks

        if (data.progress >= requiredTime) {
            data.state = STATE_COMPLETE;
            // Create result
            data.result = createResult(data);
            level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0f, 1.0f);
        }

        // Particles during crafting
        if (level instanceof ServerLevel serverLevel && data.progress % 10 == 0) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                    pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0.1);
        }
    }

    private static ItemStack createResult(AltarData data) {
        // Create upgraded stave or crafted item
        if (data.insertedStave != null) {
            ItemStack result = data.insertedStave.copy();
            // Upgrade tier or add spell
            CompoundTag tag = result.getOrCreateTag();
            int currentTier = tag.getInt(SpellMechanics.SPELL_TIER_KEY);
            tag.putInt(SpellMechanics.SPELL_TIER_KEY, currentTier + 1);
            return result;
        }
        return ItemStack.EMPTY;
    }

    private static InteractionResult takeResult(ServerPlayer player, Level level, BlockPos pos, AltarData data) {
        if (data.result != null && !data.result.isEmpty()) {
            player.addItem(data.result);
            data.result = ItemStack.EMPTY;
            data.state = STATE_IDLE;
            data.insertedStave = null;
            data.materials.clear();
            level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 1.0f, 1.0f);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void openAltarGui(ServerPlayer player, BlockPos pos, AltarData data) {
        // Open custom GUI - placeholder
        player.displayClientMessage(Component.literal("Realisation Altar GUI - Not fully implemented"), true);
    }

    private static boolean isCraftingMaterial(ItemStack stack) {
        // Check if item is a valid crafting material for altar
        return stack.hasTag() && (stack.getTag().contains("crystamae_essence") || stack.getTag().contains("crystamae_crystal"));
    }

    private static class AltarData {
        int state = STATE_IDLE;
        int progress = 0;
        ItemStack insertedStave = null;
        java.util.List<ItemStack> materials = new java.util.ArrayList<>();
        ItemStack result = null;
        String recipeId = null;
        UUID owner = null;
    }
}