package com.slimefun.fabric.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Slimetech New Horizons ritual effects: orbit and constellation particle
 * choreography for altar rituals. Pure particles and sounds — no entities,
 * no chunk tickets, and every shape is a fixed small number of particles per
 * call so server cost stays bounded no matter how long a ritual runs.
 */
public final class RitualFx {

    private RitualFx() {}

    /**
     * A rotating ring of particles: `count` points evenly spaced on a circle
     * of `radius` around the center, rotated by `phase` radians. Zero-spread
     * single particles keep the ring crisp and the packet count exact.
     */
    public static void orbit(ServerLevel level, Vec3 center, double radius, int count,
            double phase, SimpleParticleType particle) {
        for (int i = 0; i < count; i++) {
            double angle = phase + i * (Math.PI * 2.0 / count);
            level.sendParticles(particle,
                    center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0);
        }
    }

    /** A vertical helix column rising `height` blocks, `turns` rotations. */
    public static void helix(ServerLevel level, Vec3 base, double radius, double height,
            int count, double phase, SimpleParticleType particle) {
        for (int i = 0; i < count; i++) {
            double t = (double) i / count;
            double angle = phase + t * Math.PI * 4.0;
            level.sendParticles(particle,
                    base.x + Math.cos(angle) * radius, base.y + t * height, base.z + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0);
        }
    }

    /** Particles dotted along the line between two points. */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to, SimpleParticleType particle) {
        double distance = from.distanceTo(to);
        int points = Math.max(2, (int) (distance / 0.35));
        for (int i = 0; i <= points; i++) {
            double t = (double) i / points;
            level.sendParticles(particle,
                    from.x + (to.x - from.x) * t,
                    from.y + (to.y - from.y) * t,
                    from.z + (to.z - from.z) * t,
                    1, 0, 0, 0, 0);
        }
    }

    /**
     * Constellation: `total` star points evenly spaced on a ring, of which the
     * first `lit` are drawn bright and consecutive lit points are joined by
     * beams — the constellation visibly assembles as a ritual progresses.
     */
    public static void constellation(ServerLevel level, Vec3 center, double radius,
            int total, int lit, double phase, SimpleParticleType star, SimpleParticleType line) {
        Vec3 previous = null;
        Vec3 first = null;
        for (int i = 0; i < Math.min(lit, total); i++) {
            double angle = phase + i * (Math.PI * 2.0 / total);
            Vec3 point = new Vec3(
                    center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius);
            level.sendParticles(star, point.x, point.y, point.z, 1, 0, 0, 0, 0);
            if (previous != null) {
                beam(level, previous, point, line);
            }
            if (first == null) {
                first = point;
            }
            previous = point;
        }
        if (lit >= total && total > 2 && previous != null && first != null) {
            beam(level, previous, first, line);
        }
    }

    /** An expanding shockwave ring, one frame — for finishes and cancellations. */
    public static void shockwave(ServerLevel level, Vec3 center, double radius,
            SimpleParticleType particle) {
        int count = (int) (radius * 10);
        for (int i = 0; i < count; i++) {
            double angle = i * (Math.PI * 2.0 / count);
            level.sendParticles(particle,
                    center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius,
                    1, 0, -0.05, 0, 0);
        }
    }

    /** A small inward-collapsing burst above a block, used when offerings are consumed. */
    public static void consumeBurst(ServerLevel level, BlockPos pos, SimpleParticleType particle) {
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                14, 0.25, 0.25, 0.25, 0.02);
    }

    public static void sound(ServerLevel level, BlockPos pos, SoundEvent event,
            float volume, float pitch) {
        level.playSound(null, pos, event, SoundSource.BLOCKS, volume, pitch);
    }
}
