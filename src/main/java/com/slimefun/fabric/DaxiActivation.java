package com.slimefun.fabric;

import com.mojang.math.Transformation;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class DaxiActivation {

    private static final int DURATION = 105;
    private static final int RED = 0xFF0000;
    private static final int YELLOW = 0xFFFF00;
    private static final int LIME = 0x00FF00;
    private static final int AQUA = 0x00FFFF;

    private DaxiActivation() {}

    static void play(ServerPlayer player, String id) {
        switch (id) {
            case "DAXI_STRENGTH" -> play(player, "ZOT_UP", RED, 0xFF00FF);
            case "DAXI_ABSORPTION" -> play(player, "ZOT_DOWN", YELLOW, 0xFFA500);
            case "DAXI_FORTITUDE" -> play(player, "ZOT_LEFT", LIME, 0x008000);
            case "DAXI_SATURATION" -> play(player, "ZOT_RIGHT", AQUA, 0x008080);
            case "DAXI_REGENERATION" -> spawn(player,
                    new String[] {"ZOT_UP", "ZOT_LEFT", "ZOT_RIGHT", "ZOT_DOWN"},
                    new int[] {RED, YELLOW, LIME, AQUA});
        }
    }

    private static void play(ServerPlayer player, String zot, int bright, int dark) {
        spawn(player, new String[] {zot, zot, zot, zot}, new int[] {bright, bright, dark, dark});
    }

    private static void spawn(ServerPlayer player, String[] zots, int[] colors) {
        ServerLevel level = player.level();
        for (int i = 0; i < zots.length; i++) {
            level.addFreshEntity(new OrbitingZot(level, player.position(), zots[i], i,
                    i == 0 ? colors : null));
        }
    }

    private static final class OrbitingZot extends Display.ItemDisplay {
        private final Vec3 origin;
        private final int index;
        private final int[] burstColors;

        OrbitingZot(ServerLevel level, Vec3 origin, String zot, int index, int[] burstColors) {
            super(EntityTypes.ITEM_DISPLAY, level);
            this.origin = origin;
            this.index = index;
            this.burstColors = burstColors;
            getSlot(0).set(SlimefunItems.stack(zot));
            setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(0.5f), new Quaternionf()));
            setNoGravity(true);
            moveIntoOrbit(0);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public void tick() {
            super.tick();
            if (tickCount >= DURATION) {
                discard();
                if (burstColors != null && level() instanceof ServerLevel level) {
                    for (int color : burstColors) {
                        level.sendParticles(new DustParticleOptions(color, 1f),
                                origin.x, origin.y + 2, origin.z, 25, 0.8, 0.8, 0.8, 0);
                    }
                    level.playSound(null, origin.x, origin.y, origin.z,
                            SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 1f, 1f);
                }
            } else {
                moveIntoOrbit(tickCount);
            }
        }

        private void moveIntoOrbit(int age) {
            double angle = index * Math.PI / 2 + age * Math.PI / 9;
            setPos(origin.x + Math.cos(angle), origin.y + 0.1 + age * 0.03,
                    origin.z + Math.sin(angle));
        }
    }
}
