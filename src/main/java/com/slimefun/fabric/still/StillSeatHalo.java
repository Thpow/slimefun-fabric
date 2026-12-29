package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The rank-10 sky-seat halo (design: "seated levitation with a slow-rotating
 * halo behind the head; personal dawn"). The seated levitation and the
 * personal dawn packets already live in {@link StillSiddhi} and
 * {@link StillPresence}; this class is only the visible nimbus.
 *
 * <p>Four full-bright item displays carrying a vanilla nether star stand in
 * for the ring: a true glyph/disc model needs art the resource pack does not
 * have, so the closest honest arrangement is four radiant points on a circle
 * that slowly wheels behind the seated keeper's head (documented in the pack
 * description). Like the cloud-step ribbons they are repositioned every tick
 * rather than passenger-attached — players expose only the generic passenger
 * seat — so they track motion and heading at the twenty-hertz tick rate.
 *
 * <p>Every display overrides {@code shouldBeSaved()} to false and carries the
 * keeper's UUID tag. The ring exists only while the keeper is genuinely
 * sky-seated (rank 10+, sneaking, airborne, not flying), alive, non-spectator
 * and has the HALO visual switched on; standing, moving to the ground,
 * logout, death, dimension change, switch-off or rank loss all reap it
 * through the same per-tick pass, so it can never persist as world clutter.
 * The sky-seat power itself is never gated by the switch.
 */
public final class StillSeatHalo {

    private StillSeatHalo() {}

    static final String TAG = "sf_still_seat_halo";
    static final String OWNER_TAG = "sf_still_seat_halo_owner;";
    /** four points on the ring — enough to read as a circle, cheap to follow */
    private static final int POINTS = 4;
    /** one full revolution in ~7 seconds */
    private static final double SPIN = Math.PI * 2 / 140.0;
    private static final double RADIUS = 0.52;

    private static final Map<UUID, HaloRef> ACTIVE = new HashMap<>();
    private static boolean registered;

    private record HaloRef(String dim, List<UUID> uuids) {}

    /** Idempotent self-wiring for disconnect cleanup. Called from {@link #tick}
     *  — the display entities are never saved, so no chunk-load sweep is needed
     *  or safe to run inside the chunk-loading callback. */
    private static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                dropHalo(server, handler.getPlayer().getUUID()));
    }

    /** Per-tick pass driven from {@link StillPresence#pollSneakEdges}: spawn,
     *  wheel and reap every seat halo in lockstep with the presence pollers. */
    public static void tick(MinecraftServer server) {
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(server);
        Iterator<Map.Entry<UUID, HaloRef>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, HaloRef> entry = it.next();
            if (server.getPlayerList().getPlayer(entry.getKey()) == null) {
                discard(server, entry.getValue());
                it.remove();
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (!seated(player, storage) || !(player.level() instanceof ServerLevel level)) {
                dropHalo(server, id);
                continue;
            }
            String dim = level.dimension().identifier().toString();
            HaloRef ref = ACTIVE.get(id);
            List<Display.ItemDisplay> points = new ArrayList<>(POINTS);
            boolean whole = ref != null && dim.equals(ref.dim());
            if (whole) {
                for (UUID uuid : ref.uuids()) {
                    if (level.getEntity(uuid) instanceof Display.ItemDisplay found) {
                        points.add(found);
                    } else {
                        whole = false;
                        break;
                    }
                }
                whole = whole && points.size() == POINTS;
            }
            if (!whole) {
                if (ref != null) {
                    discard(server, ref);
                }
                points = spawn(level, player, id);
                ACTIVE.put(id, new HaloRef(dim, uuidsOf(points)));
            }
            for (int i = 0; i < points.size(); i++) {
                net.minecraft.world.phys.Vec3 pos = pointPos(player, i);
                points.get(i).snapTo(pos.x, pos.y, pos.z);
            }
            if (player.tickCount % 15 == 0 && !Boolean.getBoolean("slimefun.gametest")) {
                // one drifting mote per three-quarter second at the ring's heart
                net.minecraft.world.phys.Vec3 heart = ringCentre(player);
                level.sendParticles(ParticleTypes.END_ROD,
                        heart.x, heart.y, heart.z, 1, 0, 0, 0, 0.004);
            }
        }
    }

    /** The visual rides the same sky-seat condition the personal-sky layer and
     *  the levitation hold share: real rank 10+ (the Quiet Sun never lends the
     *  active powers), sneaking while airborne without flight. The HALO siddhi
     *  switch hides the nimbus only. */
    private static boolean seated(ServerPlayer player, SlimefunStorage storage) {
        // Keep the per-tick no-op path allocation-free and out of persistent
        // state: almost every player is either standing or not sneaking.
        return player.isShiftKeyDown()
                && !player.onGround()
                && !player.getAbilities().flying
                && player.isAlive()
                && !player.isSpectator()
                && StillPath.rank(storage, player.getUUID()) >= 10
                && StillVisuals.on(storage, player.getUUID(), StillVisuals.Visual.HALO);
    }

    /** The nimbus' heart: just behind the head, on the opposite side of the
     *  keeper's facing so it reads as a backdrop for anyone they face. */
    private static net.minecraft.world.phys.Vec3 ringCentre(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        return new net.minecraft.world.phys.Vec3(
                player.getX() - fx * 0.42,
                player.getY() + 1.56,
                player.getZ() - fz * 0.42);
    }

    /** Point {@code i} of the wheel: the ring stands upright in the plane
     *  spanned by the keeper's side axis and up, and slowly rotates around the
     *  facing axis — a nimbus, not a crown. */
    private static net.minecraft.world.phys.Vec3 pointPos(ServerPlayer player, int i) {
        double yaw = Math.toRadians(player.getYRot());
        double sideX = Math.cos(yaw);
        double sideZ = -Math.sin(yaw);
        double angle = (player.tickCount + (player.getUUID().hashCode() & 15)) * SPIN
                + i * Math.PI / 2;
        net.minecraft.world.phys.Vec3 heart = ringCentre(player);
        double side = Math.cos(angle) * RADIUS;
        double up = Math.sin(angle) * RADIUS;
        return new net.minecraft.world.phys.Vec3(
                heart.x + sideX * side, heart.y + up, heart.z + sideZ * side);
    }

    private static List<UUID> uuidsOf(List<Display.ItemDisplay> points) {
        List<UUID> out = new ArrayList<>(points.size());
        for (Display.ItemDisplay point : points) {
            out.add(point.getUUID());
        }
        return out;
    }

    private static List<Display.ItemDisplay> spawn(ServerLevel level, ServerPlayer player,
            UUID owner) {
        List<Display.ItemDisplay> points = new ArrayList<>(POINTS);
        for (int i = 0; i < POINTS; i++) {
            Display.ItemDisplay display = newDisplay(level);
            display.addTag(TAG);
            display.addTag(OWNER_TAG + owner);
            net.minecraft.world.phys.Vec3 pos = pointPos(player, i);
            display.snapTo(pos.x, pos.y, pos.z);
            level.addFreshEntity(display);
            points.add(display);
        }
        return points;
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newDisplay(ServerLevel level) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(Items.NETHER_STAR));
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.4f);
        display.setTransformation(new Transformation(new Vector3f(0, 0, 0),
                new Quaternionf(), new Vector3f(0.32f, 0.32f, 0.32f), new Quaternionf()));
        return display;
    }

    /** Switch-off teardown: remove this keeper's live nimbus immediately. The
     *  sky-seat and its personal sky are untouched. */
    static void clearForSwitch(ServerPlayer player) {
        dropHalo(player.level().getServer(), player.getUUID());
    }

    private static void dropHalo(MinecraftServer server, UUID player) {
        HaloRef ref = ACTIVE.remove(player);
        if (ref != null) {
            discard(server, ref);
        }
    }

    private static void discard(MinecraftServer server, HaloRef ref) {
        ServerLevel level = levelFor(server, ref.dim());
        if (level == null) {
            return;
        }
        for (UUID uuid : ref.uuids()) {
            if (level.getEntity(uuid) != null) {
                level.getEntity(uuid).discard();
            }
        }
    }

    private static ServerLevel levelFor(MinecraftServer server, String dim) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }

    /** Live halo points owned by one keeper; test-visible. */
    static List<Display.ItemDisplay> pointsForTest(ServerLevel level, UUID player) {
        return level.getEntitiesOfClass(Display.ItemDisplay.class,
                new AABB(-3.0E7, -3.0E7, -3.0E7, 3.0E7, 3.0E7, 3.0E7),
                entity -> entity.entityTags().contains(TAG)
                        && entity.entityTags().contains(OWNER_TAG + player));
    }

    /** Live halo point count for one keeper; test-visible. */
    static int haloCount(ServerLevel level, UUID player) {
        return pointsForTest(level, player).size();
    }
}
