package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Port of upstream BlockBreakEvents trait handlers. Drop transformation is
 * upstream-faithful: handlers compose removals and additions against the
 * block's natural drops and the settled collections replace the vanilla drop
 * spawn entirely in TinkerBlockDropMixin. Deviations: headCorbronze smelting
 * uses the vanilla smelting recipe book rather than Bukkit furnace recipes;
 * BlockMap tool-type matching for headVoid/shouldGrantExp uses vanilla
 * harvest-tool tags instead of upstream's static material map.
 */
public final class TinkerTraitBlockBreak {

    /** Haste Burst end-of-effect wall-clock millis per player (upstream MemoryManager). */
    public static final Map<java.util.UUID, Long> HASTE_BURST_END = new java.util.HashMap<>();

    private TinkerTraitBlockBreak() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("BlockBreakEvents.rodSmithium", TinkerTraitBlockBreak::rodSmithium);
        handlers.put("BlockBreakEvents.headNice", TinkerTraitBlockBreak::headNice);
        handlers.put("BlockBreakEvents.headCorbronze", TinkerTraitBlockBreak::headCorbronze);
        handlers.put("BlockBreakEvents.headCopper", TinkerTraitBlockBreak::headCopper);
        handlers.put("BlockBreakEvents.rodAluBrass", TinkerTraitBlockBreak::rodAluBrass);
        handlers.put("BlockBreakEvents.rodAluminum", TinkerTraitBlockBreak::rodAluminum);
        handlers.put("BlockBreakEvents.headDuralium", TinkerTraitBlockBreak::headDuralium);
        handlers.put("BlockBreakEvents.headSingCopper", TinkerTraitBlockBreak::headSingCopper);
        handlers.put("BlockBreakEvents.headSingInfinity", TinkerTraitBlockBreak::headSingInfinity);
        handlers.put("BlockBreakEvents.rodMetal", TinkerTraitBlockBreak::rodMetal);
        handlers.put("BlockBreakEvents.headFortune", TinkerTraitBlockBreak::headFortune);
        handlers.put("BlockBreakEvents.rodEarth", TinkerTraitBlockBreak::rodEarth);
        handlers.put("BlockBreakEvents.headMagnonium", TinkerTraitBlockBreak::headMagnonium);
        handlers.put("BlockBreakEvents.headAdamantite", TinkerTraitBlockBreak::headAdamantite);
        handlers.put("BlockBreakEvents.rodSingAluminum", TinkerTraitBlockBreak::rodSingAluminum);
        handlers.put("BlockBreakEvents.headVoid", TinkerTraitBlockBreak::headVoid);
        handlers.put("BlockBreakEvents.headUnpatentabilum", TinkerTraitBlockBreak::headUnpatentabilum);
        handlers.put("BlockBreakEvents.headReinforcedSlimesteel", TinkerTraitBlockBreak::headReinforcedSlimesteel);
        handlers.put("BlockBreakEvents.bindSilicon", TinkerTraitBlockBreak::bindSilicon);
        handlers.put("BlockBreakEvents.headScrap", TinkerTraitBlockBreak::headScrap);
        handlers.put("BlockBreakEvents.linksHardened", TinkerTraitBlockBreak::linksHardened);
        handlers.put("BlockBreakEvents.plateBronze", TinkerTraitBlockBreak::plateBronze);
        handlers.put("BlockBreakEvents.linksAdamantite", TinkerTraitBlockBreak::linksAdamantite);
        handlers.put("BlockBreakEvents.binderLeather", TinkerTraitBlockBreak::binderLeather);
    }

    private static void dust(TinkerTraits.Friend friend, int rgb) {
        if (friend.blockPos == null) {
            return;
        }
        ServerLevel level = (ServerLevel) friend.player.level();
        level.sendParticles(new DustParticleOptions(rgb, 2.0f),
                friend.blockPos.getX() + 0.5, friend.blockPos.getY() + 0.5, friend.blockPos.getZ() + 0.5,
                10, 0.2, 0.2, 0.2, 0.5);
    }

    static void rodSmithium(TinkerTraits.Friend friend) {
        var player = friend.player;
        Long hasteEnd = HASTE_BURST_END.get(player.getUUID());
        if (hasteEnd == null || hasteEnd == 0) {
            return;
        }
        long timeNow = System.currentTimeMillis();
        if (hasteEnd < timeNow) {
            HASTE_BURST_END.remove(player.getUUID());
            return;
        }
        var effect = player.getEffect(MobEffects.HASTE);
        if (effect != null && effect.getAmplifier() >= 9) {
            return;
        }
        int chanceUpper = 2 * ((effect == null ? 0 : effect.getAmplifier()) + 1);
        if (ThreadLocalRandom.current().nextInt(1, chanceUpper) == 1) {
            int nextLevel = effect == null ? 0 : Math.min(effect.getAmplifier() + 1, 9);
            int durationTicks = (int) (hasteEnd - timeNow) / 50;
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, durationTicks, nextLevel));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Haste Burst has hit level " + (nextLevel + 1) + "!"));
        }
    }

    static void headNice(TinkerTraits.Friend friend) {
        friend.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Nice"));
    }

    static void headCorbronze(TinkerTraits.Friend friend) {
        // Upstream: any drop with a furnace recipe is replaced by its smelted result.
        ServerLevel level = (ServerLevel) friend.player.level();
        List<ItemStack> newDrops = new ArrayList<>(friend.addDrops);
        for (ItemStack drop : new ArrayList<>(friend.drops)) {
            if (friend.removeDrops.contains(drop)) {
                continue;
            }
            var input = new SingleRecipeInput(drop);
            var smelted = level.getServer().getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, input, level)
                    .map(RecipeHolder::value)
                    .map(r -> r.assemble(input))
                    .filter(r -> !r.isEmpty())
                    .orElse(null);
            if (smelted != null) {
                ItemStack result = smelted.copy();
                result.setCount(drop.getCount());
                newDrops.add(result);
                friend.removeDrops.add(drop);
                dust(friend, 0x82641E);
            }
        }
        friend.addDrops = newDrops;
    }

    static void headCopper(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 1;
    }

    static void rodAluBrass(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 0.5;
        friend.playerExpMod = friend.playerExpMod + 0.5;
    }

    static void rodAluminum(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 0.5;
    }

    static void headDuralium(TinkerTraits.Friend friend) {
        friend.toolExpMod = 0;
    }

    static void headSingCopper(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 2;
    }

    static void headSingInfinity(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 2;
    }

    static void rodMetal(TinkerTraits.Friend friend) {
        friend.metalCheck = true;
    }

    static void headFortune(TinkerTraits.Friend friend) {
        List<ItemStack> newDrops = new ArrayList<>(friend.addDrops);
        for (ItemStack drop : new ArrayList<>(friend.drops)) {
            if (drop.getCount() > 1) {
                ItemStack doubled = drop.copy();
                doubled.setCount(drop.getCount() * 2);
                newDrops.add(doubled);
                friend.removeDrops.add(drop);
            }
        }
        friend.addDrops = newDrops;
        dust(friend, 0x821E78);
    }

    static void rodEarth(TinkerTraits.Friend friend) {
        List<ItemStack> newDrops = new ArrayList<>(friend.addDrops);
        for (ItemStack drop : new ArrayList<>(friend.drops)) {
            net.minecraft.world.item.Item replacement = null;
            int amount = 1;
            if (drop.is(Items.COBBLESTONE) || drop.is(Items.ANDESITE) || drop.is(Items.GRANITE) || drop.is(Items.DIORITE)) {
                replacement = Items.GRAVEL;
            } else if (drop.is(Items.BONE_BLOCK)) {
                replacement = Items.BONE_MEAL;
                amount = 9;
            } else if (drop.is(Items.SANDSTONE)) {
                replacement = Items.SAND;
                amount = 4;
            } else if (drop.is(Items.RED_SANDSTONE)) {
                replacement = Items.RED_SAND;
                amount = 4;
            } else if (drop.is(Items.PRISMARINE_BRICKS)) {
                replacement = Items.PRISMARINE;
                amount = 2;
            } else if (drop.is(Items.PRISMARINE)) {
                replacement = Items.PRISMARINE_SHARD;
                amount = 4;
            } else if (drop.is(Items.NETHER_WART_BLOCK)) {
                replacement = Items.NETHER_WART;
                amount = 9;
            } else if (drop.is(Items.QUARTZ_BLOCK)) {
                replacement = Items.QUARTZ;
                amount = 4;
            }
            if (replacement != null) {
                newDrops.add(new ItemStack(replacement, amount));
                friend.removeDrops.add(drop);
                dust(friend, 0x1E8228);
            }
        }
        friend.addDrops = newDrops;
    }

    static void headMagnonium(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 6) == 1) {
            friend.player.drop(true);
        }
    }

    static void headAdamantite(TinkerTraits.Friend friend) {
        friend.playerExpMod = friend.playerExpMod + 1;
    }

    static void rodSingAluminum(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + 1;
    }

    static void headVoid(TinkerTraits.Friend friend) {
        // Upstream: 1-in-10 bonus ore drop when the tool matches the block's
        // harvest tool. Vanilla harvest-tool equivalence is approximated by
        // the tool being the correct tool for the block.
        if (friend.blockState == null || friend.tool == null) {
            return;
        }
        if (!friend.tool.isCorrectToolForDrops(friend.blockState)) {
            return;
        }
        if (!TinkerTraits.testChance(1, 10)) {
            return;
        }
        int roll = ThreadLocalRandom.current().nextInt(1, 1001);
        ItemStack bonus;
        if (roll > 975) {
            bonus = new ItemStack(Items.ANCIENT_DEBRIS);
        } else if (roll > 900) {
            bonus = new ItemStack(Items.DIAMOND);
        } else if (roll > 800) {
            bonus = new ItemStack(Items.LAPIS_LAZULI);
        } else if (roll > 700) {
            bonus = new ItemStack(Items.REDSTONE);
        } else if (roll > 550) {
            bonus = new ItemStack(Items.GOLD_ORE);
        } else if (roll > 400) {
            bonus = new ItemStack(Items.IRON_ORE);
        } else {
            bonus = new ItemStack(Items.COAL);
        }
        friend.addDrops.add(bonus);
        dust(friend, 0x3C3C3C);
    }

    static void headUnpatentabilum(TinkerTraits.Friend friend) {
        if (TinkerTraits.day(friend.player.level())) {
            friend.playerExpMod = friend.playerExpMod + 1;
            friend.toolExpMod = friend.toolExpMod + 1;
        }
    }

    static void headReinforcedSlimesteel(TinkerTraits.Friend friend) {
        friend.blocksIntoInv = true;
    }

    static void bindSilicon(TinkerTraits.Friend friend) {
        friend.toolExpMod = friend.toolExpMod + (friend.toolExpMod * (TinkerTraits.activeLevel(friend) * 0.05));
    }

    static void headScrap(TinkerTraits.Friend friend) {
        friend.toolExpMod = 0;
    }

    static void linksHardened(TinkerTraits.Friend friend) {
        if (!TinkerTraits.testChance(1, 200)) {
            return;
        }
        String[] ids = {"MAGIC_LUMP_1", "MAGIC_LUMP_2", "ENDER_LUMP_1", "ENDER_LUMP_2",
                "PURE_ORE_CLUSTER", "SIFTED_ORE", "GILDED_IRON", "CARBON",
                "COMPRESSED_CARBON", "CARBON_CHUNK"};
        String id = ids[ThreadLocalRandom.current().nextInt(ids.length)];
        ItemStack stack = SlimefunItems.stack(id);
        if (!stack.isEmpty()) {
            friend.addDrops.add(stack);
        }
    }

    static void plateBronze(TinkerTraits.Friend friend) {
        // Upstream: breaking a crop adds one crop/item drop beside the block.
        if (friend.blockState == null || friend.blockPos == null) {
            return;
        }
        if (!(friend.blockState.getBlock() instanceof net.minecraft.world.level.block.CropBlock)) {
            return;
        }
        ServerLevel level = (ServerLevel) friend.player.level();
        List<ItemStack> natural = Block.getDrops(friend.blockState, level, friend.blockPos, null,
                friend.player, friend.tool == null ? ItemStack.EMPTY : friend.tool);
        if (!natural.isEmpty()) {
            ItemStack cropDrop = natural.stream()
                    .filter(stack -> !net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(stack.getItem()).getPath().endsWith("_seeds"))
                    .findFirst().orElse(natural.get(0)).copy();
            cropDrop.setCount(1);
            Block.popResource(level, friend.blockPos, cropDrop);
        }
    }

    static void linksAdamantite(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.1);
        friend.playerExpMod = friend.playerExpMod + 0.1;
    }

    static void binderLeather(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.5);
    }
}
