package com.slimefun.fabric.gps;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * GPS control panel / teleporter / elevator GUIs (GPSNetwork +
 * TeleportationManager + ElevatorPlate port). Waypoints shown in the
 * teleporter belong to the matrix's owner.
 */
public final class GpsMenu extends AbstractContainerMenu {

    private final SimpleContainer view;
    private final Player player;
    private final SlimefunStorage storage;
    private final Mode mode;
    private final UUID waypointOwner;
    private final BlockPos elevatorPos;
    private Page page;

    private enum Mode {PANEL, TELEPORTER, ELEVATOR}
    private enum Page {PANEL, TRANSMITTERS, WAYPOINTS, FLOORS}

    private List<BlockPos> floors = new ArrayList<>();

    private GpsMenu(int syncId, Inventory inv, Player player, Mode mode,
            UUID waypointOwner, BlockPos elevatorPos) {
        super(MenuType.GENERIC_9x6, syncId);
        this.player = player;
        this.mode = mode;
        this.waypointOwner = waypointOwner;
        this.elevatorPos = elevatorPos;
        this.storage = SlimefunStorage.get(player.level().getServer());
        this.page = switch (mode) {
            case PANEL -> Page.PANEL;
            case TELEPORTER -> Page.WAYPOINTS;
            case ELEVATOR -> Page.FLOORS;
        };
        this.view = new SimpleContainer(54);
        rebuild();
        for (int i = 0; i < 54; i++) {
            addSlot(new DecoSlot(view, i, 0, 0));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 0, 0));
        }
    }

    private static ItemStack named(ItemStack s, String name, String... lore) {
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore.length > 0) {
            java.util.List<Component> lines = new java.util.ArrayList<>();
            for (String l : lore) {
                lines.add(Component.literal(l));
            }
            s.set(net.minecraft.core.component.DataComponents.LORE,
                    new net.minecraft.world.item.component.ItemLore(lines));
        }
        return s;
    }

    private void rebuild() {
        for (int i = 0; i < 54; i++) {
            view.setItem(i, new ItemStack(Items.STAINED_GLASS_PANE.gray()));
        }
        var myTransmitters = Gps.transmitters(storage, waypointOwner);
        int complexity = Gps.complexity(storage, waypointOwner);
        var wps = storage.waypoints(waypointOwner);

        switch (page) {
            case PANEL -> {
                view.setItem(2, named(SlimefunItems.stack("GPS_TRANSMITTER"),
                        "Transmitters", "", myTransmitters.size() + " satellites online"));
                view.setItem(4, named(SlimefunItems.stack("GPS_CONTROL_PANEL"),
                        "Network Info", "",
                        "Status: " + (complexity > 0 ? "ONLINE" : "OFFLINE"),
                        "Complexity: " + complexity));
                view.setItem(6, named(new ItemStack(Items.FILLED_MAP),
                        "Waypoints", "", "> Click to open"));
            }
            case TRANSMITTERS -> {
                view.setItem(4, named(new ItemStack(Items.ARROW), "< Back"));
                int slot = 9;
                for (var t : myTransmitters) {
                    if (slot >= 45) break;
                    view.setItem(slot++, named(SlimefunItems.stack("GPS_TRANSMITTER"),
                            "GPS Transmitter (Tier " + t.tier() + ")",
                            t.dim(),
                            "x" + t.pos().getX() + " y" + t.pos().getY() + " z" + t.pos().getZ()));
                }
            }
            case WAYPOINTS -> {
                if (mode != Mode.TELEPORTER) {
                    view.setItem(4, named(new ItemStack(Items.ARROW), "< Back"));
                }
                int slot = 9;
                for (int i = 0; i < wps.size() && slot < 45; i++, slot++) {
                    CompoundTag wp = wps.getCompoundOrEmpty(i);
                    view.setItem(slot, named(new ItemStack(Items.FILLED_MAP),
                            wp.getStringOr("name", "waypoint"),
                            wp.getStringOr("dim", ""),
                            String.format("%.0f %.0f %.0f",
                                    wp.getDoubleOr("x", 0), wp.getDoubleOr("y", 0), wp.getDoubleOr("z", 0)),
                            mode == Mode.TELEPORTER ? "> Click to teleport" : "> Click to delete"));
                }
            }
            case FLOORS -> {
                floors = new ArrayList<>();
                int slot = 9;
                for (var e : storage.blockMap().entrySet()) {
                    if (!"ELEVATOR_PLATE".equals(e.getValue())) {
                        continue;
                    }
                    String[] p = e.getKey().split(";");
                    BlockPos bp = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                            Integer.parseInt(p[3]));
                    if (bp.getX() != elevatorPos.getX() || bp.getZ() != elevatorPos.getZ()
                            || !p[0].equals(player.level().dimension().identifier().toString())) {
                        continue;
                    }
                    floors.add(bp);
                }
                floors.sort(java.util.Comparator.comparingInt(BlockPos::getY));
                for (BlockPos bp : floors) {
                    if (slot >= 45) break;
                    boolean current = bp.equals(elevatorPos);
                    String dim = player.level().dimension().identifier().toString();
                    String floorName = storage.machineState(dim + ";" + bp.getX() + ";"
                            + bp.getY() + ";" + bp.getZ()).getStringOr("floor", "");
                    view.setItem(slot++, named(new ItemStack(
                            current ? Items.CARPET.lime() : Items.CARPET.white()),
                            floorName.isEmpty() ? "Floor y=" + bp.getY() : floorName,
                            current ? "You are here" : "> Click to go"));
                }
            }
        }
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        if (slotId < 0 || slotId >= 54) {
            super.clicked(slotId, button, type, player);
            return;
        }
        switch (page) {
            case PANEL -> {
                if (slotId == 2) {
                    page = Page.TRANSMITTERS;
                } else if (slotId == 6) {
                    page = Page.WAYPOINTS;
                }
                rebuild();
                broadcastChanges();
            }
            case TRANSMITTERS -> {
                if (slotId == 4) {
                    page = Page.PANEL;
                    rebuild();
                    broadcastChanges();
                }
            }
            case WAYPOINTS -> {
                if (slotId == 4 && mode != Mode.TELEPORTER) {
                    page = Page.PANEL;
                    rebuild();
                    broadcastChanges();
                    return;
                }
                int idx = slotId - 9;
                if (idx >= 0 && idx < storage.waypoints(waypointOwner).size()) {
                    if (mode == Mode.TELEPORTER && player instanceof ServerPlayer sp) {
                        String msg = Gps.beginTeleport(sp, waypointOwner, idx,
                                sp.level().getServer().getTickCount());
                        sp.sendSystemMessage(Component.literal(msg));
                        if (elevatorPos != null) {
                            com.slimefun.fabric.gps.Gps.suppressElevator(sp, elevatorPos);
                        }
                        sp.closeContainer();
                    } else {
                        storage.removeWaypoint(waypointOwner, idx);
                        rebuild();
                        broadcastChanges();
                    }
                }
            }
            case FLOORS -> {
                int idx = slotId - 9;
                if (idx >= 0 && idx < floors.size() && player instanceof ServerPlayer sp) {
                    BlockPos bp = floors.get(idx);
                    sp.teleportTo(sp.level(), bp.getX() + 0.5, bp.getY() + 1.0, bp.getZ() + 0.5,
                            java.util.Set.of(), sp.getYRot(), sp.getXRot(), true);
                    // upstream ElevatorPlate.users: landing on the destination plate
                    // must not reopen the menu until the player steps off
                    com.slimefun.fabric.gps.Gps.suppressElevator(sp, bp);
                    sp.closeContainer();
                }
            }
        }
        // Display-grid clicks that hit no action: resync so the client's
        // predicted pickup doesn't leave a ghost item on the cursor.
        this.sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        // teleporter/elevator menus anchor to their plate; the panel is handheld.
        if (elevatorPos == null) {
            return true;
        }
        return player.distanceToSqr(elevatorPos.getX() + 0.5, elevatorPos.getY() + 0.5,
                elevatorPos.getZ() + 0.5) <= 64.0;
    }

    private static final class DecoSlot extends Slot {
        DecoSlot(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    public static void openPanel(Player player) {
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new GpsMenu(syncId, inv, p, Mode.PANEL, p.getUUID(), null),
                com.slimefun.fabric.ComputerGui.windowTitle("GPS Control Panel", "energy")));
    }

    /** Teleporter GUI listing {@code waypointOwner}'s waypoints. */
    public static void openTeleporter(Player player, UUID waypointOwner, net.minecraft.core.BlockPos platePos) {
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new GpsMenu(syncId, inv, p, Mode.TELEPORTER, waypointOwner, platePos),
                com.slimefun.fabric.ComputerGui.windowTitle("GPS Teleporter", "energy")));
    }

    public static void openElevator(Player player, BlockPos platePos) {
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new GpsMenu(syncId, inv, p, Mode.ELEVATOR, p.getUUID(), platePos),
                Component.literal("Elevator")));
    }
}
