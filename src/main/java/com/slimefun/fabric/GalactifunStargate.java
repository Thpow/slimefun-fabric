package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.util.ProblemReporter;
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
import net.minecraft.world.level.storage.TagValueInput;

/**
 * Source-verified Galactifun {@code StargateController}: a 15-block ring in the
 * vertical Y/Z plane, 23 End Gateway portal cells, a 9-slot controller menu,
 * persistent hexadecimal addresses and chat-entered destinations.
 *
 * <p>Fabric deviation: Paper's {@code PlayerTeleportEndGatewayEvent} does not
 * exist. Entities process portal travel at the start of their own tick, one tick
 * after collision creates the public {@code PortalProcessor}; a start-of-server-tick
 * hook can therefore inspect that entry position and cancel the pending vanilla
 * self-teleport before entity ticking begins. Locked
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
    /** Upstream sets every gateway age to 201 so activation does not play the spawn beam. */
    private static final long GATEWAY_TICKS = 201;

    private record Gate(ServerLevel level, BlockPos pos) {}

    private GalactifunStargate() {}

    /** Integrator hook: registers right-click use, portal rerouting and active-gate break protection. */
    public static void register() {
        UseBlockCallback.EVENT.register(GalactifunStargate::use);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !locked(level, pos));
        ServerTickEvents.START_SERVER_TICK.register(server -> {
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
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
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
                CompoundTag age = new CompoundTag();
                age.putLong("Age", GATEWAY_TICKS);
                gateway.loadCustomOnly(TagValueInput.create(
                        ProblemReporter.DISCARDING, level.registryAccess(), age));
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
        if (address.isEmpty()) {
            address = Integer.toHexString((level.dimension().identifier() + "-" + controller.getX() + "-"
                    + controller.getY() + "-" + controller.getZ()).hashCode());
            state.putString("gfsgAddress", address);
            SlimefunStorage.get(level.getServer()).touchMachines();
        }
        return address;
    }

    /** Upstream break protection: a component marked locked cannot be broken while its gate is active. */
    public static boolean locked(Level level, BlockPos pos) {
        return state(level, pos).getBooleanOr("locked", false);
    }

    /** The block players step into at the destination (upstream: controller east face). */
    public static BlockPos destinationExit(BlockPos destinationController) {
        return destinationController.east();
    }

    /**
     * Fabric replacement for upstream {@code onUsePortal}. Returns true when the
     * player used a stargate portal with a configured destination. Package-private
     * so the GameTest harness can exercise the logic without a real portal tick.
     */
    static boolean reroutePortal(ServerPlayer player) {
        var process = player.portalProcess;
        if (process == null || !(player.level() instanceof ServerLevel sourceLevel)) {
            return false;
        }
        BlockPos portal = process.getEntryPosition();
        if (portal == null || !sourceLevel.getBlockState(portal).is(Blocks.END_GATEWAY)) {
            return false;
        }
        BlockPos source = controllerForPortal(sourceLevel, portal);
        if (source == null) {
            return false;
        }
        CompoundTag state = state(sourceLevel, source);
        if (state.getStringOr("destination", "").isEmpty()) {
            return false;
        }

        player.portalProcess = null;
        Gate destination = storedDestination(sourceLevel, state);
        if (destination == null) {
            restorePlayerToPortal(player, sourceLevel, portal);
            return true;
        }

        boolean controllerPresent = "GF_STARGATE_CONTROLLER".equals(
                SlimefunBlocks.idAt(destination.level(), destination.pos()));
        if (controllerPresent && !active(destination.level(), destination.pos())) {
            send(player, "The destination Stargate is not activated");
            restorePlayerToPortal(player, sourceLevel, portal);
            return true;
        }

        BlockPos exit = destinationExit(destination.pos());
        if (destination.level().getBlockState(exit).isAir()) {
            if (destination.level() == player.level()) {
                player.teleportTo(exit.getX(), exit.getY(), exit.getZ());
            } else {
                player.teleportTo(destination.level(), exit.getX(), exit.getY(), exit.getZ(),
                        java.util.Set.of(), player.getYRot(), player.getXRot(), true);
            }
        } else {
            send(player, "The destination is blocked");
            restorePlayerToPortal(player, sourceLevel, portal);
        }
        return true;
    }

    private static void restorePlayerToPortal(ServerPlayer player, ServerLevel level, BlockPos portal) {
        player.teleportTo(portal.getX() + 0.5, portal.getY() + 0.5, portal.getZ() + 0.5);
    }

    private static BlockPos controllerForPortal(ServerLevel level, BlockPos portal) {
        for (int[] offset : PORTAL) {
            BlockPos controller = portal.offset(0, -offset[0], -offset[1]);
            if ("GF_STARGATE_CONTROLLER".equals(SlimefunBlocks.idAt(level, controller))
                    && assembled(level, controller) && active(level, controller)) {
                return controller.immutable();
            }
        }
        return null;
    }

    private static Gate storedDestination(ServerLevel sourceLevel, CompoundTag state) {
        String dimension = state.getStringOr("dest_dim", "");
        var pos = state.getIntArray("dest_pos");
        if (dimension.isEmpty() || pos.isEmpty() || pos.get().length != 3) {
            return null;
        }
        try {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(dimension));
            ServerLevel level = sourceLevel.getServer().getLevel(key);
            if (level == null) {
                return null;
            }
            int[] xyz = pos.get();
            return new Gate(level, new BlockPos(xyz[0], xyz[1], xyz[2]));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void openMenu(ServerPlayer player, ServerLevel level, BlockPos controller) {
        String address = address(level, controller);
        String destination = state(level, controller).getStringOr("destination", "");
        net.minecraft.world.SimpleContainer items = new net.minecraft.world.SimpleContainer(9);
        for (int slot : BACKGROUND) {
            items.setItem(slot, named(new ItemStack(Items.STAINED_GLASS_PANE.black()), " "));
        }
        items.setItem(ADDRESS_SLOT, named(new ItemStack(Items.BOOK), "Address: " + address,
                "Click to send the address to chat"));
        items.setItem(DESTINATION_SLOT, named(new ItemStack(Items.RAIL), "Click to Set Destination",
                "Current Destination: " + destination));
        items.setItem(DEACTIVATE_SLOT, named(new ItemStack(Items.BARRIER), "Click to Deactivate the Stargate"));

        player.openMenu(new SimpleMenuProvider((containerId, inventory, p) -> new ChestMenu(
                net.minecraft.world.inventory.MenuType.GENERIC_9x1, containerId, inventory, items, 1) {
            @Override
            public void clicked(int slotId, int button, ContainerInput type, net.minecraft.world.entity.player.Player clicker) {
                if (slotId >= 0 && slotId < 9 && clicker instanceof ServerPlayer sp) {
                    if (slotId == ADDRESS_SLOT) {
                        sp.sendSystemMessage(Component.literal("Address (click to copy): " + address)
                                .withStyle(style -> style.withClickEvent(new ClickEvent.CopyToClipboard(address))));
                    } else if (slotId == DESTINATION_SLOT) {
                        sp.sendSystemMessage(Component.literal("Type in the destination address"));
                        ChatInput.await(sp, text -> setDestination(level, controller, text, sp));
                    } else if (slotId == DEACTIVATE_SLOT) {
                        deactivate(level, controller);
                    }
                    sp.closeContainer();
                    return;
                }
                super.clicked(slotId, button, type, clicker);
            }
        }, com.slimefun.fabric.ComputerGui.windowTitle("Stargate Controller", "energy", 1)));
    }

    private static ItemStack named(ItemStack stack, String name, String... lore) {
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Component.literal(line));
            }
            stack.set(net.minecraft.core.component.DataComponents.LORE,
                    new net.minecraft.world.item.component.ItemLore(lines));
        }
        return stack;
    }

    private static void lock(ServerLevel level, BlockPos controller, boolean locked) {
        state(level, controller).putBoolean("locked", locked);
        for (int[] offset : RING) {
            state(level, at(controller, offset)).putBoolean("locked", locked);
        }
        for (int[] offset : PORTAL) {
            state(level, at(controller, offset)).putBoolean("locked", locked);
        }
        SlimefunStorage.get(level.getServer()).touchMachines();
    }

    private static Gate findGate(net.minecraft.server.MinecraftServer server, String address) {
        for (Gate gate : allGates(server)) {
            if (address.equals(address(gate.level(), gate.pos()))) {
                return gate;
            }
        }
        return null;
    }

    private static List<Gate> allGates(net.minecraft.server.MinecraftServer server) {
        List<Gate> gates = new ArrayList<>();
        for (String key : SlimefunStorage.get(server).keysWithId("GF_STARGATE_CONTROLLER")) {
            Gate gate = parseGate(server, key);
            if (gate != null) {
                gates.add(gate);
            }
        }
        return gates;
    }

    private static Gate parseGate(net.minecraft.server.MinecraftServer server, String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0]));
            ServerLevel level = server.getLevel(dimension);
            if (level == null) {
                return null;
            }
            return new Gate(level, new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void send(ServerPlayer player, String message) {
        if (player != null) {
            player.sendSystemMessage(Component.literal(message));
        }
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
        for (int z = -1; z <= 1; z++) {
            positions[n++] = new int[]{1, z};
        }
        for (int y = 2; y <= 4; y++) {
            for (int z = -2; z <= 2; z++) {
                positions[n++] = new int[]{y, z};
            }
        }
        for (int z = -1; z <= 1; z++) {
            positions[n++] = new int[]{5, z};
        }
        return positions;
    }
}
