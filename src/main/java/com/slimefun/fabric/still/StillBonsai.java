package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;

/**
 * Bonsai training (design 7.1): a planted Cultivation fruit-tree sapling is
 * pruned with the Tea Shears once per real day. After the configured number of
 * prunings it is converted in place into the species' flower-pot bonsai. A
 * training sapling deliberately never becomes the full tree: pruning is a
 * choice to keep it small.
 */
public final class StillBonsai {

    private StillBonsai() {}

    private static final long DAY_MS = 86_400_000L;

    public static boolean isBonsai(String sfId) {
        StillData.load();
        return sfId != null && StillData.bonsaiSpecies.containsValue(sfId);
    }

    /** True while this exact position is a training sapling whose full-tree
     *  growth must be suppressed. */
    public static boolean suppressesGrowth(ServerLevel level, BlockPos pos) {
        var state = SlimefunStorage.get(level.getServer()).machineStateOrNull(key(level, pos));
        return state != null && state.getBooleanOr("bonsaiTraining", false);
    }

    /** Real interaction path for the Tea Shears. True when the click was a
     *  bonsai interaction, including the explanatory same-day no-op. */
    public static boolean prune(ServerPlayer player, ServerLevel level, BlockPos pos,
            InteractionHand hand) {
        String treeId = SlimefunBlocks.idAt(level, pos);
        StillData.load();
        String bonsaiId = StillData.bonsaiSpecies.get(treeId);
        if (bonsaiId == null || !(level.getBlockState(pos).getBlock() instanceof SaplingBlock)) {
            return false;
        }

        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        var state = storage.machineState(key);
        long today = System.currentTimeMillis() / DAY_MS;
        long lastDay = state.getLongOr("bonsaiDay", Long.MIN_VALUE);
        if (lastDay == today) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The tree has been shaped today. Return tomorrow."), true);
            return true;
        }

        int required = Math.max(1, StillData.bonsaiPrunings);
        int pruned = state.getIntOr("bonsaiPrunings", 0) + 1;
        state.putBoolean("bonsaiTraining", true);
        state.putInt("bonsaiPrunings", pruned);
        state.putLong("bonsaiDay", today);
        state.putString("bonsaiSource", treeId);
        storage.touchMachines();
        player.getItemInHand(hand).hurtAndBreak(1, player,
                hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);

        if (pruned < required) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§aPruning " + pruned + " of " + required + ". The tree learns to remain small."), true);
            effects(level, pos, false);
            return true;
        }

        convert(player, level, pos, treeId, bonsaiId, storage, key);
        return true;
    }

    private static void convert(ServerPlayer player, ServerLevel level, BlockPos pos,
            String treeId, String bonsaiId, SlimefunStorage storage, String key) {
        String dim = level.dimension().identifier().toString();
        String owner = storage.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        storage.clearMachineState(key);
        level.setBlock(pos, Blocks.FLOWER_POT.defaultBlockState(), 3);
        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), bonsaiId);
        storage.putBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ(),
                owner.isEmpty() ? player.getUUID().toString() : owner);
        var bonsaiState = storage.machineState(key);
        bonsaiState.putBoolean("bonsai", true);
        bonsaiState.putString("bonsaiSource", treeId);
        bonsaiState.putLong("bonsaiCompletedAt", System.currentTimeMillis());
        storage.touchMachines();
        com.slimefun.fabric.horizons.Rigs.onPlaced(level, pos, bonsaiId);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§6The " + speciesName(bonsaiId) + " accepts its small form."), true);
        effects(level, pos, true);
    }

    private static String speciesName(String bonsaiId) {
        String species = bonsaiId.substring("STILL_BONSAI_".length()).toLowerCase(java.util.Locale.ROOT)
                .replace('_', ' ');
        return species + " bonsai";
    }

    private static void effects(ServerLevel level, BlockPos pos, boolean completed) {
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(completed ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5,
                    completed ? 18 : 7, 0.28, 0.25, 0.28, 0.01);
            level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS,
                    0.7f, completed ? 0.8f : 1.15f);
        }
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
