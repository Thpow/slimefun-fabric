package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic layer for the rank-11 Gaze siddhi (design 9.1): while the keeper
 * holds a marked place, a small third-eye mote floats at their forehead; when
 * the gaze completes, that one player's world briefly dims and a thin vanilla
 * {@code TRAIL} line draws from where they stood toward the marked block.
 *
 * <p>Everything here is personal and ephemeral. The mote is a single
 * item_display carrying the vanilla Eye of Ender scaled down — the pack has no
 * third-eye model, and the ender eye is the closest honest vanilla mote — with
 * {@code shouldBeSaved()} false, repositioned every tick so it can never drift
 * from the mark's lifecycle. The dim is one client-local
 * {@link ClientboundUpdateMobEffectPacket} carrying a finite DARKNESS
 * instance: the server never applies a real effect, and the client expires the
 * fake one on its own clock. A true world-border vignette would need the
 * client's border warning state replayed and restored around a teleport;
 * the darkness packet is the documented low-cost substitute for the same
 * "world briefly dims" beat. The line is {@link TrailParticleOption} — the
 * design's named {@code TRAIL} particle — emitted only to the keeper's
 * connection, a few motes converging on the marked block.
 *
 * <p>The persistent siddhi visual switch gates the presentation only: a
 * hidden keeper keeps every gameplay effect of the siddhi but no mote, dim
 * or trail.
 */
public final class StillGazeVisuals {

    private StillGazeVisuals() {}

    static final String TAG = "sf_still_gaze_mote";
    static final String OWNER_TAG = "sf_still_gaze_mote_owner;";

    /** ~2.7 seconds of client-local darkness; the client expires it itself. */
    private static final int DIM_TICKS = 55;
    private static final int TRAIL_COLOR = 0x9FD8C9;
    private static final int TRAIL_DURATION = 30;
    private static final int TRAIL_MOTES = 6;

    private static final Map<UUID, MoteRef> ACTIVE = new HashMap<>();
    private static final Map<UUID, Integer> dimCount = new HashMap<>();
    private static final Map<UUID, Integer> trailCount = new HashMap<>();
    private static boolean registered;

    private record MoteRef(String dim, UUID uuid) {}

    /** Self-wiring on the first mark, same pattern as StillTollFx — the mote
     *  poll runs next to the other still cosmetics on END_SERVER_TICK and the
     *  disconnect hook reaps on logout. */
    private static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillGazeVisuals::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                dropMote(server, handler.getPlayer().getUUID()));
    }

    /** Called from {@link StillSiddhi#tryGazeMark} after a mark is stored. */
    static void onMark(ServerPlayer player) {
        registerOnce();
    }

    /** Called from {@link StillSiddhi#completeGaze} after the real teleport:
     *  drops the mote, dims that player's world, and draws the trail to the
     *  marked block. {@code from} is the keeper's position before the jump. */
    static void onComplete(ServerPlayer player, Vec3 from, BlockPos target) {
        dropMote(player.level().getServer(), player.getUUID());
        if (!StillVisuals.on(player, StillVisuals.Visual.GAZE)) {
            return;
        }
        sendDim(player);
        sendTrail(player, from, target);
    }

    /** The border-warning vignette substitute: one packet bearing a finite,
     *  icon-less DARKNESS instance to this player only. Never applied
     *  server-side, so gameplay state is untouched. */
    private static void sendDim(ServerPlayer player) {
        var instance = new MobEffectInstance(MobEffects.DARKNESS, DIM_TICKS, 0,
                false, false, false);
        player.connection.send(new ClientboundUpdateMobEffectPacket(
                player.getId(), instance, false));
        dimCount.merge(player.getUUID(), 1, Integer::sum);
    }

    /** A few TRAIL motes from the keeper's old ground converging on the marked
     *  block, sent to this connection only — other players see nothing. */
    private static void sendTrail(ServerPlayer player, Vec3 from, BlockPos target) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            trailCount.merge(player.getUUID(), 1, Integer::sum);
            return;
        }
        Vec3 targetPos = Vec3.atCenterOf(target).add(0.0, 0.4, 0.0);
        var rng = player.getRandom();
        for (int i = 0; i < TRAIL_MOTES; i++) {
            var option = new TrailParticleOption(targetPos, TRAIL_COLOR, TRAIL_DURATION);
            player.connection.send(new ClientboundLevelParticlesPacket(
                    option, false, true,
                    from.x + (rng.nextDouble() - 0.5) * 0.4,
                    from.y + 1.2 + (rng.nextDouble() - 0.5) * 0.4,
                    from.z + (rng.nextDouble() - 0.5) * 0.4,
                    0.0f, 0.0f, 0.0f, 0.0f, 1));
        }
        trailCount.merge(player.getUUID(), 1, Integer::sum);
    }

    /** Per-tick pass: the mote lives exactly while a gaze mark does — reaped by
     *  completion, expiry, logout, death, dimension change, spectator or
     *  the siddhi switch. */
    static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, MoteRef>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, MoteRef> entry = it.next();
            if (server.getPlayerList().getPlayer(entry.getKey()) == null) {
                discard(server, entry.getValue());
                it.remove();
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            boolean held = StillSiddhi.gazeMarkHeld(id)
                    && player.isAlive() && !player.isSpectator()
                    && StillVisuals.on(SlimefunStorage.get(server), id, StillVisuals.Visual.GAZE);
            if (!held || !(player.level() instanceof ServerLevel level)) {
                dropMote(server, id);
                continue;
            }
            String dim = level.dimension().identifier().toString();
            MoteRef ref = ACTIVE.get(id);
            Display.ItemDisplay display = ref != null && dim.equals(ref.dim())
                    && level.getEntity(ref.uuid()) instanceof Display.ItemDisplay found
                    ? found : null;
            if (display == null) {
                if (ref != null) {
                    discard(server, ref);
                }
                display = spawn(level, player, id);
                ACTIVE.put(id, new MoteRef(dim, display.getUUID()));
            }
            Vec3 pos = forehead(player);
            display.snapTo(pos.x, pos.y, pos.z);
        }
    }

    /** On the brow, just ahead of the face — the mote tracks yaw only so it
     *  sits on the forehead even while the keeper looks up or down. */
    private static Vec3 forehead(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double bob = Math.sin(player.tickCount * 0.13) * 0.02;
        return new Vec3(
                player.getX() + fx * 0.30,
                player.getY() + player.getEyeHeight() + 0.16 + bob,
                player.getZ() + fz * 0.30);
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay spawn(ServerLevel level, ServerPlayer player, UUID owner) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(Items.ENDER_EYE));
        Vec3 pos = forehead(player);
        display.snapTo(pos.x, pos.y, pos.z);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.4f);
        display.setTransformation(new Transformation(new Vector3f(0, 0, 0),
                new Quaternionf(), new Vector3f(0.22f, 0.22f, 0.22f), new Quaternionf()));
        display.addTag(TAG);
        display.addTag(OWNER_TAG + owner);
        level.addFreshEntity(display);
        return display;
    }

    private static void dropMote(MinecraftServer server, UUID player) {
        MoteRef ref = ACTIVE.remove(player);
        if (ref != null) {
            discard(server, ref);
        }
    }

    private static void discard(MinecraftServer server, MoteRef ref) {
        if (server == null) {
            return;
        }
        ServerLevel level = levelFor(server, ref.dim());
        if (level != null && level.getEntity(ref.uuid()) != null) {
            level.getEntity(ref.uuid()).discard();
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

    // ---------- toggle + test hooks (package-visible) ----------

    /** Switch-off teardown: drop the live brow mote immediately. Transient
     *  dim and trail packets have already been sent and fade on their own. */
    static void clearForSwitch(ServerPlayer player) {
        dropMote(player.level().getServer(), player.getUUID());
    }

    /** Live tagged motes in a box; test-visible. */
    static int countNearby(ServerLevel level, Vec3 centre, double range) {
        return level.getEntitiesOfClass(Display.ItemDisplay.class,
                new AABB(centre.x - range, centre.y - range, centre.z - range,
                        centre.x + range, centre.y + range, centre.z + range),
                entity -> entity.entityTags().contains(TAG)).size();
    }

    static int dimCount(UUID player) {
        return dimCount.getOrDefault(player, 0);
    }

    static int trailCount(UUID player) {
        return trailCount.getOrDefault(player, 0);
    }

    /** Test hook: discard all cosmetic entities and counters. */
    static void resetForTests(MinecraftServer server) {
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            dropMote(server, id);
        }
        dimCount.clear();
        trailCount.clear();
    }

    /** Test hook: the live mote entity for one keeper, or null. */
    static Display.ItemDisplay moteForTest(ServerLevel level, UUID owner) {
        MoteRef ref = ACTIVE.get(owner);
        if (ref == null || !level.dimension().identifier().toString().equals(ref.dim())) {
            return null;
        }
        return level.getEntity(ref.uuid()) instanceof Display.ItemDisplay found
                && found.isAlive() ? found : null;
    }
}
