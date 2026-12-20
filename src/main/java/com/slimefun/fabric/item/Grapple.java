package com.slimefun.fabric.item;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * SF4 GrapplingHookListener/GrapplingHookEntity: a fired arrow pulls its
 * shooter to the landing point with a ballistic velocity and grants one hit of
 * fall-damage immunity. Hooks despawn after {@code despawn-seconds} (60).
 */
public final class Grapple {

    public static final String TAG = "slimefun:grappling";

    private record Hook(long firedAt) {}

    private static final Map<UUID, UUID> ARROW_TO_PLAYER = new ConcurrentHashMap<>();
    private static final Map<UUID, Hook> HOOKS = new ConcurrentHashMap<>();
    private static final Set<UUID> INVULNERABLE = ConcurrentHashMap.newKeySet();

    private static final long DESPAWN_TICKS = 60 * 20;

    private Grapple() {}

    public static boolean isGrappling(UUID player) {
        return ARROW_TO_PLAYER.containsValue(player);
    }

    public static void track(UUID arrow, UUID player, long gameTime) {
        ARROW_TO_PLAYER.put(arrow, player);
        HOOKS.put(player, new Hook(gameTime));
    }

    /** Called every server tick; resolves landed/expired grappling arrows. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (ARROW_TO_PLAYER.isEmpty()) {
            return;
        }
        for (var entry : ARROW_TO_PLAYER.entrySet()) {
            UUID arrowId = entry.getKey();
            UUID playerId = entry.getValue();
            Hook hook = HOOKS.get(playerId);
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null || hook == null) {
                ARROW_TO_PLAYER.remove(arrowId);
                HOOKS.remove(playerId);
                INVULNERABLE.remove(playerId);
                continue;
            }
            Entity arrow = findArrow(server, arrowId);
            long age = player.level().getGameTime() - hook.firedAt();
            if (arrow == null) {
                HOOKS.remove(playerId);
                ARROW_TO_PLAYER.remove(arrowId);
                continue;
            }
            // Arrow landed (in ground / in an entity) or timed out.
            boolean landed = arrow instanceof net.minecraft.world.entity.projectile.arrow
                    .AbstractArrow a
                    && (((com.slimefun.fabric.mixin.AbstractArrowAccessor) a).slimefun$isInGround()
                            || !a.isAlive());
            if (landed || age > DESPAWN_TICKS) {
                if (landed) {
                    pullPlayer(player, arrow.position());
                    INVULNERABLE.add(playerId);
                }
                arrow.discard();
                HOOKS.remove(playerId);
                ARROW_TO_PLAYER.remove(arrowId);
            }
        }
    }

    /** The player releases fall-damage immunity on their next landing. */
    public static boolean consumeFallImmunity(UUID player) {
        return INVULNERABLE.remove(player);
    }

    private static Entity findArrow(net.minecraft.server.MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    /** SF4 GrapplingHookListener.handleGrapplingHook velocity math. */
    private static void pullPlayer(ServerPlayer player, Vec3 target) {
        Vec3 velocity = new Vec3(0.0, 0.2, 0.0);
        Vec3 loc = player.position();
        if (loc.distanceTo(target) < 3.0) {
            if (target.y <= loc.y) {
                velocity = target.subtract(loc);
            }
        } else {
            // Nudge the player up 0.5 before computing the ballistic arc.
            double x = loc.x, y = loc.y + 0.5, z = loc.z;
            player.teleportTo(x, y, z);
            double g = -0.08;
            double d = target.distanceTo(new Vec3(x, y, z));
            double t = d;
            double vX = (1.0 + 0.08 * t) * (target.x - x) / t;
            double vY = (1.0 + 0.04 * t) * (target.y - y) / t - 0.5D * g * t;
            double vZ = (1.0 + 0.08 * t) * (target.z - z) / t;
            velocity = new Vec3(vX, vY, vZ);
        }
        player.setDeltaMovement(velocity);
        player.connection.send(new net.minecraft.network.protocol.game
                .ClientboundSetEntityMotionPacket(player));
    }
}
