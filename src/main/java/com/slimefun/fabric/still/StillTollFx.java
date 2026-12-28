package com.slimefun.fabric.still;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Cosmetic expansion ring for the rank-6 Toll. The ring is particles and sound
 * only: no entity state, no block writes, and nothing that needs to survive a
 * restart. A toll is bounded to once per hour per player, so the effect can
 * afford a detailed ground-following ring without becoming a tick cost.
 */
public final class StillTollFx {

    private StillTollFx() {}

    private record Ring(String dim, BlockPos bell, int maxRadius, int age) {}

    private static final List<Ring> ACTIVE = new ArrayList<>();
    private static boolean registered;

    /** Idempotent server-tick wiring, self-installed on first toll. */
    public static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillTollFx::tick);
    }

    /** Starts the ground ring and layered bell/chime tone for a successful toll. */
    public static void start(ServerLevel level, BlockPos bell, int radius) {
        registerOnce();
        int maxRadius = Math.max(4, Math.min(32, radius));
        ACTIVE.add(new Ring(level.dimension().identifier().toString(), bell.immutable(), maxRadius, 0));
        level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.1f, 0.55f);
        level.playSound(null, bell, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.75f, 0.72f);
    }

    /** One server tick of every active ring. Package-visible so tests can
     *  drive the finite effect without waiting on wall-clock time. */
    static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        java.util.ListIterator<Ring> it = ACTIVE.listIterator();
        while (it.hasNext()) {
            Ring ring = it.next();
            ServerLevel level = levelFor(server, ring.dim());
            if (level == null) {
                it.remove();
                continue;
            }
            int age = ring.age() + 1;
            if (age % 3 == 0) {
                emit(level, ring.bell(), 1.0 + age / 3.0);
            }
            if (age / 3.0 >= ring.maxRadius()) {
                it.remove();
            } else {
                it.set(new Ring(ring.dim(), ring.bell(), ring.maxRadius(), age));
            }
        }
    }

    private static void emit(ServerLevel level, BlockPos bell, double radius) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        var particle = new DustColorTransitionOptions(0xD8A24A, 0xFFF4C2, 1.05f);
        int points = 24;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            int x = net.minecraft.util.Mth.floor(bell.getX() + 0.5 + Math.cos(angle) * radius);
            int z = net.minecraft.util.Mth.floor(bell.getZ() + 0.5 + Math.sin(angle) * radius);
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    new BlockPos(x, bell.getY(), z));
            level.sendParticles(particle, x + 0.5, ground.getY() + 0.08, z + 0.5,
                    1, 0, 0, 0, 0);
        }
    }

    /** True while a ring for this exact bell is active; package-visible for tests. */
    static boolean activeAt(ServerLevel level, BlockPos bell) {
        String dim = level.dimension().identifier().toString();
        for (Ring ring : ACTIVE) {
            if (ring.dim().equals(dim) && ring.bell().equals(bell)) {
                return true;
            }
        }
        return false;
    }

    private static ServerLevel levelFor(MinecraftServer server, String dim) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }
}
