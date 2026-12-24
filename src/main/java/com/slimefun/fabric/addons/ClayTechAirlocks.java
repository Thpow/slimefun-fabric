package com.slimefun.fabric.addons;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class ClayTechAirlocks {
    private static final String PLATE = "CT_CLAY_AIR_LOCK_PLATE";
    private static final String PANEL = "CT_CLAY_AIR_LOCK_BLOCK";
    private static final Map<ServerLevel, List<Door>> OPEN = new HashMap<>();

    private record Door(List<BlockPos> panels, long closeAt) {}

    private ClayTechAirlocks() {}

    static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || !(world instanceof ServerLevel level)
                    || hand != InteractionHand.MAIN_HAND || SlimefunBlocks.bypassesInteraction(player, hand)
                    || !PLATE.equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))) {
                return InteractionResult.PASS;
            }
            openMenu(serverPlayer, level, hit.getBlockPos());
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_LEVEL_TICK.register(level -> closeDoors(level, door -> door.closeAt() <= level.getGameTime()));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> closeDoors(level, door ->
                door.panels().stream().anyMatch(pos -> pos.getX() >> 4 == chunk.getPos().x()
                        && pos.getZ() >> 4 == chunk.getPos().z())));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                closeDoors(level, door -> true);
            }
        });
    }

    private static void openMenu(ServerPlayer player, ServerLevel level, BlockPos pos) {
        var storage = SlimefunStorage.get(level.getServer());
        var state = storage.machineState(Electric.posKey(
                level.dimension().identifier().toString(), pos));
        var buttons = new SimpleContainer(27);
        buttons.setItem(11, new ItemStack(Items.STAINED_GLASS_PANE.red()));
        buttons.setItem(15, new ItemStack(Items.STAINED_GLASS_PANE.green()));
        updateClock(buttons, state.getIntOr("wait-time", 5));
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
                new ChestMenu(MenuType.GENERIC_9x3, id, inventory, buttons, 3) {
                    @Override
                    public boolean stillValid(Player viewer) {
                        return viewer.level() == level && viewer.distanceToSqr(Vec3.atCenterOf(pos)) <= 64
                                && PLATE.equals(SlimefunBlocks.idAt(level, pos));
                    }

                    @Override
                    public void clicked(int slot, int button, ContainerInput input, Player viewer) {
                        if (button != 0 || input != ContainerInput.PICKUP || !stillValid(viewer)) {
                            return;
                        }
                        int seconds = state.getIntOr("wait-time", 5);
                        if (slot == 11 && seconds > 1) {
                            seconds--;
                        } else if (slot == 15 && seconds < Integer.MAX_VALUE) {
                            seconds++;
                        } else {
                            return;
                        }
                        state.putInt("wait-time", seconds);
                        storage.setDirty();
                        updateClock(buttons, seconds);
                    }
                }, Component.literal("Clay Airlock")));
    }

    private static void updateClock(SimpleContainer buttons, int seconds) {
        var clock = new ItemStack(Items.CLOCK);
        clock.set(DataComponents.CUSTOM_NAME, Component.literal("Wait time: " + seconds + "s"));
        buttons.setItem(13, clock);
    }

    public static void step(ServerLevel level, BlockPos pos, String id) {
        if (!PLATE.equals(id)) {
            return;
        }
        for (Direction face : Direction.Plane.HORIZONTAL) {
            BlockPos center = pos.relative(face);
            if (!isPanel(level, center)) {
                continue;
            }
            Direction side = face.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            List<BlockPos> row = new ArrayList<>();
            row.add(center);
            for (int offset = 1; offset <= 4; offset++) {
                BlockPos left = center.relative(side.getOpposite(), offset);
                BlockPos right = center.relative(side, offset);
                if (isPanel(level, left)) {
                    row.add(left);
                }
                if (!isPanel(level, right)) {
                    break;
                }
                row.add(right);
            }
            if (row.size() < 2) {
                continue;
            }
            List<BlockPos> panels = new ArrayList<>(row);
            for (int height = 1; height < row.size(); height++) {
                for (BlockPos base : row) {
                    BlockPos panel = base.above(height);
                    if (isPanel(level, panel)) {
                        panels.add(panel);
                    }
                }
            }
            if (panels.size() != row.size() * row.size()) {
                continue;
            }
            panels.forEach(panel -> level.setBlockAndUpdate(panel, Blocks.AIR.defaultBlockState()));
            var state = SlimefunStorage.get(level.getServer()).machineState(Electric.posKey(
                    level.dimension().identifier().toString(), pos));
            long wait = 20L * state.getIntOr("wait-time", 5);
            OPEN.computeIfAbsent(level, ignored -> new ArrayList<>()).add(new Door(panels, level.getGameTime() + wait));
        }
    }

    private static boolean isPanel(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(Blocks.IRON_BLOCK)
                && PANEL.equals(SlimefunBlocks.idAt(level, pos));
    }

    private static void closeDoors(ServerLevel level, java.util.function.Predicate<Door> shouldClose) {
        List<Door> doors = OPEN.get(level);
        if (doors == null) {
            return;
        }
        var storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        doors.removeIf(door -> {
            if (!shouldClose.test(door)) {
                return false;
            }
            for (BlockPos pos : door.panels()) {
                if (!PANEL.equals(SlimefunBlocks.idAt(level, pos))) {
                    continue;
                }
                if (level.getBlockState(pos).isAir()) {
                    level.setBlockAndUpdate(pos, Blocks.IRON_BLOCK.defaultBlockState());
                } else {
                    storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
                    storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                    Block.popResource(level, pos, SlimefunItems.stack(PANEL));
                }
            }
            return true;
        });
        if (doors.isEmpty()) {
            OPEN.remove(level);
        }
    }
}
