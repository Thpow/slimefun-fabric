package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;

/**
 * Source-verified Galactifun {@code StargateController}: a 15-block ring in the
 * vertical Y/Z plane, 23 End Gateway portal cells, a 9-slot controller menu,
 * persistent hexadecimal addresses and chat-entered destinations.
 *
 * <p>Fabric deviation: Paper's {@code PlayerTeleportEndGatewayEvent} does not
 * exist. Vanilla first performs the gateway's same-dimension self-teleport;
 * the server-tick hook inspects the public {@code PortalProcessor} entry position
 * and immediately reroutes or restores the player before the next tick. Locked
 * state is stored persistently per component, as upstream does with BlockStorage.
 * The controller is locked as well as the ring/portal cells: upstream's own
 * controller break handler checks that key, although upstream only writes it to
 * the other components.</p>
 */
public final class GalactifunStargate {
    private static final int[] BACKGROUND = {1, 2, 6, 7, 8};
    private static final int ADDRESS_SLOT = 3;
    private static final int DESTINATION_SLOT = 4;
    private static final int DEACTIVATE_SLOT = 5;

    private static final int[][] RING = {
            {0, 1}, {0, -1}, {1, -2}, {1, 2}, {5, -2}, {5, 2},
            {2, 3}, {3, 3}, {4, 3}, {2, -3}, {3, -3}, {4, -3}, {6, -1}, {6, 0}, {6, 1}};
    private static final int[][] PORTAL = portalPositions();

    private record Gate(ServerLevel level, BlockPos pos) {}

    private GalactifunStargate() {}

    /** Integrator hook: registers right-click use, portal rerouting and active-gate break protection. */
    public static void register() {
        UseBlockCallback.EVENT.register(GalactifunStargate::use);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !locked(level, pos));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                reroutePortal(player);
            }
        });
    }

    private static InteractionResult use(net.minecraft.world.entity.player.Player player, Level level,
            InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)
                || !"GF_STARGATE_CONTROLLER".equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))) {
            return InteractionResult.PASS;
        }
        BlockPos controller = hit.getBlockPos().immutable();
        if (!assembled(level, controller)) {
            sp.sendSystemMessage(Component.literal("The Stargate is not assembled!"));
            return InteractionResult.FAIL;
        }
        if (!active(level, controller)) {
            activate((ServerLevel) level, controller);
            sp.sendSystemMessage(Component.literal("Stargate activated!"));
        } else {
            openMenu(sp, (ServerLevel) level, controller);
        }
        return InteractionResult.FAIL;
    }

    /** Upstream {@code isPartOfStargate}: every one of the 15 relative positions is a ring item. */
    public static boolean assembled(Level level, BlockPos controller) {
        for (int[] offset : RING) {
            if (!"GF_STARGATE_RING".equals(SlimefunBlocks.idAt(level, at(controller, offset)))) {
                return false;
            }
        }
        return true;
    }

    /** Upstream {@code getPortalBlocks().isPresent()}: all 23 cells must be End Gateways. */
    public static boolean active(Level level, BlockPos controller) {
        for (int[] offset : PORTAL) {
            if (!level.getBlockState(at(controller, offset)).is(Blocks.END_GATEWAY)) {
                return false;
            }
        }
        return true;
    }

    public static void activate(ServerLevel level, BlockPos controller) {
        if (!assembled(level, controller) || active(level, controller)) {
            return;
        }
        for (int[] offset : PORTAL) {
            BlockPos portal = at(controller, offset);
            level.setBlockAndUpdate(portal, Blocks.END_GATEWAY.defaultBlockState());
            if (level.getBlockEntity(portal) instanceof TheEndGatewayBlockEntity gateway) {
                // Bukkit EndGateway#setExitLocation does not make the target exact.
                gateway.setExitPosition(controller, false);
                gateway.setChanged();
            }
        }
        address(level, controller);
        lock(level, controller, true);
        String destination = state(level, controller).getStringOr("destination", "");
        if (!destination.isEmpty()) {
            setDestination(level, controller, destination, null);
        }
    }

    public static void deactivate(ServerLevel level, BlockPos controller) {
        for (int[] offset : PORTAL) {
            BlockPos pos = at(controller, offset);
            if (level.getBlockState(pos).is(Blocks.END_GATEWAY)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        lock(level, controller, false);
    }

    /**
     * Upstream destination entry: the address is resolved by scanning every
     * stored Stargate controller; the destination does not have to be lit when
     * it is selected, but the source gate does. Returns whether it was stored.
     */
    public static boolean setDestination(ServerLevel level, BlockPos controller, String destinationAddress) {
        return setDestination(level, controller, destinationAddress, null);
    }

    private static boolean setDestination(ServerLevel level, BlockPos controller, String destinationAddress,
            ServerPlayer feedback) {
        Gate destination = findGate(level.getServer(), destinationAddress);
        if (destination == null) {
            send(feedback, "No destination found!");
            return false;
        }
        if (!active(level, controller)) {
            send(feedback, "The Stargate is not lit for some reason...");
            return false;
        }
        CompoundTag state = state(level, controller);
        state.putString("destination", destinationAddress);
        state.putString("dest_dim", destination.level().dimension().identifier().toString());
        state.putIntArray("dest_pos", new int[]{destination.pos().getX(), destination.pos().getY(), destination.pos().getZ()});
        SlimefunStorage.get(level.getServer()).touchMachines();
        send(feedback, "Set Stargate destination to " + destination.pos().getX() + " "
                + destination.pos().getY() + " " + destination.pos().getZ() + " in "
                + destination.level().dimension().identifier());
        return true;
    }

    /** Persistent upstream address: hex hash of world/x/y/z, generated lazily. */
    public static String address(ServerLevel level, BlockPos controller) {
        CompoundTag state = state(level, controller);
        String address = state.getStringOr("gfsgAddress", "");
        if (address
