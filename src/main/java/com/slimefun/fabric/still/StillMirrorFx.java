package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic flash for the rank-8 Mirror (design 9.1): when the mirror catches
 * a projectile, a thin glass-pane display blinks into existence between the
 * keeper and the incoming shot, then shrinks out over about half a second.
 *
 * <p>The design's second half — "eyes of the player model glow through a
 * head-slot item model" — is not reproducible for vanilla clients: a
 * server-side mod cannot retexture another player's model, and the head
 * slot renders a worn item, not an eye overlay. The honest substitute is a
 * pair of tiny brightness-forced ender-eye motes snapped just ahead of the
 * keeper's eyes for a few ticks. No glowing effect is applied to the player
 * entity. The deviation is documented in the pack description.
 *
 * <p>Budget: exactly three non-persistent item displays per reflection,
 * spawned only on the success path of {@code StillPresence.tryMirrorReflect}
 * — never on cooldown or refusal — and fully reaped inside twelve ticks.
 * Displays override {@code shouldBeSaved()} to false, write no blocks or
 * items, and are discarded on owner logout through {@link #drop}. The
 * persisted siddhi visual switch hides the presentation only: a hidden
 * keeper still reflects exactly the same projectiles.
 */
final class StillMirrorFx {

    private StillMirrorFx() {}

    static final String TAG = "sf_still_mirror";
    static final String OWNER_TAG = "sf_still_mirror_owner;";
    /** the whole flash is gone inside twelve ticks */
    private static final int LIFE_TICKS = 12;
    /** the disc scales out over the last eight ticks */
    private static final int FADE_TICKS = 8;
    /** the eye motes only linger a quarter second */
    private static final int EYE_TICKS = 5;

    private static final class Flash {
        String dim;
        Display.ItemDisplay disc;
        Display.ItemDisplay eyeLeft;
        Display.ItemDisplay eyeRight;
        int age;
    }

    private static final Map<UUID, Flash> ACTIVE = new HashMap<>();
    /** total flashes decided per keeper — the test-visible "exactly once" */
    private static final Map<UUID, Integer> FLASHES = new HashMap<>();
    private static boolean registered;

    /** Idempotent server-tick wiring, self-installed on first flash — the
     *  same self-registration StillTollFx uses, so StillPath stays untouched. */
    private static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillMirrorFx::tick);
    }

    /** Spawns the disc-and-eyes flash for one successful reflection. Called
     *  only from {@code StillPresence.tryMirrorReflect} after the reflect has
     *  been decided — cooldown and refusal never reach this. */
    static void flash(ServerPlayer player, ServerLevel level, Entity incoming) {
        registerOnce();
        UUID id = player.getUUID();
        // the persisted siddhi switch hides only this presentation: the
        // projectile has already been reflected and stays reflected
        if (!StillVisuals.on(player, StillVisuals.Visual.MIRROR)) {
            return;
        }
        end(id);
        Flash flash = new Flash();
        flash.dim = level.dimension().identifier().toString();

        double dx = incoming.getX() - player.getX();
        double dz = incoming.getZ() - player.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        // facing the shot when it has a direction; falling back to the
        // keeper's own look when it arrived stacked on top of them
        double fx = len > 1.0E-4 ? dx / len : -Math.sin(Math.toRadians(player.getYRot()));
        double fz = len > 1.0E-4 ? dz / len : Math.cos(Math.toRadians(player.getYRot()));
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));

        flash.disc = newDisplay(level, Items.GLASS_PANE, Display.BillboardConstraints.FIXED);
        flash.disc.addTag(TAG);
        flash.disc.addTag(OWNER_TAG + id);
        // a flat pane a half block in front of the keeper's chest, facing the
        // shot — the thin disc that reads as the mirror surface
        flash.disc.snapTo(player.getX() + fx * 0.55, player.getY() + 1.25,
                player.getZ() + fz * 0.55, yaw, 0.0f);
        flash.disc.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf(), new Vector3f(0.85f, 0.85f, 0.85f), new Quaternionf()));
        level.addFreshEntity(flash.disc);

        // the eyes belong to the keeper's face, not to the shot's approach:
        // a projectile from behind must not move the motes behind the head
        double lookX = -Math.sin(Math.toRadians(player.getYRot()));
        double lookZ = Math.cos(Math.toRadians(player.getYRot()));
        double sideX = lookZ;
        double sideZ = -lookX;
        double eyeY = player.getY() + player.getEyeHeight() - 0.03;
        flash.eyeLeft = spawnEye(level, player,
                player.getX() + lookX * 0.24 - sideX * 0.105,
                eyeY, player.getZ() + lookZ * 0.24 - sideZ * 0.105, yaw, id);
        flash.eyeRight = spawnEye(level, player,
                player.getX() + lookX * 0.24 + sideX * 0.105,
                eyeY, player.getZ() + lookZ * 0.24 + sideZ * 0.105, yaw, id);
        ACTIVE.put(id, flash);
        FLASHES.merge(id, 1, Integer::sum);
    }

    private static Display.ItemDisplay spawnEye(ServerLevel level, ServerPlayer owner,
            double x, double y, double z, float yaw, UUID id) {
        Display.ItemDisplay eye = newDisplay(level, Items.ENDER_EYE,
                Display.BillboardConstraints.CENTER);
        eye.addTag(TAG);
        eye.addTag(OWNER_TAG + id);
        eye.snapTo(x, y, z, yaw, 0.0f);
        eye.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf(), new Vector3f(0.12f, 0.12f, 0.12f), new Quaternionf()));
        level.addFreshEntity(eye);
        return eye;
    }

    /** One server tick of every live flash: eyes out first, then the disc
     *  scales away and the set is discarded. Package-visible so tests can
     *  drive the finite effect without waiting on wall-clock time. */
    static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        java.util.Iterator<Map.Entry<UUID, Flash>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Flash> entry = it.next();
            Flash flash = entry.getValue();
            if (server.getPlayerList().getPlayer(entry.getKey()) == null) {
                discard(flash);
                it.remove();
                continue;
            }
            flash.age++;
            if (flash.age == EYE_TICKS) {
                discardDisplay(flash.eyeLeft);
                discardDisplay(flash.eyeRight);
            }
            if (flash.age == LIFE_TICKS - FADE_TICKS && flash.disc.isAlive()) {
                // item displays cannot fade alpha — the honest disappearance
                // is the same shrink-out the lotus uses
                flash.disc.setTransformationInterpolationDelay(0);
                flash.disc.setTransformationInterpolationDuration(FADE_TICKS);
                flash.disc.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf(), new Vector3f(0.02f, 0.02f, 0.02f),
                        new Quaternionf()));
            }
            if (flash.age >= LIFE_TICKS) {
                discard(flash);
                it.remove();
            }
        }
    }

    /** Owner-quit cleanup, called from {@code StillPresence.drop}. */
    static void drop(UUID player) {
        end(player);
        FLASHES.remove(player);
    }

    /** Promptly drops one keeper's live flash when the persisted siddhi
     *  switch is hidden. */
    static void clearForSwitch(ServerPlayer player) {
        end(player.getUUID());
    }

    /** Discard every live flash. */
    static void clear() {
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            end(id);
        }
    }

    /** Test hook: discard all cosmetic entities and wipe counters. */
    static void resetForTests() {
        clear();
        FLASHES.clear();
    }

    private static void end(UUID player) {
        Flash flash = ACTIVE.remove(player);
        if (flash != null) {
            discard(flash);
        }
    }

    private static void discard(Flash flash) {
        discardDisplay(flash.disc);
        discardDisplay(flash.eyeLeft);
        discardDisplay(flash.eyeRight);
    }

    private static void discardDisplay(Display.ItemDisplay display) {
        if (display != null) {
            display.discard();
        }
    }

    @SuppressWarnings("unchecked")
    private static Display.ItemDisplay newDisplay(ServerLevel level, net.minecraft.world.item.Item item,
            Display.BillboardConstraints billboard) {
        EntityType<Display.ItemDisplay> type = (EntityType<Display.ItemDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item_display"));
        Display.ItemDisplay display = new Display.ItemDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.getSlot(0).set(new ItemStack(item));
        display.setNoGravity(true);
        display.setBillboardConstraints(billboard);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.5f);
        return display;
    }

    /** test-visible live flash displays for one keeper, never another's */
    static List<Display.ItemDisplay> flashForTest(UUID player) {
        Flash flash = ACTIVE.get(player);
        List<Display.ItemDisplay> out = new ArrayList<>();
        if (flash == null) {
            return out;
        }
        for (Display.ItemDisplay display : List.of(flash.disc, flash.eyeLeft, flash.eyeRight)) {
            if (display != null && display.isAlive()) {
                out.add(display);
            }
        }
        return out;
    }

    /** test-visible live cosmetic count for one keeper */
    static int liveCount(UUID player) {
        return flashForTest(player).size();
    }

    /** test-visible count of flashes decided for one keeper */
    static int flashCount(UUID player) {
        return FLASHES.getOrDefault(player, 0);
    }
}
