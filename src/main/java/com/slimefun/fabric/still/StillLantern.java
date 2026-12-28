package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunStorage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The rank-5 shoulder lantern: a small item_display carrying a vanilla light
 * item that orbits the keeper's shoulder while the rank-5 Lantern aura holds
 * (effective rank &ge; 5 and calm above 50 — the same condition as the calm
 * aggro aura in {@link StillSiddhi}). Cosmetic only: no block writes, no
 * collision, no hidden user-facing state, and the entity is repositioned
 * every tick from the same per-player server pass that drives the other
 * presence pollers, so its lifecycle can never drift from the aura's.
 *
 * <p>Sanctuary tier is read from the keeper's consecrated seat and selects a
 * fixed vanilla light item (see {@link #lanternItem}) plus a faint tinted
 * dust mote each second. True per-tier lantern colour needs art the resource
 * pack does not have; the closest vanilla light-source items stand in for it
 * — the mapping is documented in the pack description.
 *
 * <p>The entity is tagged with its keeper's UUID; a chunk-load sweep discards
 * any tagged lantern that is not in the live table, so a save/reload (which
 * clears the table) can never leave cosmetic entities permanently in the
 * world. Logout, death, dimension change, rank loss and calm loss all reap
 * through the same per-tick pass.
 */
public final class StillLantern {

    private StillLantern() {}

    static final String TAG = "sf_still_lantern";
    static final String OWNER_TAG = "sf_still_lantern_owner;";
    private static final Map<UUID, LanternRef> ACTIVE = new HashMap<>();
    private static boolean registered;

    private record LanternRef(String dim, UUID uuid, int tier) {}

    private static final Item[] TIER_ITEMS = {
            Items.LANTERN,            // 0: no consecrated seat — the plain lantern
            Items.LANTERN,            // 1 stone_seat: warm amber
            Items.OCHRE_FROGLIGHT,    // 2 tea_court: ochre
            Items.VERDANT_FROGLIGHT,  // 3 lotus_water: green
            Items.SOUL_LANTERN,       // 4 bell_pagoda: cool teal
            Items.PEARLESCENT_FROGLIGHT, // 5 mandala_court: violet
            Items.SEA_LANTERN,        // 6 sky_hermitage: pale moon-white
            Items.END_ROD             // 7 empty_seat: the end-rod ring of its rig
    };
    private static final int[] TIER_TINTS = {
            0xFFC94D, 0xFFC94D, 0xFFD75E, 0x8FCE6B, 0x46B5B5, 0xB07FE0, 0xDCE9F5, 0xFFF3C4
    };

    /** Idempotent self-wiring: chunk-load reaper and disconnect cleanup. Called
     *  from {@link #tick} — StillPath's END_SERVER_TICK is the only wiring point. */
    private static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> sweepChunk(level, chunk));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                dropLantern(server, handler.getPlayer().getUUID()));
    }

    /** Per-tick pass driven from StillPath's END_SERVER_TICK: spawn, move and
     *  reap every shoulder lantern in lockstep with the presence pollers. */
    public static void tick(MinecraftServer server) {
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(server);
        Iterator<Map.Entry<UUID, LanternRef>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, LanternRef> entry = it.next();
            if (server.getPlayerList().getPlayer(entry.getKey()) == null) {
                discard(server, entry.getValue());
                it.remove();
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (!eligible(player, storage) || !(player.level() instanceof ServerLevel level)) {
                dropLantern(server, id);
                continue;
            }
            String dim = level.dimension().identifier().toString();
            int tier = sanctuaryTier(player, storage);
            LanternRef ref = ACTIVE.get(id);
            Display.ItemDisplay display = ref != null && dim.equals(ref.dim())
                    && level.getEntity(ref.uuid()) instanceof Display.ItemDisplay found
                    ? found : null;
            if (display == null || ref == null || ref.tier() != tier) {
                if (ref != null && !dim.equals(ref.dim())) {
                    discard(server, ref);
                } else if (display != null) {
                    display.discard();
                }
                display = spawn(level, player, id, tier);
                ACTIVE.put(id, new LanternRef(dim, display.getUUID(), tier));
            }
            net.minecraft.world.phys.Vec3 pos = orbitPos(player);
            display.snapTo(pos.x, pos.y, pos.z);
            if (player.tickCount % 40 == 0 && !Boolean.getBoolean("slimefun.gametest")) {
                level.sendParticles(new DustParticleOptions(tint(tier), 0.6f),
                        pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.0);
            }
        }
    }

    /** The lantern rides only while the Lantern aura does: effective rank &ge; 5
     *  (including the Quiet-Sun-shared rank 1-9 passives), calm above 50, alive
     *  and not a spectator. */
    private static boolean eligible(ServerPlayer player, SlimefunStorage storage) {
        return StillSiddhi.effectiveRank(player, storage) >= 5
                && StillSiddhi.calm(player.getUUID()) > 50
                && player.isAlive()
                && !player.isSpectator();
    }

    /** The keeper's consecrated sanctuary tier, or 0 with no live seat — the
     *  same {@code seat} state the practice multiplier reads. */
    private static int sanctuaryTier(ServerPlayer player, SlimefunStorage storage) {
        String seatKey = storage.still(player.getUUID()).getStringOr("seat", "");
        if (seatKey.isEmpty()) {
            return 0;
        }
        var state = storage.machineStateOrNull(seatKey);
        if (state == null || !state.getBooleanOr("consecrated", false)) {
            return 0;
        }
        return state.getIntOr("tier", 0);
    }

    static Item lanternItem(int tier) {
        return TIER_ITEMS[Math.max(0, Math.min(tier, TIER_ITEMS.length - 1))];
    }

    private static int tint(int tier) {
        return TIER_TINTS[Math.max(0, Math.min(tier, TIER_TINTS.length - 1))];
    }

    /** Shoulder orbit: a slow circle just off the keeper's right shoulder,
     *  with a gentle bob. Recomputed each tick from the live position and yaw
     *  so the lantern follows motion for free. */
    private static net.minecraft.world.phys.Vec3 orbitPos(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        // right of the facing vector, in horizontal space
        double rx = fz;
        double rz = -fx;
        double sx = player.getX() + fx * 0.10 + rx * 0.36;
        double sy = player.getY() + 1.42;
        double sz = player.getZ() + fz * 0.10 + rz * 0.36;
        double angle = (player.tickCount + (player.getUUID().hashCode() & 7)) * 0.16;
        double radius = 0.30;
        return new net.minecraft.world.phys.Vec3(
                sx + Math.cos(angle) * radius,
                sy + Math.sin(player.tickCount * 0.11) * 0.045,
                sz + Math.sin(angle) * radius);
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay spawn(ServerLevel level, ServerPlayer player,
            UUID owner, int tier) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(lanternItem(tier)));
        net.minecraft.world.phys.Vec3 pos = orbitPos(player);
        display.snapTo(pos.x, pos.y, pos.z);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.4f);
        display.setTransformation(new Transformation(new Vector3f(0, 0, 0),
                new Quaternionf(), new Vector3f(0.5f, 0.5f, 0.5f), new Quaternionf()));
        display.addTag(TAG);
        display.addTag(OWNER_TAG + owner);
        level.addFreshEntity(display);
        return display;
    }

    private static void dropLantern(MinecraftServer server, UUID player) {
        LanternRef ref = ACTIVE.remove(player);
        if (ref != null) {
            discard(server, ref);
        }
    }

    private static void discard(MinecraftServer server, LanternRef ref) {
        ServerLevel level = levelFor(server, ref.dim());
        if (level != null && level.getEntity(ref.uuid()) != null) {
            level.getEntity(ref.uuid()).discard();
        }
    }

    /** On chunk load, discard every tagged lantern that is not in the live
     *  table. After a restart the table is empty, so persisted cosmetic
     *  entities are always reaped; a live lantern is never inside a loading
     *  chunk (it hugs its keeper), and if it somehow is, the next tick
     *  respawns it. */
    private static void sweepChunk(ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        AABB box = new AABB(chunkX * 16, level.getMinY(), chunkZ * 16,
                chunkX * 16 + 16, level.getMaxY(), chunkZ * 16 + 16);
        for (Display.ItemDisplay display : level.getEntitiesOfClass(Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(TAG))) {
            boolean live = false;
            for (LanternRef ref : ACTIVE.values()) {
                if (ref.uuid().equals(display.getUUID())) {
                    live = true;
                    break;
                }
            }
            if (!live) {
                display.discard();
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

    /** Number of live tagged lanterns in a box; package-visible for tests. */
    static int countNearby(ServerLevel level, net.minecraft.world.phys.Vec3 centre, double range) {
        return level.getEntitiesOfClass(Display.ItemDisplay.class,
                new AABB(centre.x - range, centre.y - range, centre.z - range,
                        centre.x + range, centre.y + range, centre.z + range),
                entity -> entity.entityTags().contains(TAG)).size();
    }

    /** The tier a live lantern was spawned with, or -1; test-visible. */
    static int trackedTier(UUID player) {
        LanternRef ref = ACTIVE.get(player);
        return ref == null ? -1 : ref.tier();
    }
}
