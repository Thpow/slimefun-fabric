package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Ephemeral steam wisps left by a flawless rank-4 tea ceremony. The wisps are
 * ordinary item-display entities (snowball puffs arranged as an ascending
 * curl), never block or item state. They live for four seconds and carry their
 * expiry in an entity tag so chunk reloads cannot orphan them permanently.
 */
public final class StillWisps {

    private StillWisps() {}

    static final String TAG = "sf_still_wisp";
    private static final String UNTIL_TAG = "sf_still_wisp_until;";
    private static final long LIFETIME_TICKS = 80;
    private static final Map<UUID, ActiveWisp> ACTIVE = new HashMap<>();
    private static boolean registered;

    private record ActiveWisp(String dim, UUID uuid, long until) {}

    /** Idempotent event wiring, self-installed on first use. */
    public static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillWisps::tick);
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> sweepChunk(level, chunk));
    }

    /** Spawns the three-wisp curl above a tea table, replacing any prior curl
     *  from the same table. */
    public static void spawnFlawless(ServerLevel level, BlockPos table) {
        registerOnce();
        clearNearby(level, table);
        long until = level.getGameTime() + LIFETIME_TICKS;
        String dim = level.dimension().identifier().toString();
        for (int i = 0; i < 3; i++) {
            double angle = 0.7 + i * 2.05;
            double radius = 0.10 + i * 0.12;
            double x = table.getX() + 0.5 + Math.cos(angle) * radius;
            double y = table.getY() + 1.02 + i * 0.22;
            double z = table.getZ() + 0.5 + Math.sin(angle) * radius;
            float scale = 0.18f - i * 0.025f;
            Display.ItemDisplay display = newDisplay(level, x, y, z, angle, scale);
            display.addTag(TAG);
            display.addTag(UNTIL_TAG + until);
            level.addFreshEntity(display);
            // client-side scale-in: spawn small, then keyframe to the final puff
            display.setTransformationInterpolationDelay(0);
            display.setTransformationInterpolationDuration(30);
            display.setTransformation(transformation(angle, scale));
            ACTIVE.put(display.getUUID(), new ActiveWisp(dim, display.getUUID(), until));
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    table.getX() + 0.5, table.getY() + 1.1, table.getZ() + 0.5,
                    6, 0.16, 0.18, 0.16, 0.0);
        }
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newDisplay(ServerLevel level,
            double x, double y, double z, double angle, float scale) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level);
        display.getSlot(0).set(new ItemStack(Items.SNOWBALL));
        display.snapTo(x, y, z);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.4f);
        display.setTransformation(transformation(angle, scale * 0.2f));
        return display;
    }

    private static Transformation transformation(double angle, float scale) {
        Quaternionf rotation = new Quaternionf().rotateY((float) angle);
        return new Transformation(new Vector3f(0, 0, 0), rotation,
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    private static void clearNearby(ServerLevel level, BlockPos table) {
        AABB box = new AABB(table).inflate(2.0, 2.0, 2.0);
        for (Display.ItemDisplay display : level.getEntitiesOfClass(Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(TAG))) {
            ACTIVE.remove(display.getUUID());
            display.discard();
        }
    }

    private static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty() || server.overworld().getGameTime() % 5 != 0) {
            return;
        }
        long now = server.overworld().getGameTime();
        Iterator<Map.Entry<UUID, ActiveWisp>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveWisp wisp = it.next().getValue();
            if (wisp.until() > now) {
                continue;
            }
            ServerLevel level = levelFor(server, wisp.dim());
            if (level != null) {
                var entity = level.getEntity(wisp.uuid());
                if (entity != null) {
                    entity.discard();
                }
            }
            it.remove();
        }
    }

    /** Re-registers or discards tagged wisps whose chunk was unloaded across
     *  their expiry. This keeps the cosmetic entity bounded across restarts. */
    private static void sweepChunk(ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        long now = level.getGameTime();
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        AABB box = new AABB(chunkX * 16, level.getMinY(), chunkZ * 16,
                chunkX * 16 + 16, level.getMaxY(), chunkZ * 16 + 16);
        String dim = level.dimension().identifier().toString();
        for (Display.ItemDisplay display : level.getEntitiesOfClass(Display.ItemDisplay.class, box,
                entity -> entity.entityTags().contains(TAG))) {
            long until = Long.MIN_VALUE;
            for (String tag : display.entityTags()) {
                if (tag.startsWith(UNTIL_TAG)) {
                    try {
                        until = Long.parseLong(tag.substring(UNTIL_TAG.length()));
                    } catch (NumberFormatException malformed) {
                        until = Long.MIN_VALUE;
                    }
                    break;
                }
            }
            if (until <= now) {
                ACTIVE.remove(display.getUUID());
                display.discard();
            } else {
                ACTIVE.putIfAbsent(display.getUUID(), new ActiveWisp(dim, display.getUUID(), until));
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

    /** Number of live tagged wisps in a small box; package-visible for tests. */
    static int countNearby(ServerLevel level, BlockPos table) {
        return level.getEntitiesOfClass(Display.ItemDisplay.class,
                new AABB(table).inflate(2.0, 2.0, 2.0),
                entity -> entity.entityTags().contains(TAG)).size();
    }
}
