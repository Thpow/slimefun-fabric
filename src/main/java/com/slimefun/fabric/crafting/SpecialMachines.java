package com.slimefun.fabric.crafting;

import com.slimefun.fabric.SlimefunItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.ItemTags;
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
        "IRON_DUST", "GOLD_DUST", "COPPER_DUST", "TIN_DUST", "ZINC_DUST",
        "ALUMINUM_DUST", "MAGNESIUM_DUST", "LEAD_DUST", "SILVER_DUST"
    };

    // built lazily on first use: ItemStack construction needs bound data components,
    // which are unavailable while mod entrypoints are still running
    private static ItemStack[] nether;
    private static Map<Item, ItemStack[]> panOutputs;
    public static Map<Item, ItemStack[]> panOutputs() {
        if (panOutputs == null) {
            nether = weighted(new int[]{50, 25, 10, 8, 5, 2},
                    new ItemStack(Items.QUARTZ), new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.NETHER_WART),
                    new ItemStack(Items.BLAZE_POWDER), new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.GHAST_TEAR));
            panOutputs = Map.of(
                    Items.GRAVEL, weighted(new int[]{40, 20, 35, 5}, new ItemStack(Items.FLINT),
                            new ItemStack(Items.CLAY_BALL), SlimefunItems.stack("SIFTED_ORE"), new ItemStack(Items.IRON_NUGGET)),
                    Items.SOUL_SAND, nether, Items.SOUL_SOIL, nether);
        }
        return panOutputs;
    }

    private static ItemStack[] weighted(int[] weights, ItemStack... items) {
        ItemStack[] rolls = new ItemStack[java.util.Arrays.stream(weights).sum()];
        int index = 0;
        for (int i = 0; i < items.length; i++) {
            for (int j = 0; j < weights[i]; j++) rolls[index++] = items[i];
        }
        return rolls;
    }

    private record Pan(ServerLevel level, BlockPos pos, int start, int material, ItemStack result) {}
    private static final java.util.List<Pan> pans = new java.util.ArrayList<>();
    private static boolean registered;

    public static void register() {
        if (registered) return;
        registered = true;
        CoreMiner.register();
        if (Machines.get("TableSaw") == null) {
            Machines.all().add(new Machines.MachineDef("TableSaw", new String[]{null, null, null,
                    "SMOOTH_STONE_SLAB", "STONECUTTER", "SMOOTH_STONE_SLAB", null, "IRON_BLOCK", null},
                    "SELF", Machines.Mode.SPECIAL, "TABLE_SAW"));
        }
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server ->
                pans.removeIf(p -> {
                    int age = server.getTickCount() - p.start();
                    if (age < 120) {
                        if (age > 0 && age % 20 == 0) p.level().levelEvent(2001, p.pos().below(), p.material());
                        return false;
                    }
                    deliver(p.level(), p.pos().below(), p.pos(), p.result());
                    p.level().playSound(null, p.pos(), SoundEvents.ARROW_HIT_PLAYER, SoundSource.BLOCKS, 1, 1);
                    return true;
                }));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> pans.clear());
    }

    private static void deliver(Level level, BlockPos origin, BlockPos drop, ItemStack stack) {
        for (Direction face : new Direction[]{Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            BlockPos pos = origin.relative(face);
            if (level.getBlockState(pos).is(Blocks.CHEST)
                    && "OUTPUT_CHEST".equals(com.slimefun.fabric.SlimefunBlocks.idAt(level, pos))
                    && level.getBlockEntity(pos) instanceof Container chest && Machines.canFit(chest, stack)) {
                Machines.insertInto(chest, stack);
                chest.setChanged();
                return;
            }
        }
        Block.popResource(level, drop, stack);
    }

    public static InteractionResult interact(
            Machines.MachineDef machine, Player player, Level level, BlockPos clicked) {
        return switch (machine.name()) {
            case "OreWasher" -> oreWasher(machine, player, level, clicked);
            case "AutomatedPanningMachine" -> pan(player, level, clicked);
            case "TableSaw" -> tableSaw(player, level, clicked);
            case "IndustrialMiner", "AdvancedIndustrialMiner" ->
                    CoreMiner.start(machine, player, level, clicked);
            case "WitherGolem" -> witherGolem(player, level, clicked);
            default -> InteractionResult.PASS;
        };
    }

    /** Ore Washer: sifted ore in the dispenser above the cauldron -> random dust. */
    /**
     * DynaTech wither golem (upstream WitherGolem.java): clicking the middle
     * polished blackstone consumes the pumpkin + both blackstone blocks and
     * spawns a wither skeleton at the bottom block.
     */
    private static InteractionResult witherGolem(Player player, Level level, BlockPos clicked) {
        if (!level.getBlockState(clicked.above()).is(net.minecraft.world.level.block.Blocks.CARVED_PUMPKIN)
                || !level.getBlockState(clicked.below()).is(net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE)) {
            return InteractionResult.FAIL;
        }
        level.removeBlock(clicked.above(), false);
        level.removeBlock(clicked, false);
        level.removeBlock(clicked.below(), false);
        net.minecraft.world.entity.Entity golem =
                net.minecraft.world.entity.EntityTypes.WITHER_SKELETON.create(
                        level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (golem == null) {
            return InteractionResult.FAIL;
        }
        golem.setPos(clicked.getX() + 0.5, clicked.getY() - 1, clicked.getZ() + 0.5);
        level.addFreshEntity(golem);
        return InteractionResult.FAIL;
    }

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

            boolean sifted = "SIFTED_ORE".equals(id);
            String product;
            int cost = 1;
            if (sifted) {
                product = WASHER_DUSTS[level.getRandom().nextInt(WASHER_DUSTS.length)];
            } else if (id == null && slot.is(Items.SAND) && slot.getCount() >= 2) {
                product = "SALT";
                cost = 2;
            } else if ("PULVERIZED_ORE".equals(id)) {
                product = "PURE_ORE_CLUSTER";
            } else continue;

            // Upstream non-legacy mode requires a free slot regardless of the random roll.
            ItemStack output = SlimefunItems.stack(product);
            Container target = Machines.findOutputInventory(level, dispenser,
                    sifted ? SlimefunItems.stack("DEBUG_FISH") : output);
            if (target == null) {
                player.sendSystemMessage(Component.literal("The machine inventory is full."));
                return InteractionResult.FAIL;
            }
            slot.shrink(cost);
            Machines.insertInto(target, output);
            if (sifted) Machines.insertInto(target, SlimefunItems.stack("STONE_CHUNK"));
            target.setChanged();
            dispenser.setChanged();
            level.playSound(null, clicked, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 1, 1);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SPLASH, clicked.getX() + .5, clicked.getY() + .5,
                        clicked.getZ() + .5, 12, .25, .25, .25, .1);
                // SNH multiblock dressing: the washer is a SPECIAL-mode machine,
                // so its craft fx + sigil accent are hooked here rather than in Machines
                com.slimefun.fabric.horizons.MultiblockFx.crafted(machine.name(), server, dispPos);
            }
            return InteractionResult.FAIL;
        }

        player.sendSystemMessage(Component.literal("Put Sifted Ore into the dispenser."));
        return InteractionResult.FAIL;
    }

    /** Panning Machine: hold gravel or soul sand, right-click the trapdoor. */
    private static InteractionResult pan(Player player, Level level, BlockPos clicked) {
        ItemStack held = player.getMainHandItem();
        ItemStack[] outputs = panOutputs().get(held.getItem());
        if (outputs == null) {
            player.sendSystemMessage(Component.literal("Hold gravel, soul sand or soul soil and right-click."));
            return InteractionResult.FAIL;
        }

        ItemStack output = outputs[level.getRandom().nextInt(outputs.length)].copy();
        if (!(level instanceof ServerLevel server)) return InteractionResult.PASS;
        pans.add(new Pan(server, clicked.immutable(), server.getServer().getTickCount(),
                Block.getId(Block.byItem(held.getItem()).defaultBlockState()), output));
        if (!player.isCreative()) held.shrink(1);
        return InteractionResult.FAIL;
    }

    /** Table Saw: tagged logs -> 8 planks, tagged planks -> 4 sticks. */
    private static InteractionResult tableSaw(Player player, Level level, BlockPos clicked) {
        ItemStack held = player.getMainHandItem();
        String name = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();

        ItemStack output = null;
        if (held.is(ItemTags.LOGS)) {
            name = name.replace("stripped_", "");
            int split = name.lastIndexOf('_');
            if (split > 0) output = stackNamed(name.substring(0, split) + "_planks", 8);
        } else if (held.is(ItemTags.PLANKS)) {
            output = new ItemStack(Items.STICK, 4);
        }

        if (output == null) {
            player.sendSystemMessage(Component.literal("Hold a log or planks to saw them."));
            return InteractionResult.FAIL;
        }

        level.levelEvent(2001, clicked, Block.getId(Block.byItem(held.getItem()).defaultBlockState()));
        if (!player.isCreative()) held.shrink(1);
        deliver(level, clicked, clicked, output);
        return InteractionResult.FAIL;
    }

    private static ItemStack stackNamed(String path, int count) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(path));
        return item == Items.AIR ? null : new ItemStack(item, count);
    }
}
