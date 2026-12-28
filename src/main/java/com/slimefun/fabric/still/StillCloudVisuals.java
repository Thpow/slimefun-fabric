package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic layer for the rank-7 cloud-step (design 9.1): small cloud puffs
 * beneath the keeper's feet and two white cloth ribbons at the shoulders.
 *
 * <p>The ribbons are item displays carrying vanilla white banners. They do
 * not ride as passengers: players expose only the generic passenger seat,
 * never left/right shoulder sockets, so passenger riding would anchor both
 * entities at the same point and still have to fake the shoulders with item
 * transforms. Instead they are repositioned from the cloud-step session tick.
 * That is the closest honest following approximation: at the
 * server's twenty-hertz tick rate they track the shoulders closely, including
 * heading and a small trailing sway, but they are not bone-attached to the
 * player's armature and cannot cloth-simulate on a vanilla client.
 *
 * <p>This class owns no timer of its own. {@link #begin} and {@link #end} are
 * called only from cloud-step session creation and termination, and
 * {@link #tick} runs only while that same session continues. The displays
 * override {@code shouldBeSaved()} to false, so even a shutdown in the middle
 * of the six-second window cannot write cosmetic entities into the world save.
 * They never write blocks or items, have no collision, and are discarded for
 * every session exit, including offline reaping.
 */
final class StillCloudVisuals {

    private StillCloudVisuals() {}

    static final String TAG = "sf_still_cloud_ribbon";
    static final String OWNER_TAG = "sf_still_cloud_owner;";
    /** five ticks between two-particle puffs: four small puffs per second */
    private static final int PUFF_INTERVAL = 5;

    private static final Map<UUID, Ribbons> ACTIVE = new HashMap<>();

    private static final class Ribbons {
        Display.ItemDisplay left;
        Display.ItemDisplay right;
    }

    /** Starts the visual pair for a newly-created cloud-step session. The
     *  player's siddhi switch suppresses the flourish only — the ghost
     *  footholds of the step itself are gameplay and always painted. */
    static void begin(ServerPlayer player, ServerLevel level) {
        end(player.getUUID());
        if (!StillVisuals.on(player, StillVisuals.Visual.CLOUD)) {
            return;
        }
        Ribbons ribbons = new Ribbons();
        ribbons.left = spawnRibbon(player, level, true);
        ribbons.right = spawnRibbon(player, level, false);
        ACTIVE.put(player.getUUID(), ribbons);
    }

    /** Moves the pair and emits the rate-limited cloud puff. This is called
     *  only from an active cloud-step session tick, never independently. */
    static void tick(ServerPlayer player, ServerLevel level, int sessionAge) {
        Ribbons ribbons = ACTIVE.get(player.getUUID());
        if (ribbons == null) {
            return;
        }
        ribbons.left = ensureRibbon(player, level, ribbons.left, true);
        ribbons.right = ensureRibbon(player, level, ribbons.right, false);
        follow(player, ribbons.left, true, sessionAge);
        follow(player, ribbons.right, false, sessionAge);
        if (sessionAge % PUFF_INTERVAL == 0 && !Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(ParticleTypes.CLOUD,
                    player.getX(), player.getY() - 0.08, player.getZ(),
                    2, 0.18, 0.025, 0.18, 0.004);
        }
    }

    /** Ends the visual pair. Safe to call when none is active. */
    static void end(UUID player) {
        Ribbons ribbons = ACTIVE.remove(player);
        if (ribbons == null) {
            return;
        }
        discard(ribbons.left);
        discard(ribbons.right);
    }

    /** Test hook: discard all cosmetic entities before wiping cloud-step state. */
    static void resetForTests() {
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            end(id);
        }
    }

    private static void discard(Display.ItemDisplay display) {
        if (display != null) {
            display.discard();
        }
    }

    /** Replaces a ribbon removed by an outside force while its owning session
     *  is still active. A missing cosmetic must never end the ability itself. */
    private static Display.ItemDisplay ensureRibbon(ServerPlayer player, ServerLevel level,
            Display.ItemDisplay display, boolean left) {
        if (display != null && display.isAlive()) {
            return display;
        }
        return spawnRibbon(player, level, left);
    }

    private static Display.ItemDisplay spawnRibbon(ServerPlayer player, ServerLevel level, boolean left) {
        Display.ItemDisplay display = newDisplay(level);
        display.addTag(TAG);
        display.addTag(OWNER_TAG + player.getUUID());
        follow(player, display, left, 0);
        level.addFreshEntity(display);
        return display;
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
        display.getSlot(0).set(new ItemStack(Items.BANNER.white()));
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.45f);
        display.setTransformation(new Transformation(new Vector3f(0.0f, -0.18f, 0.0f),
                new Quaternionf().rotateZ(0.12f), new Vector3f(0.28f, 0.58f, 0.12f),
                new Quaternionf()));
        return display;
    }

    /** Places one ribbon just behind its shoulder. The lateral axis is derived
     *  from the keeper's current yaw, and a small alternating sway behind the
     *  body makes the pair read as trailing cloth rather than rigid armor. */
    private static void follow(ServerPlayer player, Display.ItemDisplay display,
            boolean left, int age) {
        double yaw = Math.toRadians(player.getYRot());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double side = left ? -1.0 : 1.0;
        double sideX = Math.cos(yaw) * side;
        double sideZ = -Math.sin(yaw) * side;
        double phase = left ? 0.0 : Math.PI;
        double sway = Math.sin(age * 0.33 + phase) * 0.055;
        double trail = 0.18 + Math.abs(sway) * 0.6;
        double x = player.getX() + sideX * 0.34 - forwardX * trail + sideX * sway;
        double y = player.getY() + (player.isShiftKeyDown() ? 1.16 : 1.34)
                + Math.sin(age * 0.21 + phase) * 0.018;
        double z = player.getZ() + sideZ * 0.34 - forwardZ * trail + sideZ * sway;
        display.snapTo(x, y, z, player.getYRot(), 0.0f);
    }

    /** test-visible live ribbon entities for one keeper, never another player's */
    static List<Display.ItemDisplay> ribbonsForTest(UUID player) {
        Ribbons ribbons = ACTIVE.get(player);
        List<Display.ItemDisplay> out = new ArrayList<>();
        if (ribbons == null) {
            return out;
        }
        if (ribbons.left != null && ribbons.left.isAlive()) {
            out.add(ribbons.left);
        }
        if (ribbons.right != null && ribbons.right.isAlive()) {
            out.add(ribbons.right);
        }
        return out;
    }

    /** test-visible live ribbon count for one keeper */
    static int ribbonCount(UUID player) {
        return ribbonsForTest(player).size();
    }
}
