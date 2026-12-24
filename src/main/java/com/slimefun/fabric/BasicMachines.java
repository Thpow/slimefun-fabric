package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * Non-electric block machines: COMPOSTER and CRUCIBLE (cauldron use-block
 * converters) and INFUSED_HOPPER (item-sucking hopper tick).
 */
public final class BasicMachines {

    private record Task(ServerLevel level, BlockPos pos, ItemStack stack,
                        boolean water, boolean liquid, int ticks) {}

    private static final List<Task> TASKS = new ArrayList<>();

    private BasicMachines() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id == null || !(level instanceof ServerLevel sl)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);
            return switch (id) {
                case "COMPOSTER" -> compost(sp, sl, hit.getBlockPos(), held)
                        ? InteractionResult.FAIL : InteractionResult.PASS;
                case "CRUCIBLE" -> crucible(sp, sl, hit.getBlockPos(), held)
                        ? InteractionResult.FAIL : InteractionResult.PASS;
                default -> InteractionResult.PASS;
            };
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickTasks();
            if (server.getTickCount() % 8 == 0) {
                tickHoppers(server);
            }
        });
    }

    // ---------------- composter ----------------

    /** Composter: consume input, ~16 s of particles, output drops above (or into an OUTPUT_CHEST). */
    private static boolean compost(ServerPlayer p, ServerLevel level, BlockPos pos, ItemStack input) {
        ItemStack output = compostOutput(input);
        if (output == null) {
            if (!input.isEmpty()) {
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "This material cannot be composted."));
            }
            return false;
        }
        int need = compostInputCount(input);
        // upstream getOutput: the held stack must cover the recipe count — otherwise
        // a single leaf could compost into dirt (count-validation exploit)
        if (input.getCount() < need) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "This material cannot be composted."));
            return false;
        }
        input.shrink(need);
        TASKS.add(new Task(level, pos.above(), output, false, false, 320));
        return true;
    }

    private static int compostInputCount(ItemStack input) {
        if (input.is(Items.STONE) || input.is(Items.WHEAT)) {
            return input.is(Items.STONE) ? 4 : 4;
        }
        if (input.is(Items.SAND)) {
            return 2;
        }
        return 8; // leaves & saplings
    }

    private static ItemStack compostOutput(ItemStack input) {
        if (input.is(ItemTags.LEAVES) || input.is(ItemTags.SAPLINGS)) {
            return new ItemStack(Items.DIRT);
        }
        if (input.is(Items.STONE)) {
            return new ItemStack(Items.NETHERRACK);
        }
        if (input.is(Items.SAND)) {
            return new ItemStack(Items.SOUL_SAND);
        }
        if (input.is(Items.WHEAT)) {
            return new ItemStack(Items.NETHER_WART);
        }
        return null;
    }

    // ---------------- crucible ----------------

    /** Crucible: consume input -> liquid generated in the block above the crucible. */
    private static boolean crucible(ServerPlayer p, ServerLevel level, BlockPos pos, ItemStack input) {
        boolean water = input.is(ItemTags.LEAVES);
        int need = crucibleInputCount(input);
        if (need <= 0 || input.getCount() < need) {
            if (!input.isEmpty()) {
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "This material cannot be liquified."));
            }
            return false;
        }
        input.shrink(need);
        generateLiquid(level, pos.above(), water);
        return true;
    }

    private static int crucibleInputCount(ItemStack input) {
        if (input.is(ItemTags.LEAVES)) {
            return 16; // -> WATER
        }
        if (input.is(Items.OBSIDIAN)) {
            return 1;
        }
        if (input.is(Items.BLACKSTONE) || input.is(Items.TUFF)) {
            return 8;
        }
        if (input.is(Items.DEEPSLATE)) {
            return 10;
        }
        if (input.is(Items.STONE) || input.is(ItemTags.TERRACOTTA)
                || input.is(Items.BASALT) || input.is(Items.COBBLED_DEEPSLATE)) {
            return 12;
        }
        if (input.is(Items.COBBLESTONE) || input.is(Items.NETHERRACK)) {
            return 16;
        }
        return -1;
    }

    private static void generateLiquid(ServerLevel level, BlockPos pos, boolean water) {
        // Water generation is disabled in the Nether (allow-water-in-nether default).
        if (water && level.dimension() == Level.NETHER) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0, 0, 0, 0);
            return;
        }
        BlockState above = level.getBlockState(pos);
        if (water ? (above.is(Blocks.WATER) || above.is(Blocks.WATER_CAULDRON))
                : (above.is(Blocks.LAVA) || above.is(Blocks.LAVA_CAULDRON))) {
            // raise a water-cauldron level when possible
            if (above.is(Blocks.WATER_CAULDRON)) {
                int lvl = above.getValue(LayeredCauldronBlock.LEVEL);
                if (lvl < 3) {
                    level.setBlock(pos, above.setValue(LayeredCauldronBlock.LEVEL, lvl + 1), 3);
                }
            }
            return;
        }
        if (water ? (above.is(Blocks.LAVA) || above.is(Blocks.LAVA_CAULDRON))
                : (above.is(Blocks.WATER) || above.is(Blocks.WATER_CAULDRON))) {
            boolean full = above.is(Blocks.LAVA_CAULDRON) || above.is(Blocks.WATER)
                    || above.is(Blocks.LAVA)
                    || (above.hasProperty(LayeredCauldronBlock.LEVEL)
                            && above.getValue(LayeredCauldronBlock.LEVEL) == 3);
            level.setBlock(pos, (full ? Blocks.OBSIDIAN : Blocks.STONE).defaultBlockState(), 3);
            return;
        }
        // delayed liquid placement (SF4 runs 50 ticks later)
        TASKS.add(new Task(level, pos, ItemStack.EMPTY, water, true, 50));
        level.sendParticles(ParticleTypes.LARGE_SMOKE,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0, 0, 0, 0);
    }

    private static void placeLiquid(ServerLevel level, BlockPos pos, boolean water) {
        BlockState cur = level.getBlockState(pos);
        if (cur.isAir()) {
            level.setBlock(pos, (water ? Blocks.WATER : Blocks.LAVA).defaultBlockState(), 3);
        } else if (cur.is(Blocks.CAULDRON)) {
            BlockState filled = water
                    ? Blocks.WATER_CAULDRON.defaultBlockState()
                            .setValue(LayeredCauldronBlock.LEVEL, 1)
                    : Blocks.LAVA_CAULDRON.defaultBlockState();
            level.setBlock(pos, filled, 3);
        }
    }

    // ---------------- infused hopper ----------------

    private static void tickHoppers(net.minecraft.server.MinecraftServer server) {
        SlimefunStorage st = SlimefunStorage.get(server);
        for (String hopperKey : st.keysWithId("INFUSED_HOPPER")) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, hopperKey)) continue;
            var en = java.util.Map.entry(hopperKey, "INFUSED_HOPPER");
            String[] p = en.getKey().split(";");
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    net.minecraft.resources.Identifier.parse(p[0])));
            if (level == null) {
                continue;
            }
            BlockPos pos = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                    Integer.parseInt(p[3]));
            if (!level.isLoaded(pos)
                    || !(level.getBlockEntity(pos) instanceof HopperBlockEntity)) {
                continue;
            }
            // toggleable: skip when the hopper is powered off by redstone
            if (!level.getBlockState(pos).getValue(BlockStateProperties.ENABLED)) {
                continue;
            }
            AABB box = new AABB(pos).move(0.5, 1.2, 0.5).inflate(3.5);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box)) {
                if (item.isAlive() && !item.getItem().isEmpty() && !item.hasPickUpDelay()) {
                    item.teleportTo(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
                    item.setDeltaMovement(item.getDeltaMovement().x, 0.1,
                            item.getDeltaMovement().z);
                }
            }
        }
    }

    // ---------------- delayed tasks ----------------

    private static void tickTasks() {
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.ticks() > 0) {
                TASKS.set(TASKS.indexOf(t), new Task(t.level(), t.pos(), t.stack(),
                        t.water(), t.liquid(), t.ticks() - 1));
                continue;
            }
            it.remove();
            if (t.liquid()) {
                placeLiquid(t.level(), t.pos(), t.water());
            } else if (!pushOutputChest(t.level(), t.pos(), t.stack())) {
                ItemEntity e = new ItemEntity(t.level(),
                        t.pos().getX() + 0.5, t.pos().getY() + 1.0, t.pos().getZ() + 0.5,
                        t.stack());
                t.level().addFreshEntity(e);
            }
        }
    }

    private static boolean pushOutputChest(ServerLevel level, BlockPos pos, ItemStack stack) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos p = pos.relative(dir);
            if (!"OUTPUT_CHEST".equals(SlimefunBlocks.idAt(level, p))
                    || !(level.getBlockEntity(p) instanceof net.minecraft.world.Container inv)) {
                continue;
            }
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack cur = inv.getItem(i);
                if (cur.isEmpty()) {
                    inv.setItem(i, stack.copy());
                    return true;
                }
                if (ItemStack.isSameItemSameComponents(cur, stack)
                        && cur.getCount() < cur.getMaxStackSize()) {
                    cur.grow(stack.getCount());
                    inv.setItem(i, cur);
                    return true;
                }
            }
        }
        return false;
    }
}
