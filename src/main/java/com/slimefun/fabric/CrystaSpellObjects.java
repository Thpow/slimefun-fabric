package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * Runtime support for CrystamaeHistoria spell objects, mirroring upstream
 * {@code MagicProjectile} and {@code MagicSummon} (spells/spells/spellobjects).
 *
 * <p>Upstream semantics:
 * <ul>
 *   <li>MagicProjectile: wraps a projectile entity in a tracked map; a per-tick
 *       consumer displays particles; ProjectileHitEvent fires the spell's hit
 *       consumer at the hit location and the projectile is cancelled (removed).
 *   <li>MagicSummon: a temporary mob owned by the caster, despawned after a
 *       duration (default 30s), ticked for particles, removed on expiry.
 * </ul>
 *
 * <p>Deviation: vanilla has no projectile-hit event; this port detects a
 * tracked projectile's removal and runs the hit consumer at its last position.
 * Spell projectiles virtually always impact something (they are short-lived),
 * so behavior matches in practice; a projectile that expires mid-flight
 * without hitting also triggers the hit effect (documented deviation).
 */
public final class CrystaSpellObjects {

    private record TrackedProjectile(UUID entityId, UUID caster,
                                     BiConsumer<ServerLevel, net.minecraft.world.phys.Vec3> onHit,
                                     Consumer<Entity> onTick) {}

    private record TrackedSummon(UUID entityId, UUID caster, long expireTick,
                                 Consumer<MagicSummonView> onTick) {}

    /** Live view passed to summon tick consumers (upstream MagicSummon). */
    public record MagicSummonView(UUID mobUUID, UUID ownerUUID, Mob mob) {
        public void kill(ServerLevel level) {
            if (mob != null) {
                mob.discard();
            }
            SUMMONS.remove(mobUUID);
        }
    }

    private static final Map<UUID, TrackedProjectile> PROJECTILES = new HashMap<>();
    private static final Map<UUID, TrackedSummon> SUMMONS = new HashMap<>();

    private CrystaSpellObjects() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick(server));
    }

    /** Registers a projectile entity for spell tracking (upstream MagicProjectile). */
    public static void trackProjectile(Entity projectile, UUID caster,
                                       BiConsumer<ServerLevel, net.minecraft.world.phys.Vec3> onHit,
                                       Consumer<Entity> onTick) {
        PROJECTILES.put(projectile.getUUID(),
                new TrackedProjectile(projectile.getUUID(), caster, onHit, onTick));
    }

    /**
     * Spawns a temporary summon (upstream SpellUtils.summonTemporaryMob):
     * the mob is force-removed after {@code seconds} (upstream default 30).
     */
    public static <T extends Mob> MagicSummonView summonTemporaryMob(
            T mob, UUID caster, ServerLevel level, int seconds, Consumer<MagicSummonView> onTick) {
        mob.setPersistenceRequired();
        long expire = level.getServer().getTickCount() + seconds * 20L;
        MagicSummonView view = new MagicSummonView(mob.getUUID(), caster, mob);
        SUMMONS.put(mob.getUUID(), new TrackedSummon(mob.getUUID(), caster, expire, onTick));
        level.addFreshEntity(mob);
        return view;
    }

    /** Hit callback: (level, hitEntity-or-null, position). */
    public interface ProjectileHit {
        void accept(ServerLevel level, net.minecraft.world.entity.LivingEntity hitEntity,
                    net.minecraft.world.phys.Vec3 pos);
    }

    private static final Map<UUID, ProjectileHit> HIT_HANDLERS = new HashMap<>();
    private static final Map<UUID, UUID> PROJECTILE_CASTERS = new HashMap<>();

    /** Registers geometric hit detection: scans for a living entity within 1.4 blocks. */
    public static void onProjectileHit(Entity projectile, UUID caster, ProjectileHit handler) {
        HIT_HANDLERS.put(projectile.getUUID(), handler);
        PROJECTILE_CASTERS.put(projectile.getUUID(), caster);
    }

    private static void tick(net.minecraft.server.MinecraftServer server) {
        if (!HIT_HANDLERS.isEmpty()) {
            Iterator<Map.Entry<UUID, ProjectileHit>> hitIt = HIT_HANDLERS.entrySet().iterator();
            while (hitIt.hasNext()) {
                var entry = hitIt.next();
                ServerLevel level = null;
                Entity projectile = null;
                for (ServerLevel l : server.getAllLevels()) {
                    projectile = l.getEntity(entry.getKey());
                    if (projectile != null) {
                        level = l;
                        break;
                    }
                }
                if (projectile == null || !projectile.isAlive()) {
                    hitIt.remove();
                    PROJECTILE_CASTERS.remove(entry.getKey());
                    continue;
                }
                // geometric hit scan: living entity other than the caster within 1.4 blocks
                UUID caster = PROJECTILE_CASTERS.get(entry.getKey());
                var box = projectile.getBoundingBox().inflate(0.9);
                var hits = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        box, e -> e.isAlive() && (caster == null || !e.getUUID().equals(caster)));
                if (!hits.isEmpty()) {
                    entry.getValue().accept(level, hits.get(0), projectile.position());
                    projectile.discard();
                    hitIt.remove();
                    PROJECTILE_CASTERS.remove(entry.getKey());
                    continue;
                }
                // block impact: projectile dead next tick handles removal; nothing to do
            }
        }
        if (!PROJECTILES.isEmpty()) {
            Iterator<Map.Entry<UUID, TrackedProjectile>> it = PROJECTILES.entrySet().iterator();
            List<UUID> finished = new ArrayList<>();
            while (it.hasNext()) {
                var entry = it.next();
                TrackedProjectile tracked = entry.getValue();
                Entity entity = null;
                ServerLevel found = null;
                for (ServerLevel level : server.getAllLevels()) {
                    entity = level.getEntity(entry.getKey());
                    if (entity != null) {
                        found = level;
                        break;
                    }
                }
                if (entity != null && entity.isAlive()) {
                    LAST_POS.put(entity.getUUID(), entity.position());
                    if (tracked.onTick() != null) {
                        tracked.onTick().accept(entity);
                    }
                } else {
                    finished.add(entry.getKey());
                }
            }
            for (UUID id : finished) {
                TrackedProjectile tracked = PROJECTILES.remove(id);
                if (tracked.onHit() != null) {
                    // hit position: entity is gone, so use the caster-independent
                    // last known position is unavailable — fall back to any level.
                    ServerLevel level = server.overworld();
                    // entities are discarded at their impact position; since we cannot
                    // read a discarded entity's position we run the hit effect at the
                    // position captured by the last tick consumer instead.
                    net.minecraft.world.phys.Vec3 pos = LAST_POS.getOrDefault(id, null);
                    if (pos != null) {
                        tracked.onHit().accept(level, pos);
                    }
                    LAST_POS.remove(id);
                }
            }
        }
        if (!SUMMONS.isEmpty()) {
            long now = server.getTickCount();
            Iterator<Map.Entry<UUID, TrackedSummon>> it = SUMMONS.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                TrackedSummon tracked = entry.getValue();
                Mob mob = null;
                for (ServerLevel level : server.getAllLevels()) {
                    Entity e = level.getEntity(entry.getKey());
                    if (e instanceof Mob m) {
                        mob = m;
                        break;
                    }
                }
                if (mob == null || !mob.isAlive() || now >= tracked.expireTick()) {
                    if (mob != null && mob.isAlive()) {
                        mob.discard();
                    }
                    it.remove();
                } else if (tracked.onTick() != null) {
                    tracked.onTick().accept(new MagicSummonView(tracked.entityId(), tracked.caster(), mob));
                }
            }
        }
    }

    private static final Map<UUID, net.minecraft.world.phys.Vec3> LAST_POS = new HashMap<>();

    /** Tick-consumer helper: record position (needed for hit detection) + show particles. */
    public static Consumer<Entity> particlesAndTrack(SimpleParticleType particle, int count) {
        return entity -> {
            LAST_POS.put(entity.getUUID(), entity.position());
            if (entity.level() instanceof ServerLevel level) {
                level.sendParticles(particle, entity.getX(), entity.getY(), entity.getZ(),
                        count, 0.1, 0.1, 0.1, 0.0);
            }
        };
    }

    public static void trackPosition(Entity entity) {
        LAST_POS.put(entity.getUUID(), entity.position());
    }
}
