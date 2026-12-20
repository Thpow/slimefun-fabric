package com.slimefun.fabric.crafting;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * IndustrialMiner / AdvancedIndustrialMiner: the multiblock fuel-driven miner.
 * Ported from {@code IndustrialMiner}/{@code MiningTask}: clicking the blast
 * furnace starts a task that mines a square of columns below the machine
 * (range 3 = 7x7, advanced 5 = 11x11), one ore per ~4 ticks, fuel consumed
 * per ore from the chest, output pushed into the chest.
 */
public final class Miners {

    private Miners() {}

    private static final Map<String, MinerTask> ACTIVE = new HashMap<>();

    private record MinerTask(String key, boolean advanced, int x, int z, int y,
            int startX, int endX, int startZ, int endZ, int fuel, int ores,
            int cooldown) {
        MinerTask advance(int x, int z, int fuel, int ores, int cooldown) {
            return new MinerTask(key, advanced, x, z, y, startX, endX, startZ, endZ,
                    fuel, ores, cooldown);
        }
    }

    /** Fuel: item -> ores it can mine (MachineFuel ticks = max ores). */
    private static int fuelValue(ItemStack s, boolean advanced) {
        String sf = SlimefunItems.idOf(s);
        if (advanced) {
            if (s.is(Items.LAVA_BUCKET)) {
                return 48;
            }
            if ("OIL_BUCKET".equals(sf)) {
                return 64;
            }
            if ("FUEL_BUCKET".equals(sf)) {
                return 128;
            }
            return 0;
        }
        if (s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.BLAZE_ROD)) {
            return 4;
        }
        if (s.is(Items.COAL_BLOCK)) {
            return 40;
        }
        if (s.is(Items.DRIED_KELP_BLOCK)) {
            return 10;
        }
        return s.getItem() instanceof net.minecraft.world.item.BlockItem bi
                && bi.getBlock().defaultBlockState().is(net.minecraft.tags.BlockTags.LOGS)
                ? 1 : 0;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 2 != 0) {
                return;
            }
            for (String key : new ArrayList<>(ACTIVE.keySet())) {
                MinerTask task = ACTIVE.get(key);
                ServerLevel level = levelOf(server, key);
                if (level == null || !tick(level, key, task)) {
                    ACTIVE.remove(key);
                }
            }
        });
    }

    private static ServerLevel levelOf(net.minecraft.server.MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        for (ServerLevel l : server.getAllLevels()) {
            if (l.dimension().identifier().toString().equals(dim)) {
                return l;
            }
        }
        return null;
    }

    /** Right-click on the blast furnace: starts the mining task. */
    public static InteractionResult interact(
            Machines.MachineDef machine, Player player, Level level, BlockPos clicked) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        boolean advanced = "AdvancedIndustrialMiner".equals(machine.name());
        // Chest = structure center (grid[4]), directly above the blast furnace.
        BlockPos chestPos = clicked.above();
        if (!(level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Place a chest above the blast furnace."));
            return InteractionResult.FAIL;
        }
        String key = dimKey(level) + ";" + clicked.getX() + ";" + clicked.getY() + ";" + clicked.getZ();
        if (ACTIVE.containsKey(key)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "The miner is already running."));
            return InteractionResult.FAIL;
        }
        int range = advanced ? 5 : 3;
        MinerTask task = new MinerTask(key, advanced,
                clicked.getX() - range, clicked.getZ() - range, clicked.getY() - 1,
                clicked.getX() - range, clicked.getX() + range,
                clicked.getZ() - range, clicked.getZ() + range, 0, 0, 0);
        ACTIVE.put(key, task);
        level.playSound(null, clicked, SoundEvents.PISTON_EXTEND,
                SoundSource.BLOCKS, 1.0f, 1.0f);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "The Industrial Miner has started mining."));
        return InteractionResult.FAIL;
    }

    private static boolean tick(ServerLevel level, String key, MinerTask task) {
        BlockPos furnace = furnacePos(key);
        if (furnace == null || !level.getBlockState(furnace).is(Blocks.BLAST_FURNACE)) {
            return false;
        }
        BlockPos chestPos = furnace.above();
        if (!(level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest)) {
            return false;
        }
        int cooldown = task.cooldown() - 1;
        if (cooldown > 0) {
            ACTIVE.put(key, task.advance(task.x(), task.z(), task.fuel(), task.ores(), cooldown));
            return true;
        }
        int fuel = task.fuel();
        if (fuel <= 0) {
            fuel = refuel(chest, task.advanced());
            if (fuel <= 0) {
                return false; // out of fuel -> stop
            }
        }
        // Scan the current column top-down for the next ore.
        for (int y = task.y(); y > level.getMinY(); y--) {
            BlockPos p = new BlockPos(task.x(), y, task.z());
            BlockState s = level.getBlockState(p);
            if (!canMine(s, task.advanced())) {
                continue;
            }
            if (!push(chest, outcome(level, p, s, task.advanced()))) {
                return false; // chest full
            }
            level.removeBlock(p, false);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                            ParticleTypes.BLOCK, s),
                    p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, furnace, SoundEvents.STONE_BREAK,
                    SoundSource.BLOCKS, 1.0f, 1.0f);
            ACTIVE.put(key, task.advance(task.x(), task.z(), fuel - 1, task.ores() + 1, 4));
            return true;
        }
        // Column exhausted -> advance cursor (NW -> SE).
        int x = task.x();
        int z = task.z();
        if (x < task.endX()) {
            x++;
        } else if (z < task.endZ()) {
            x = task.startX();
            z++;
        } else {
            return false; // finished
        }
        ACTIVE.put(key, task.advance(x, z, fuel, task.ores(), 5));
        return true;
    }

    private static BlockPos furnacePos(String key) {
        try {
            String[] p = key.substring(key.indexOf(';') + 1).split(";");
            return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]));
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean canMine(BlockState s, boolean advanced) {
        String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(s.getBlock()).getPath();
        if (key.equals("ancient_debris")) {
            return advanced; // can-mine-ancient-debris is off by default for the basic miner
        }
        // industrial_miner_ores: #slimefun:ores + gilded_blackstone.
        return key.endsWith("_ore") || key.contains("_ore_") || key.equals("gilded_blackstone");
    }

    private static ItemStack outcome(ServerLevel level, BlockPos pos, BlockState s, boolean silk) {
        if (silk) {
            return new ItemStack(s.getBlock().asItem());
        }
        // Basic miner drops the raw material (iron ore -> raw iron etc. handled
        // by the vanilla loot table of the block itself).
        List<ItemStack> drops = Block.getDrops(s, level, pos, null);
        return drops.isEmpty() ? new ItemStack(s.getBlock().asItem()) : drops.get(0);
    }

    private static int refuel(ChestBlockEntity chest, boolean advanced) {
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack s = chest.getItem(i);
            int fuel = fuelValue(s, advanced);
            if (fuel > 0) {
                s.shrink(1);
                chest.setChanged();
                return fuel;
            }
        }
        return 0;
    }

    private static boolean push(ChestBlockEntity chest, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack cur = chest.getItem(i);
            if (cur.isEmpty()) {
                chest.setItem(i, stack.copy());
                chest.setChanged();
                return true;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= cur.getMaxStackSize()) {
                cur.grow(stack.getCount());
                chest.setChanged();
                return true;
            }
        }
        return false;
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }
}
