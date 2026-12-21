package com.slimefun.fabric;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Source-verified StargateController ring, portal, and address behavior. */
public final class GalactifunStargate {
    private static final int[][] RING = {
            {0, 1}, {0, -1}, {1, -2}, {1, 2}, {5, -2}, {5, 2},
            {2, 3}, {3, 3}, {4, 3}, {2, -3}, {3, -3}, {4, -3}, {6, -1}, {6, 0}, {6, 1}};
    private static final int[][] PORTAL = portalPositions();
    private static final Map<String, Gate> GATES = new HashMap<>();

    private record Gate(ServerLevel level, BlockPos pos) {}

    private GalactifunStargate() {}

    public static void register() {
        UseBlockCallback.EVENT.register(GalactifunStargate::use);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !locked(level, pos));
    }

    private static InteractionResult use(net.minecraft.world.entity.player.Player player, Level level,
            InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)
                || !"GF_STARGATE_CONTROLLER".equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))) return InteractionResult.PASS;
        BlockPos controller = hit.getBlockPos();
        if (!assembled(level, controller)) {
            sp.sendSystemMessage(Component.literal("The Stargate is not assembled!"));
            return InteractionResult.FAIL;
        }
        if (!active(level, controller)) {
            activate((ServerLevel) level, controller);
            sp.sendSystemMessage(Component.literal("Stargate activated!"));
        } else if (sp.isShiftKeyDown()) {
            deactivate((ServerLevel) level, controller);
            sp.sendSystemMessage(Component.literal("Stargate deactivated!"));
        } else {
            sp.sendSystemMessage(Component.literal("Address: " + address((ServerLevel) level, controller)
                    + ". Sneak-right-click to deactivate."));
        }
        return InteractionResult.FAIL;
    }

    public static boolean assembled(Level level, BlockPos controller) {
        for (int[] offset : RING) {
            if (!"GF_STARGATE_RING".equals(SlimefunBlocks.idAt(level, at(controller, offset)))) return false;
        }
        return true;
    }

    public static boolean active(Level level, BlockPos controller) {
        for (int[] offset : PORTAL) {
            if (!level.getBlockState(at(controller, offset)).is(Blocks.END_GATEWAY)) return false;
        }
        return true;
    }

    public static void activate(ServerLevel level, BlockPos controller) {
        if (!assembled(level, controller) || active(level, controller)) return;
        for (int[] offset : PORTAL) level.setBlockAndUpdate(at(controller, offset), Blocks.END_GATEWAY.defaultBlockState());
        state(level, controller).putBoolean("stargate_locked", true);
        GATES.put(address(level, controller), new Gate(level, controller));
        SlimefunStorage.get(level.getServer()).touchMachines();
    }

    public static void deactivate(ServerLevel level, BlockPos controller) {
        for (int[] offset : PORTAL) {
            BlockPos pos = at(controller, offset);
            if (level.getBlockState(pos).is(Blocks.END_GATEWAY)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        CompoundTag state = state(level, controller);
        state.putBoolean("stargate_locked", false);
        GATES.remove(state.getStringOr("stargate_address", ""));
        SlimefunStorage.get(level.getServer()).touchMachines();
    }

    /** Sets a destination only while the source and destination gates are active. */
    public static boolean setDestination(ServerLevel level, BlockPos controller, String destinationAddress) {
        Gate destination = GATES.get(destinationAddress);
        if (!active(level, controller) || destination == null || !active(destination.level(), destination.pos())) return false;
        state(level, controller).putString("stargate_destination", destinationAddress);
        SlimefunStorage.get(level.getServer()).touchMachines();
        return true;
    }

    public static String address(ServerLevel level, BlockPos controller) {
        CompoundTag state = state(level, controller);
        String address = state.getStringOr("stargate_address", "");
        if (address.isEmpty()) {
            address = Integer.toHexString((level.dimension().identifier() + "-" + controller.getX() + "-"
                    + controller.getY() + "-" + controller.getZ()).hashCode());
            state.putString("stargate_address", address);
        }
        return address;
    }

    static boolean locked(Level level, BlockPos pos) {
        for (Gate gate : GATES.values()) {
            if (gate.level() != level || !state(level, gate.pos()).getBooleanOr("stargate_locked", false)) continue;
            if (gate.pos().equals(pos)) return true;
            for (int[] offset : RING) if (at(gate.pos(), offset).equals(pos)) return true;
            for (int[] offset : PORTAL) if (at(gate.pos(), offset).equals(pos)) return true;
        }
        return false;
    }

    private static CompoundTag state(Level level, BlockPos pos) {
        return GalactifunSpace.rocketState(level, pos);
    }

    private static BlockPos at(BlockPos controller, int[] offset) {
        return controller.offset(0, offset[0], offset[1]);
    }

    private static int[][] portalPositions() {
        int[][] positions = new int[23][2];
        int n = 0;
        for (int z = -1; z <= 1; z++) positions[n++] = new int[]{1, z};
        for (int y = 2; y <= 4; y++) for (int z = -2; z <= 2; z++) positions[n++] = new int[]{y, z};
        for (int z = -1; z <= 1; z++) positions[n++] = new int[]{5, z};
        return positions;
    }
}
