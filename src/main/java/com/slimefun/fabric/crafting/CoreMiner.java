package com.slimefun.fabric.crafting;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** IndustrialMiner / MiningTask: warm up both pistons, then scan columns west to east. */
final class CoreMiner {
    private record Site(ServerLevel level, BlockPos furnace) {}
    private static final Map<Site, CoreMiner> active = new HashMap<>();
    private static final int[] WARMUP = {4, 10, 8, 10, 6, 9, 4, 7, 3, 5, 2, 4, 1, 3, 1, 2};
    private final ServerLevel level;
    private final BlockPos furnace;
    private final Player owner;
    private final boolean advanced;
    private final int range;
    private final Direction axis;
    private int x, z, fuel, mined, phase, wait = WARMUP[0];

    static void register() {
        define("IndustrialMiner", "IRON_BLOCK");
        define("AdvancedIndustrialMiner", "DIAMOND_BLOCK");
        ServerTickEvents.END_SERVER_TICK.register(server -> active.values().removeIf(CoreMiner::finished));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> active.clear());
    }

    private static void define(String name, String base) {
        if (Machines.get(name) == null) Machines.all().add(new Machines.MachineDef(name,
                new String[]{null, null, null, "PISTON", "CHEST", "PISTON", base, "BLAST_FURNACE", base},
                "UP", Machines.Mode.SPECIAL, "INDUSTRIAL_MINER"));
    }

    static InteractionResult start(Machines.MachineDef def, Player player, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.PASS;
        Site site = new Site(server, pos.immutable());
        if (active.putIfAbsent(site, new CoreMiner(site, player, def.name().startsWith("Advanced"))) != null) {
            player.sendSystemMessage(Component.literal("The miner is already running."));
        }
        return InteractionResult.FAIL;
    }

    private CoreMiner(Site site, Player owner, boolean advanced) {
        level = site.level();
        furnace = site.furnace();
        this.owner = owner;
        this.advanced = advanced;
        range = advanced ? 5 : 3;
        x = z = -range;
        axis = level.getBlockState(furnace.above().north()).is(Blocks.PISTON) ? Direction.NORTH : Direction.WEST;
    }

    private boolean stop(String message) {
        owner.sendSystemMessage(Component.literal(message));
        return true;
    }

    private boolean finished() {
        if (--wait > 0) return false;
        if (!level.getBlockState(furnace).is(Blocks.BLAST_FURNACE)
                || !level.getBlockState(furnace.above()).is(Blocks.CHEST)
                || !(level.getBlockEntity(furnace.above()) instanceof Container chest)) {
            return stop("Miner structure destroyed.");
        }
        if (phase < WARMUP.length + 4) {
            BlockPos pos = furnace.above().relative((phase & 2) == 0 ? axis : axis.getOpposite());
            var piston = level.getBlockState(pos);
            if (!piston.is(Blocks.PISTON) || piston.getValue(BlockStateProperties.FACING) != Direction.UP
                    || !(level.isEmptyBlock(pos.above()) || level.getBlockState(pos.above()).is(Blocks.PISTON_HEAD))) {
                return stop("Miner pistons must face up with space above them.");
            }
            boolean extend = (phase & 1) == 0;
            level.playSound(null, pos, extend ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT,
                    SoundSource.BLOCKS, .1f, 1);
            level.sendParticles(ParticleTypes.SMOKE, furnace.getX(), furnace.getY(), furnace.getZ(), 20, .7, .7, .7, 0);
            phase++;
            if (phase == 4 && !refuel(chest)) return stop("Miner out of fuel.");
            if (phase < WARMUP.length) wait = WARMUP[phase];
            else if (phase == WARMUP.length) wait = 2;
            else wait = (phase & 1) == 0 ? 1 : 3;
            if (phase < WARMUP.length + 4) return false;
        }
        phase = WARMUP.length;
        for (int y = furnace.getY() - 1; y > level.getMinY(); y--) {
            BlockPos pos = new BlockPos(furnace.getX() + x, y, furnace.getZ() + z);
            if (!level.mayInteract(owner, pos)) return stop("Miner cannot break blocks here.");
            Block block = level.getBlockState(pos).getBlock();
            ItemStack result = outcome(block);
            if (result.isEmpty() || SlimefunBlocks.idAt(level, pos) != null) continue;
            if (fuel == 0 && !refuel(chest)) return stop("Miner out of fuel.");
            if (!Machines.canFit(chest, result)) return stop("Miner chest full.");
            if (!level.removeBlock(pos, false)) return stop("Miner cannot remove ore.");
            Machines.insertInto(chest, result);
            chest.setChanged();
            level.levelEvent(2001, furnace, Block.getId(block.defaultBlockState()));
            level.playSound(null, furnace, SoundEvents.ARROW_HIT_PLAYER, SoundSource.BLOCKS, .2f, 1);
            fuel--;
            mined++;
            wait = 5;
            return false;
        }
        if (++x > range) {
            x = -range;
            if (++z > range) return stop("Mining finished: " + mined + " ores.");
        }
        wait = 6;
        return false;
    }

    private boolean refuel(Container chest) {
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack stack = chest.getItem(i);
            if (stack.isEmpty()) continue;
            String id = SlimefunItems.idOf(stack);
            if (advanced) {
                if ("OIL_BUCKET".equals(id)) fuel = 64;
                else if ("FUEL_BUCKET".equals(id)) fuel = 128;
                else if (id == null && stack.is(Items.LAVA_BUCKET)) fuel = 48;
            } else if (id == null) {
                if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.BLAZE_ROD)) fuel = 4;
                else if (stack.is(Items.COAL_BLOCK)) fuel = 40;
                else if (stack.is(Items.DRIED_KELP_BLOCK)) fuel = 10;
                else if (stack.is(ItemTags.LOGS)) fuel = 1;
            }
            if (fuel == 0) continue;
            stack.shrink(1);
            if (advanced) Machines.insertInto(chest, new ItemStack(Items.BUCKET));
            chest.setChanged();
            return true;
        }
        return false;
    }

    // OreDictionary17 delegates nether ores and gilded blackstone to OreDictionary16.
    private ItemStack outcome(Block block) {
        String key = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (key.startsWith("deepslate_")) key = key.substring("deepslate_".length());
        ItemStack normal = switch (key) {
            case "coal_ore" -> new ItemStack(Items.COAL);
            case "iron_ore" -> new ItemStack(Items.RAW_IRON);
            case "gold_ore" -> new ItemStack(Items.RAW_GOLD);
            case "copper_ore" -> new ItemStack(Items.RAW_COPPER);
            case "diamond_ore" -> new ItemStack(Items.DIAMOND);
            case "emerald_ore" -> new ItemStack(Items.EMERALD);
            case "redstone_ore" -> new ItemStack(Items.REDSTONE, 4 + level.getRandom().nextInt(2));
            case "lapis_ore" -> new ItemStack(Items.LAPIS_LAZULI, 4 + level.getRandom().nextInt(4));
            case "nether_gold_ore" -> new ItemStack(Items.GOLD_NUGGET, 2 + level.getRandom().nextInt(4));
            case "nether_quartz_ore" -> new ItemStack(Items.QUARTZ);
            case "gilded_blackstone" -> new ItemStack(block);
            default -> ItemStack.EMPTY;
        };
        return advanced && !normal.isEmpty() ? new ItemStack(block) : normal;
    }
}
