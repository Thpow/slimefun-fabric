package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

final class FluffyMachinesTools {
    private static final int LUMBER_LIMIT = 200;
    private static final int SCYTHE_LIMIT = 5;
    private static final int RANGE = 2;
    private static final List<BlockPos> LUMBER_NEIGHBORS = lumberNeighbors();
    private static final List<BlockPos> CROP_NEIGHBORS = List.of(
            new BlockPos(0, 1, 0), new BlockPos(0, -1, 0),
            new BlockPos(0, 0, -1), new BlockPos(1, 0, 0), new BlockPos(0, 0, 1), new BlockPos(-1, 0, 0),
            new BlockPos(1, 0, -1), new BlockPos(-1, 0, -1), new BlockPos(1, 0, 1), new BlockPos(-1, 0, 1));
    private static final Set<Block> SHOVEL_BLOCKS = Set.of(
            Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.GRASS_BLOCK, Blocks.DIRT_PATH, Blocks.ROOTED_DIRT,
            Blocks.MUD, Blocks.FARMLAND, Blocks.PODZOL, Blocks.MYCELIUM,
            Blocks.SNOW, Blocks.SNOW_BLOCK, Blocks.GRAVEL, Blocks.CLAY, Blocks.SOUL_SAND, Blocks.SOUL_SOIL);
    private static final Set<Block> AXE_BLOCKS = Set.of(
            Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.CRAFTING_TABLE, Blocks.SMITHING_TABLE,
            Blocks.LOOM, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE, Blocks.BARREL, Blocks.JUKEBOX,
            Blocks.CAMPFIRE, Blocks.BOOKSHELF, Blocks.JACK_O_LANTERN, Blocks.CARVED_PUMPKIN,
            Blocks.PUMPKIN, Blocks.MELON, Blocks.COMPOSTER, Blocks.BEEHIVE, Blocks.BEE_NEST,
            Blocks.NOTE_BLOCK, Blocks.LADDER, Blocks.COCOA, Blocks.DAYLIGHT_DETECTOR, Blocks.MUSHROOM_STEM,
            Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.BAMBOO, Blocks.VINE, Blocks.LECTERN);
    private static final Set<Block> UNBREAKABLE = Set.of(
            Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK, Blocks.BEDROCK,
            Blocks.BARRIER, Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME, Blocks.END_GATEWAY,
            Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID, Blocks.JIGSAW);
    private static final ThreadLocal<Boolean> SECONDARY_BREAK = new ThreadLocal<>();
    private static Tool paxelTool;

    private FluffyMachinesTools() {}

    static void register() {
        // Inspect the origin before SlimefunBlocks clears tracked-block metadata.
        var phase = Identifier.fromNamespaceAndPath("slimefun", "fluffy_area_tools");
        PlayerBlockBreakEvents.AFTER.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        PlayerBlockBreakEvents.AFTER.register(phase, FluffyMachinesTools::afterBreak);
    }

    static void configurePaxel(ItemStack stack) {
        if (paxelTool == null && Blocks.STONE.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            paxelTool = buildPaxelTool();
        }
        if (paxelTool != null) {
            stack.set(DataComponents.TOOL, paxelTool);
        }
    }

    private static Tool buildPaxelTool() {
        Tool pick = Items.DIAMOND_PICKAXE.components().get(DataComponents.TOOL);
        Tool axe = Items.DIAMOND_AXE.components().get(DataComponents.TOOL);
        Tool shovel = Items.DIAMOND_SHOVEL.components().get(DataComponents.TOOL);
        record Performance(float speed, boolean drops) {}
        var overrides = new LinkedHashMap<Performance, List<Holder<Block>>>();
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            Tool selected = isShovelBlock(state) ? shovel : isAxeBlock(state) ? axe : pick;
            float speed = selected.getMiningSpeed(state);
            boolean drops = selected.isCorrectForDrops(state);
            if (speed != pick.getMiningSpeed(state) || drops != pick.isCorrectForDrops(state)) {
                overrides.computeIfAbsent(new Performance(speed, drops), ignored -> new ArrayList<>())
                        .add(block.builtInRegistryHolder());
            }
        }
        List<Tool.Rule> rules = new ArrayList<>();
        overrides.forEach((performance, blocks) -> rules.add(new Tool.Rule(HolderSet.direct(blocks),
                Optional.of(performance.speed()), Optional.of(performance.drops()))));
        rules.addAll(pick.rules());
        return new Tool(List.copyOf(rules), pick.defaultMiningSpeed(), pick.damagePerBlock(),
                pick.canDestroyBlocksInCreative());
    }

    static InteractionResult useBlock(ServerLevel level, ServerPlayer player, BlockPos origin, String id) {
        if ("SCYTHE".equals(id)) {
            return InteractionResult.FAIL;
        }
        if ("UPGRADED_LUMBER_AXE".equals(id) && isUnstrippedLog(level.getBlockState(origin))) {
            for (BlockPos pos : vein(level, origin, LUMBER_LIMIT, LUMBER_NEIGHBORS,
                    FluffyMachinesTools::isUnstrippedLog)) {
                if (!canChange(level, player, pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                Identifier key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                var stripped = BuiltInRegistries.BLOCK.get(key.withPrefix("stripped_"));
                if (stripped.isPresent() && canBreak(level, player, pos, state)) {
                    level.setBlockAndUpdate(pos, stripped.get().value().withPropertiesOf(state));
                    level.playSound(null, pos, SoundEvents.AXE_STRIP.value(), SoundSource.BLOCKS, 1, 1);
                }
            }
        }
        return InteractionResult.PASS;
    }

    private static void afterBreak(Level world, Player player, BlockPos origin, BlockState state, BlockEntity entity) {
        if (SECONDARY_BREAK.get() != null || !(world instanceof ServerLevel level)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        String id = SlimefunItems.idOf(tool);
        if (id == null || !FluffyMachinesMechanics.usable(serverPlayer, id)) {
            return;
        }
        switch (id) {
            case "UPGRADED_LUMBER_AXE" -> {
                if (state.is(BlockTags.LOGS) && SlimefunBlocks.idAt(level, origin) == null) {
                    for (BlockPos pos : vein(level, origin, LUMBER_LIMIT, LUMBER_NEIGHBORS,
                            candidate -> candidate.is(BlockTags.LOGS))) {
                        breakSecondary(level, serverPlayer, pos, tool, true);
                    }
                }
            }
            case "SCYTHE" -> {
                if (isMature(state)) {
                    for (BlockPos pos : vein(level, origin, SCYTHE_LIMIT, CROP_NEIGHBORS,
                            candidate -> candidate.is(BlockTags.CROPS))) {
                        breakSecondary(level, serverPlayer, pos, tool, !player.isCreative());
                    }
                }
            }
            case "UPGRADED_EXPLOSIVE_PICKAXE", "UPGRADED_EXPLOSIVE_SHOVEL" ->
                    explode(level, serverPlayer, origin, tool, id.equals("UPGRADED_EXPLOSIVE_SHOVEL"));
            default -> { }
        }
    }

    private static boolean isMature(BlockState state) {
        for (var property : state.getProperties()) {
            if (property instanceof IntegerProperty age && age.getName().equals("age")) {
                return state.getValue(age).equals(age.getPossibleValues().getLast());
            }
        }
        return false;
    }

    private static void explode(ServerLevel level, ServerPlayer player, BlockPos origin, ItemStack tool,
            boolean shovel) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5, 1, 0, 0, 0, 0);
        level.playSound(null, origin, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.2f, 1);
        Direction facing = player.getXRot() > 67.5f ? Direction.DOWN
                : player.getXRot() < -67.5f ? Direction.UP : player.getDirection();
        BlockPos center = origin.relative(facing, RANGE);
        for (int x = -RANGE; x <= RANGE; x++) {
            for (int y = -RANGE; y <= RANGE; y++) {
                for (int z = -RANGE; z <= RANGE; z++) {
                    // Fabric's AFTER event runs before vanilla mines the clicked block and drops its loot.
                    if (tool.isEmpty() || (tool.isDamageableItem() && tool.getDamageValue() >= tool.getMaxDamage() - 1)) {
                        return;
                    }
                    BlockPos pos = center.offset(x, y, z);
                    if (pos.equals(origin) || !validTarget(level, pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    boolean eligible = shovel ? isShovelBlock(state)
                            : !state.isAir() && !(state.getBlock() instanceof LiquidBlock)
                                    && !UNBREAKABLE.contains(state.getBlock()) && state.getDestroySpeed(level, pos) >= 0;
                    if (eligible && breakSecondary(level, player, pos, tool, true)) {
                        tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
                    }
                }
            }
        }
    }

    private static boolean breakSecondary(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool,
            boolean drops) {
        if (!canChange(level, player, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !canBreak(level, player, pos, state) || level.getBlockState(pos) != state) {
            return false;
        }
        BlockEntity entity = level.getBlockEntity(pos);
        if (drops && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state))) {
            Block.dropResources(state, level, pos, entity, null, tool);
        }
        if (!level.destroyBlock(pos, false)) {
            return false;
        }
        SECONDARY_BREAK.set(Boolean.TRUE);
        try {
            PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, entity);
        } finally {
            SECONDARY_BREAK.remove();
        }
        return true;
    }

    private static boolean canChange(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return validTarget(level, pos) && level.mayInteract(player, pos)
                && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                && SlimefunBlocks.idAt(level, pos) == null;
    }

    private static boolean canBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, entity)) {
            return true;
        }
        PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, entity);
        return false;
    }

    private static boolean validTarget(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos);
    }

    private static boolean isShovelBlock(BlockState state) {
        return state.is(BlockTags.SAND) || state.is(BlockTags.CONCRETE_POWDERS)
                || SHOVEL_BLOCKS.contains(state.getBlock());
    }

    private static boolean isAxeBlock(BlockState state) {
        return state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.SIGNS) || state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.FENCE_GATES)
                || state.is(BlockTags.WOODEN_TRAPDOORS) || state.is(BlockTags.WOODEN_PRESSURE_PLATES)
                || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_BUTTONS) || state.is(BlockTags.BANNERS) || state.is(BlockTags.LEAVES)
                || AXE_BLOCKS.contains(state.getBlock());
    }

    private static boolean isUnstrippedLog(BlockState state) {
        return state.is(BlockTags.LOGS)
                && !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().startsWith("stripped_");
    }

    private static List<BlockPos> vein(ServerLevel level, BlockPos origin, int limit, List<BlockPos> neighbors,
            Predicate<BlockState> matches) {
        List<BlockPos> found = new ArrayList<>(limit);
        expand(level, origin, limit, neighbors, matches, found, new HashSet<>());
        return found.subList(1, found.size());
    }

    private static void expand(ServerLevel level, BlockPos pos, int limit, List<BlockPos> neighbors,
            Predicate<BlockState> matches, List<BlockPos> found, Set<BlockPos> visited) {
        found.add(pos);
        visited.add(pos);
        for (BlockPos offset : neighbors) {
            if (found.size() == limit) {
                return;
            }
            BlockPos next = pos.offset(offset);
            if (!visited.contains(next) && validTarget(level, next) && matches.test(level.getBlockState(next))) {
                expand(level, next, limit, neighbors, matches, found, visited);
            }
        }
    }

    private static List<BlockPos> lumberNeighbors() {
        List<BlockPos> neighbors = new ArrayList<>();
        for (int x = -RANGE; x <= RANGE; x++) {
            for (int z = -RANGE; z <= RANGE; z++) {
                for (int y = -RANGE; y <= RANGE; y++) {
                    neighbors.add(new BlockPos(x, y, z));
                }
            }
        }
        return List.copyOf(neighbors);
    }
}
