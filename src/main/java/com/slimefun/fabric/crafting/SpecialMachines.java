package com.slimefun.fabric.crafting;

import com.slimefun.fabric.SlimefunItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;

/** Machines whose behavior doesn't fit the generic grid/single-slot model. */
public final class SpecialMachines {

    /** Dusts the Ore Washer can produce from Sifted Ore (equal chance). */
    private static final String[] WASHER_DUSTS = {
        "IRON_DUST", "GOLD_DUST", "ALUMINUM_DUST", "COPPER_DUST", "TIN_DUST",
        "ZINC_DUST", "MAGNESIUM_DUST", "LEAD_DUST", "SILVER_DUST"
    };

    /** Automated Panning Machine outputs, weighted by array frequency. */
    public static final Map<Item, ItemStack[]> PAN_OUTPUTS = Map.of(
            Items.GRAVEL, new ItemStack[] {
                new ItemStack(Items.FLINT), new ItemStack(Items.FLINT), new ItemStack(Items.CLAY_BALL),
                new ItemStack(Items.CLAY_BALL), new ItemStack(Items.IRON_NUGGET)
            },
            Items.SOUL_SAND, new ItemStack[] {
                new ItemStack(Items.QUARTZ), new ItemStack(Items.QUARTZ),
                new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.BLAZE_POWDER),
                new ItemStack(Items.NETHER_WART)
            });

    public static InteractionResult interact(
            Machines.MachineDef machine, Player player, Level level, BlockPos clicked) {
        return switch (machine.name()) {
            case "OreWasher" -> oreWasher(machine, player, level, clicked);
            case "AutomatedPanningMachine" -> pan(player, level, clicked);
            case "TableSaw" -> tableSaw(player, level, clicked);
            case "IndustrialMiner", "AdvancedIndustrialMiner" ->
                    Miners.interact(machine, player, level, clicked);
            default -> InteractionResult.PASS;
        };
    }

    /** Ore Washer: sifted ore in the dispenser above the cauldron -> random dust. */
    private static InteractionResult oreWasher(
            Machines.MachineDef machine, Player player, Level level, BlockPos clicked) {
        BlockPos dispPos = Machines.dispenserPos(machine.center(clicked), machine, level);
        if (dispPos == null || !(level.getBlockEntity(dispPos) instanceof DispenserBlockEntity dispenser)) {
            player.sendSystemMessage(Component.literal("Put Sifted Ore into the dispenser."));
            return InteractionResult.FAIL;
        }

        for (int i = 0; i < dispenser.getContainerSize(); i++) {
            ItemStack slot = dispenser.getItem(i);
            String id = SlimefunItems.idOf(slot);

            if ("SIFTED_ORE".equals(id)) {
                String dust = WASHER_DUSTS[level.getRandom().nextInt(WASHER_DUSTS.length)];
                ItemStack output = SlimefunItems.get(dust) != null
                        ? SlimefunItems.stack(dust)
                        : new ItemStack(Items.FLINT);
                if (!Machines.canFit(dispenser, output)) {
                    player.sendSystemMessage(Component.literal("The machine inventory is full."));
                    return InteractionResult.FAIL;
                }
                slot.shrink(1);
                Machines.insertInto(dispenser, output);
                // The washer also always leaves a Stone Chunk behind.
                if (SlimefunItems.get("STONE_CHUNK") != null) {
                    ItemStack chunk = SlimefunItems.stack("STONE_CHUNK");
                    if (!Machines.insertInto(dispenser, chunk).isEmpty()
                            && !player.getInventory().add(chunk)) {
                        player.drop(chunk, false, net.minecraft.util.Prediction.SERVER_ONLY);
                    }
                }
                dispenser.setChanged();
                level.playSound(null, dispPos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0f, 1.0f);
                return InteractionResult.FAIL;
            }

            if (slot.is(Items.SAND) && slot.getCount() >= 2 && SlimefunItems.get("SALT") != null) {
                ItemStack output = SlimefunItems.stack("SALT");
                if (!Machines.canFit(dispenser, output)) {
                    player.sendSystemMessage(Component.literal("The machine inventory is full."));
                    return InteractionResult.FAIL;
                }
                slot.shrink(2);
                Machines.insertInto(dispenser, output);
                dispenser.setChanged();
                return InteractionResult.FAIL;
            }

            if ("PULVERIZED_ORE".equals(id) && SlimefunItems.get("PURE_ORE_CLUSTER") != null) {
                ItemStack output = SlimefunItems.stack("PURE_ORE_CLUSTER");
                if (!Machines.canFit(dispenser, output)) {
                    player.sendSystemMessage(Component.literal("The machine inventory is full."));
                    return InteractionResult.FAIL;
                }
                slot.shrink(1);
                Machines.insertInto(dispenser, output);
                dispenser.setChanged();
                return InteractionResult.FAIL;
            }
        }

        player.sendSystemMessage(Component.literal("Put Sifted Ore into the dispenser."));
        return InteractionResult.FAIL;
    }

    /** Panning Machine: hold gravel or soul sand, right-click the trapdoor. */
    private static InteractionResult pan(Player player, Level level, BlockPos clicked) {
        ItemStack held = player.getMainHandItem();
        ItemStack[] outputs = PAN_OUTPUTS.get(held.getItem());
        if (outputs == null) {
            player.sendSystemMessage(Component.literal("Hold gravel or soul sand and right-click."));
            return InteractionResult.FAIL;
        }

        ItemStack output = outputs[level.getRandom().nextInt(outputs.length)].copy();
        held.shrink(1);
        if (!player.getInventory().add(output)) {
            player.drop(output, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        level.playSound(null, clicked, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 1.0f, 1.0f);
        return InteractionResult.FAIL;
    }

    /** Table Saw: held log -> 8 planks, held planks -> 4 slabs (name-mapped). */
    private static InteractionResult tableSaw(Player player, Level level, BlockPos clicked) {
        ItemStack held = player.getMainHandItem();
        String name = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();

        ItemStack output = null;
        if (name.endsWith("_log") || name.endsWith("_stem")) {
            String base = name.substring(0, name.length() - 4);
            output = stackNamed(base + "_planks", 8);
        } else if (name.endsWith("_planks")) {
            String base = name.substring(0, name.length() - 7);
            output = stackNamed(base + "_slab", 4);
        }

        if (output == null) {
            player.sendSystemMessage(Component.literal("Hold a log or planks to saw them."));
            return InteractionResult.FAIL;
        }

        held.shrink(1);
        if (!player.getInventory().add(output)) {
            player.drop(output, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        level.playSound(null, clicked, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 1.0f, 1.0f);
        return InteractionResult.FAIL;
    }

    private static ItemStack stackNamed(String path, int count) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(path));
        return item == Items.AIR ? null : new ItemStack(item, count);
    }
}
