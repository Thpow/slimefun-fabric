package com.slimefun.fabric.gps;

import com.slimefun.fabric.ChatInput;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * GPS network (Slimefun4 GPSNetwork + TeleportationManager + TeleporterListener
 * port). Transmitter complexity per owner: tier multipliers on block Y —
 * T1=y, T2=4y+100, T3=16y+500, T4=64y+2100. Complexity controls teleport
 * TIME (not range): time = min(4*dist^2 / (50000+complexity^2), 40) in
 * 500ms units, complexity<100 => 50s.
 */
public final class Gps {

    private record PendingTeleport(ServerPlayer player, String srcDim, double sx, double sy,
            double sz, String destDim, double x, double y, double z, long executeAt,
            long nextProgressAt, int progress, int speed, String name) {}

    private static final List<PendingTeleport> PENDING_TELEPORTS = new ArrayList<>();
    private static final Map<String, Long> PLATE_COOLDOWN = new HashMap<>();
    // upstream ElevatorPlate.users: a player who just teleported onto a plate must
    // not retrigger it until they have stepped off — otherwise stepping off the
    // GUI-less destination reopens the floor menu every second.
    private static final Map<java.util.UUID, BlockPos> ELEVATOR_SUPPRESS = new java.util.concurrent.ConcurrentHashMap<>();

    private Gps() {}

    public static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String id = SlimefunItems.idOf(player.getItemInHand(hand));
            if (id == null) {
                return InteractionResult.PASS;
            }
            switch (id) {
                case "GPS_CONTROL_PANEL" -> {
                    GpsMenu.openPanel(player);
                    return InteractionResult.FAIL;
                }
                case "GPS_MARKER_TOOL" -> {
                    // SF4 GPSNetwork: type the waypoint name in chat
                    player.sendSystemMessage(Component.literal(
                            "Please state a name for your new Waypoint in chat."));
                    ChatInput.await((ServerPlayer) player,
                            msg -> addWaypoint(player, msg.isBlank() ? null : msg));
                    return InteractionResult.FAIL;
                }
                case "PORTABLE_GEO_SCANNER" -> {
                    GeoResources.scan(player, player.blockPosition());
                    return InteractionResult.FAIL;
                }
                case "PORTABLE_TELEPORTER" -> {
                    // PortableTeleporter: 50 J capacity, 10 J per use
                    ItemStack held = player.getItemInHand(hand);
                    if (com.slimefun.fabric.item.Gadgets.removeCharge(held, 10f)) {
                        GpsMenu.openTeleporter(player, player.getUUID(), null);
                    } else {
                        player.sendSystemMessage(Component.literal("Not enough charge (10 J needed)"));
                    }
                    return InteractionResult.FAIL;
                }
                default -> {
                    return InteractionResult.PASS;
                }
            }
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id == null) {
                return InteractionResult.PASS;
            }
            switch (id) {
                case "GPS_ACTIVATION_DEVICE_SHARED", "GPS_ACTIVATION_DEVICE_PERSONAL" -> {
                    GpsMenu.openPanel(player);
                    return InteractionResult.FAIL;
                }
                case "GPS_TELEPORTATION_MATRIX" -> {
                    // a bare FAIL here eats placement clicks: the activation
                    // devices are placeable pressure plates and the matrix is
                    // exactly where players click to place them. PASS anything
                    // placeable through; the hint message is for empty-hand use.
                    if (!player.getItemInHand(hand).isEmpty()) {
                        return InteractionResult.PASS;
                    }
                    player.sendSystemMessage(Component.literal(
                            "Place an activation plate on top and step on it to teleport."));
                    return InteractionResult.FAIL;
                }
                case "GPS_GEO_SCANNER" -> {
                    GeoResources.scan(player, hit.getBlockPos());
                    return InteractionResult.FAIL;
                }
                case "ELEVATOR_PLATE" -> {
                    // SF4 ElevatorPlate BlockUseHandler: owner right-clicks to
                    // rename the floor via chat input.
                    String dim2 = level.dimension().identifier().toString();
                    SlimefunStorage st2 = SlimefunStorage.get(level.getServer());
                    String plateOwner = st2.blockOwner(dim2, hit.getBlockPos().getX(),
                            hit.getBlockPos().getY(), hit.getBlockPos().getZ());
                    if (!player.getUUID().toString().equals(plateOwner)) {
                        return InteractionResult.PASS;
                    }
                    if (!(player instanceof ServerPlayer sp)) {
                        return InteractionResult.PASS;
                    }
                    BlockPos platePos = hit.getBlockPos();
                    sp.sendSystemMessage(Component.literal(
                            "Enter a name for this floor in chat:"));
                    ChatInput.await(sp, msg -> {
                        String key = dim2 + ";" + platePos.getX() + ";" + platePos.getY()
                                + ";" + platePos.getZ();
                        st2.machineState(key).putString("floor", msg);
                        sp.sendSystemMessage(Component.literal("Floor named: " + msg));
                    });
                    return InteractionResult.FAIL;
                }
                default -> {
                    return InteractionResult.PASS;
                }
            }
        });
        // DeathpointListener: an emergency transmitter in the inventory logs a death waypoint.
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(
                (entity, source) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return;
            }
            for (ItemStack s : player.getInventory().getNonEquipmentItems()) {
                if ("GPS_EMERGENCY_TRANSMITTER".equals(SlimefunItems.idOf(s))) {
                    addWaypoint(player, "Deathpoint @ " + player.blockPosition().toShortString());
                    break;
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!ELEVATOR_SUPPRESS.isEmpty() && server.getTickCount() % 4 == 0) {
                for (var en : new ArrayList<>(ELEVATOR_SUPPRESS.entrySet())) {
                    ServerPlayer sp = server.getPlayerList().getPlayer(en.getKey());
                    if (sp == null) {
                        ELEVATOR_SUPPRESS.remove(en.getKey());
                        continue;
                    }
                    BlockPos plate = en.getValue();
                    // still standing on/near the landing plate: stay suppressed
                    boolean onPlate = Math.abs(sp.getBlockX() - plate.getX()) <= 0
                            && Math.abs(sp.getBlockZ() - plate.getZ()) <= 0
                            && sp.getBlockY() - plate.getY() >= 0
                            && sp.getBlockY() - plate.getY() <= 2;
                    if (!onPlate) {
                        ELEVATOR_SUPPRESS.remove(en.getKey());
                    }
                }
            }
            if (PENDING_TELEPORTS.isEmpty()) {
                return;
            }
            long now = server.getTickCount();
            for (PendingTeleport pt : new ArrayList<>(PENDING_TELEPORTS)) {
                ServerPlayer p = pt.player();
                // SF4 TeleportationManager.isValid: same world, within 2 blocks of source.
                boolean valid = p.isAlive() && p.level().dimension().identifier().toString()
                        .equals(pt.srcDim())
                        && p.distanceToSqr(pt.sx(), pt.sy(), pt.sz()) < 2.0;
                if (!valid) {
                    p.sendSystemMessage(Component.literal("Teleportation cancelled."));
                    PENDING_TELEPORTS.remove(pt);
                    continue;
                }
                if (pt.executeAt() <= now) {
                    ServerLevel dest = p.level();
                    for (ServerLevel l : server.getAllLevels()) {
                        if (l.dimension().identifier().toString().equals(pt.destDim())) {
                            dest = l;
                            break;
                        }
                    }
                    p.teleportTo(dest, pt.x(), pt.y(), pt.z(), java.util.Set.of(),
                            p.getYRot(), p.getXRot(), true);
                    p.sendSystemMessage(Component.literal("Teleported to " + pt.name()));
                    PENDING_TELEPORTS.remove(pt);
                } else if (pt.nextProgressAt() <= now) {
                    // SF4: progress += speed every 500ms, speed = max(1, 100/time)
                    p.sendOverlayMessage(
                            Component.literal("Teleporting... " + pt.progress() + "%"));
                    PENDING_TELEPORTS.remove(pt);
                    PENDING_TELEPORTS.add(new PendingTeleport(p, pt.srcDim(), pt.sx(), pt.sy(),
                            pt.sz(), pt.destDim(), pt.x(), pt.y(), pt.z(), pt.executeAt(),
                            now + 10, pt.progress() + pt.speed(), pt.speed(), pt.name()));
                }
            }
        });
    }

    // ---------------- plates ----------------

    /** Suppresses elevator retriggering for a player who just teleported onto a
     *  plate until they step off it (upstream ElevatorPlate.users). */
    public static void suppressElevator(Player player, BlockPos landingPlate) {
        ELEVATOR_SUPPRESS.put(player.getUUID(), landingPlate);
    }

    /** Called from PressurePlateMixin when a player steps on a slimefun plate. */
    public static void onPlateStep(Player player, Level level, BlockPos platePos, String plateId) {
        if (ELEVATOR_SUPPRESS.containsKey(player.getUUID())) {
            return;
        }
        String cdKey = player.getUUID() + "@" + platePos.asLong();
        long now = level.getGameTime();
        Long last = PLATE_COOLDOWN.get(cdKey);
        if (last != null && now - last < 20) {
            return;
        }
        PLATE_COOLDOWN.put(cdKey, now);

        if (!Researches.isUnlocked(player, plateId)) {
            return; // SF4 canUse on the plate
        }
        if ("ELEVATOR_PLATE".equals(plateId)) {
            GpsMenu.openElevator(player, platePos);
            return;
        }
        if (!"GPS_ACTIVATION_DEVICE_SHARED".equals(plateId)
                && !"GPS_ACTIVATION_DEVICE_PERSONAL".equals(plateId)) {
            return;
        }
        // Personal plates are owner-only.
        String dim = level.dimension().identifier().toString();
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String plateOwner = st.blockOwner(dim, platePos.getX(), platePos.getY(), platePos.getZ());
        if ("GPS_ACTIVATION_DEVICE_PERSONAL".equals(plateId)
                && !player.getUUID().toString().equals(plateOwner)) {
            player.sendSystemMessage(Component.literal("This is a personal activation plate."));
            return;
        }
        BlockPos matrixPos = platePos.below();
        if (!"GPS_TELEPORTATION_MATRIX".equals(
                SlimefunBlocks.idAt(level, matrixPos)) || !hasPylons(level, matrixPos)) {
            return;
        }
        String matrixOwner = st.blockOwner(dim, matrixPos.getX(), matrixPos.getY(), matrixPos.getZ());
        UUID owner = matrixOwner.isEmpty() ? player.getUUID() : UUID.fromString(matrixOwner);
        GpsMenu.openTeleporter(player, owner, platePos);
    }

    /** All 8 horizontal neighbors of the matrix must be pylons. */
    private static boolean hasPylons(Level level, BlockPos matrix) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos p = matrix.offset(dx, 0, dz);
                if (!"GPS_TELEPORTER_PYLON".equals(SlimefunBlocks.idAt(level, p))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------- network ----------------

    record Transmitter(String dim, BlockPos pos, int tier) {}

    static List<Transmitter> transmitters(SlimefunStorage storage, UUID owner) {
        List<Transmitter> out = new ArrayList<>();
        for (Map.Entry<String, String> e : storage.blockMap().entrySet()) {
            int tier = switch (e.getValue()) {
                case "GPS_TRANSMITTER" -> 1;
                case "GPS_TRANSMITTER_2" -> 2;
                case "GPS_TRANSMITTER_3" -> 3;
                case "GPS_TRANSMITTER_4" -> 4;
                default -> 0;
            };
            if (tier == 0) {
                continue;
            }
            String[] p = e.getKey().split(";");
            String storedOwner = storage.blockOwner(p[0],
                    Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            // Only powered transmitters count toward complexity.
            if (!storage.machineState(e.getKey()).getBooleanOr("powered", false)) {
                continue;
            }
            if (owner.toString().equals(storedOwner)) {
                out.add(new Transmitter(p[0], new BlockPos(
                        Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])), tier));
            }
        }
        return out;
    }

    /** Sum of tier multiplier applied to each transmitter's Y (>=0). */
    public static int complexity(SlimefunStorage storage, UUID owner) {
        int level = 0;
        for (Transmitter t : transmitters(storage, owner)) {
            int y = Math.max(t.pos().getY(), 0);
            level += switch (t.tier()) {
                case 1 -> y;
                case 2 -> y * 4 + 100;
                case 3 -> y * 16 + 500;
                case 4 -> y * 64 + 2100;
                default -> 0;
            };
        }
        return level;
    }

    // ---------------- waypoints ----------------

    private static final int MAX_WAYPOINTS = 21; // options.max-gps-waypoints

    static void addWaypoint(Player player, String name) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        if (st.waypoints(player.getUUID()).size() >= MAX_WAYPOINTS) {
            // gps.waypoint.max
            player.sendSystemMessage(Component.literal(
                    "You have reached the maximum amount of Waypoints!"));
            return;
        }
        int n = st.waypoints(player.getUUID()).size() + 1;
        String wpName = name != null ? name : player.getName().getString() + "'s Waypoint #" + n;
        st.addWaypoint(player.getUUID(), wpName,
                player.level().dimension().identifier().toString(),
                player.getX(), player.getY(), player.getZ());
        player.sendSystemMessage(Component.literal("Waypoint added: " + wpName));
    }

    /** TeleportationManager.getTeleportationTime: units of 500ms. */
    static int teleportTime(int complexity, double distSq) {
        if (complexity < 100) {
            return 100;
        }
        long speed = 50_000L + (long) complexity * complexity;
        long unsafeTime = Math.min(4 * (long) Math.min(distSq, 100_000_000) / speed, 40);
        return Math.max(1, (int) unsafeTime);
    }

    /** Schedule a delayed teleport for a teleporter-GUI click. */
    static String beginTeleport(ServerPlayer player, UUID waypointOwner, int index, long gameTime) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        var wps = st.waypoints(waypointOwner);
        if (index < 0 || index >= wps.size()) {
            return "No such waypoint";
        }
        CompoundTag wp = wps.getCompoundOrEmpty(index);
        String dim = wp.getStringOr("dim", "minecraft:overworld");
        double x = wp.getDoubleOr("x", 0), y = wp.getDoubleOr("y", 0), z = wp.getDoubleOr("z", 0);
        // SF4 distanceSquared: same-world capped at 100M, cross-world fixed 150M.
        boolean sameDim = player.level().dimension().identifier().toString().equals(dim);
        double distSq = sameDim ? Math.min(player.distanceToSqr(x, y, z), 100_000_000)
                : 150_000_000;
        int time = teleportTime(complexity(st, waypointOwner), distSq);
        PENDING_TELEPORTS.add(new PendingTeleport(player,
                player.level().dimension().identifier().toString(),
                player.getX(), player.getY(), player.getZ(), dim, x, y, z,
                gameTime + time * 10L, gameTime + 10, 0,
                Math.max(1, 100 / time), wp.getStringOr("name", "?")));
        return "Teleporting in " + (time * 0.5) + "s — stand still!";
    }

}
