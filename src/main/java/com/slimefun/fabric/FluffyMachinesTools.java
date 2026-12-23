package com.slimefun.fabric;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * FluffyMachines handheld area tools, ported from upstream
 * {@code items/tools/Scythe.java}, {@code UpgradedLumberAxe.java} and
 * {@code UpgradedExplosiveTool.java}.
 *
 * <p>Scythe: mature-crop vein harvest, five blocks total. Upgraded Lumber
 * Axe: log vein mining and right-click vein stripping, both with the upstream
 * two-block diagonal reach and 200-block cap. Upgraded explosive tools:
 * directional 5x5x5 excavation, the shovel's upstream material whitelist and
 * one durability point per extra block. Bukkit protection/plugin events do
 * not exist on Fabric; those integration hooks are the intentional deviation.
 * Slimefun-owned blocks are always excluded.
 */
final class FluffyMachinesTools {

    private static final int SCYTHE_MAX_BROKEN = 5;
    private static final int LUMBER_MAX_BLOCKS = 200;
    private static final int LUMBER_RANGE = 2;
    private static final int EXPLOSIVE_RANGE = 2;

    private FluffyMachinesTools() {}


    /**
     * Upstream's Paxel temporarily swaps its visible material to whichever of
     * shovel/axe/pickaxe fits the target. The vanilla-client rule forbids
     * runtime base-item swaps, so the port copies the corresponding vanilla
     * tool and attribute components instead - same mining speed/drop and
     * melee characteristics, without changing the visible diamond pickaxe.
     */
    static void preparePaxel(ServerPlayer player, BlockState state) {
        ItemStack paxel = player.getMainHandItem();
        if (!"PAXEL".equals(SlimefunItems.idOf(paxel)) || !usable(player, "PAXEL")) {
            return;
        }
        ItemStack reference = new ItemStack(Items.DIAMOND_PICKAXE);
        ItemStack shovel = new ItemStack(Items.DIAMOND_SHOVEL);
        ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
        var shovelTool = shovel.get(DataComponents.TOOL);
        var axeTool = axe.get(DataComponents.TOOL);
        if (shovelTool != null && shovelTool.getMiningSpeed(state) > 1.0f) {
            reference = shovel;
        } else if (axeTool != null && axeTool.getMiningSpeed(state) > 1.0f) {
            reference = axe;
        }
        copyToolComponents(paxel, reference);
    }

    /** Upstream entity hits always force the axe side of the Paxel. */
    static void preparePaxelForEntity(ServerPlayer player) {
        ItemStack paxel = player.getMainHandItem();
        if ("PAXEL".equals(SlimefunItems.idOf(paxel)) && usable(player, "PAXEL")) {
            copyToolComponents(paxel, new ItemStack(Items.DIAMOND_AXE));
        }
    }

    private static void copyToolComponents(ItemStack target, ItemStack reference) {
        target.set(DataComponents.TOOL, reference.get(DataComponents.TOOL));
        target.set(DataComponents.ATTRIBUTE_MODIFIERS,
                reference.get(DataComponents.ATTRIBUTE_MODIFIERS));
    }

    /** Dispatch area-tool behavior before the vanilla break of the clicked block. */
    static void beforeBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        ItemStack tool = player.getMainHandItem();
        String toolId = SlimefunItems.idOf(tool);
        if (toolId == null || !usable(player, toolId)) {
            return;
        }
        if ("SCYTHE".equals(toolId) && isMatureCrop(state)) {
            scytheBreak(level, player, pos, tool);
        } else if ("UPGRADED_LUMBER_AXE".equals(toolId) && state.is(BlockTags.LOGS)
                && SlimefunBlocks.idAt(level, pos) == null) {
            lumberBreak(level, player, pos, tool);
        } else if ("UPGRADED_EXPLOSIVE_PICKAXE".equals(toolId)
                || "UPGRADED_EXPLOSIVE_SHOVEL".equals(toolId)) {
            explosiveBreak(level, player, pos, tool, "UPGRADED_EXPLOSIVE_SHOVEL".equals(toolId));
        }
    }

    /**
     * Strip the connected log vein, skipping the clicked log because returning
     * PASS lets the vanilla diamond-axe interaction strip that block itself.
     */
    static void stripAdditionalLogs(ServerLevel level, ServerPlayer player, BlockPos clicked) {
        if (!"UPGRADED_LUMBER_AXE".equals(SlimefunItems.idOf(player.getMainHandItem()))
                || !usable(player, "UPGRADED_LUMBER_AXE")
                || !isUnstrippedLog(level.getBlockState(clicked))) {
            return;
        }
        List<BlockPos> logs = findConnected(level, clicked, LUMBER_MAX_BLOCKS, LUMBER_RANGE,
                FluffyMachinesTools::isUnstrippedLog);
        boolean playedSound = false;
        for (BlockPos pos : logs) {
            if (pos.equals(clicked) || SlimefunBlocks.idAt(level, pos) != null) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getKey(state.getBlock()).getPath();
            var stripped = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .get(Identifier.withDefaultNamespace("stripped_" + path));
            if (stripped.isEmpty()) {
                continue;
            }
            level.setBlockAndUpdate(pos, stripped.get().value().withPropertiesOf(state));
            if (!playedSound) {
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AXE_STRIP.value(),
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 1.0f);
                playedSound = true;
            }
        }
    }

    private static boolean usable(ServerPlayer player, String sfId) {
        return Addons.isEnabled("fluffymachines")
                && !SlimefunItems.disabledFor(player.level().getServer(), sfId)
                && Researches.isUnlocked(player, sfId);
    }

    private static boolean isMatureCrop(BlockState state) {
        if (!state.is(BlockTags.CROPS)) {
            return false;
        }
        IntegerProperty ageProperty = ageProperty(state);
        if (ageProperty == null) {
            return false;
        }
        int maxAge = ageProperty.getPossibleValues().stream()
                .mapToInt(Integer::intValue).max().orElse(0);
        return state.getValue(ageProperty) == maxAge;
    }

    private static IntegerProperty ageProperty(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if ("age".equals(property.getName()) && property instanceof IntegerProperty ip) {
                return ip;
            }
        }
        return null;
    }

    /** Upstream Scythe: vein-find up to five crop blocks, then harvest all but the clicked crop. */
    private static void scytheBreak(ServerLevel level, ServerPlayer player, BlockPos start, ItemStack tool) {
        List<BlockPos> crops = findConnected(level, start, SCYTHE_MAX_BROKEN, 1,
                state -> state.is(BlockTags.CROPS));
        for (BlockPos pos : crops) {
            if (pos.equals(start) || SlimefunBlocks.idAt(level, pos) != null) {
                continue;
            }
            if (player.isCreative()) {
                level.destroyBlock(pos, false);
            } else {
                breakNaturally(level, player, pos, tool);
            }
        }
    }

    /** Upstream lumber vein mining: two-block diagonal reach, including stripped and nether logs. */
    private static void lumberBreak(ServerLevel level, ServerPlayer player, BlockPos start, ItemStack tool) {
        List<BlockPos> logs = findConnected(level, start, LUMBER_MAX_BLOCKS, LUMBER_RANGE,
                state -> state.is(BlockTags.LOGS));
        for (BlockPos pos : logs) {
            if (!pos.equals(start) && SlimefunBlocks.idAt(level, pos) == null) {
                breakNaturally(level, player, pos, tool);
            }
        }
    }

    /**
     * Upgraded explosive tools: a 5x5x5 cube whose center is two blocks in
     * the player's facing direction (or straight up/down at steep pitches).
     * The shovel uses upstream's EXPLOSIVE_SHOVEL_BLOCKS whitelist; the
     * pickaxe uses the generic breakable-block check. Every extra block costs
     * one durability point, upstream DamageableItem semantics.
     */
    private static void explosiveBreak(ServerLevel level, ServerPlayer player, BlockPos start,
            ItemStack tool, boolean shovel) {
        level.explode(null, start.getX() + 0.5, start.getY() + 0.5, start.getZ() + 0.5,
                0.0f, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
        level.playSound(null, start, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                net.minecraft.sounds.SoundSource.BLOCKS, 0.2f, 1.0f);

        Direction face = player.getDirection();
        if (player.getXRot() > 67.5f) {
            face = Direction.DOWN;
        } else if (player.getXRot() < -67.5f) {
            face = Direction.UP;
        }
        BlockPos center = start.relative(face, EXPLOSIVE_RANGE);
        for (int x = -EXPLOSIVE_RANGE; x <= EXPLOSIVE_RANGE; x++) {
            for (int y = -EXPLOSIVE_RANGE; y <= EXPLOSIVE_RANGE; y++) {
                for (int z = -EXPLOSIVE_RANGE; z <= EXPLOSIVE_RANGE; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (pos.equals(start) || !explosiveCanBreak(level, pos, shovel)) {
                        continue;
                    }
                    breakNaturally(level, player, pos, tool);
                    if (!tool.isEmpty()) {
                        tool.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                    }
                }
            }
        }
    }

    private static boolean explosiveCanBreak(ServerLevel level, BlockPos pos, boolean shovel) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(level, pos) < 0
                || !level.getWorldBorder().isWithinBounds(pos)
                || SlimefunBlocks.idAt(level, pos) != null) {
            return false;
        }
        if (!shovel) {
            return true;
        }
        if (state.is(BlockTags.SAND) || state.is(BlockTags.CONCRETE_POWDERS)) {
            return true;
        }
        Block block = state.getBlock();
        return block == Blocks.SNOW || block == Blocks.SNOW_BLOCK
                || block == Blocks.GRAVEL || block == Blocks.CLAY
                || block == Blocks.SOUL_SAND || block == Blocks.SOUL_SOIL
                || block == Blocks.DIRT || block == Blocks.COARSE_DIRT
                || block == Blocks.GRASS_BLOCK || block == Blocks.DIRT_PATH
                || block == Blocks.ROOTED_DIRT || block == Blocks.MUD
                || block == Blocks.FARMLAND || block == Blocks.PODZOL
                || block == Blocks.MYCELIUM;
    }

    private static boolean isUnstrippedLog(BlockState state) {
        if (!state.is(BlockTags.LOGS)) {
            return false;
        }
        return !net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(state.getBlock()).getPath().startsWith("stripped_");
    }

    /** Breadth-first form of upstream's recursive vein expansion. */
    private static List<BlockPos> findConnected(ServerLevel level, BlockPos start, int limit, int range,
            Predicate<BlockState> predicate) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (!predicate.test(level.getBlockState(start))) {
            return found;
        }
        found.add(start);
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos anchor = queue.removeFirst();
            for (int x = -range; x <= range && found.size() < limit; x++) {
                for (int y = -range; y <= range && found.size() < limit; y++) {
                    for (int z = -range; z <= range && found.size() < limit; z++) {
                        if (x == 0 && y == 0 && z == 0) {
                            continue;
                        }
                        BlockPos next = anchor.offset(x, y, z);
                        if (seen.add(next) && predicate.test(level.getBlockState(next))) {
                            found.add(next);
                            queue.addLast(next);
                        }
                    }
                }
            }
        }
        return found;
    }

    private static void breakNaturally(ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack tool) {
        BlockState state = level.getBlockState(pos);
        Block.dropResources(state, level, pos, level.getBlockEntity(pos), player, tool);
        level.destroyBlock(pos, false);
    }
}
