package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
 * Cosmetic layer for the rank-12 Unbind light form (design 9.1): while the
 * body is set down, a short column of bright motes stands where the keeper
 * drifted to, so other players can still see the form even though the
 * spectator body is invisible to them.
 *
 * <p>The motes are tiny item displays carrying vanilla end rods — the closest
 * honest stand-in for a point of light a vanilla client can render. They do
 * not ride as passengers: the column must follow the drifting form closely,
 * so each mote is repositioned every server tick from the sneak-edge poll,
 * with a small per-mote sway so the column reads as drifting light rather
 * than a rigid stack.
 *
 * <p>This class owns no timer of its own. {@link #begin} and {@link #end} are
 * called only from the unbind activation and return paths in StillPresence,
 * and {@link #tick} runs only while the light form continues. The displays
 * override {@code shouldBeSaved()} to false, so even a shutdown mid-form
 * cannot write cosmetic entities into the world save. They never write
 * blocks or items, have no collision, and are discarded for every exit —
 * return, logout, death and dimension change.
 *
 * <p>The persisted siddhi visual switch hides the column only; the light
 * form itself, its cooldown, its deadline and its return effects are never
 * switched.
 */
final class StillUnbindVisuals {

    private StillUnbindVisuals() {}

    static final String TAG = "sf_still_unbind_mote";
    static final String OWNER_TAG = "sf_still_unbind_owner;";
    /** a bounded column: seven motes from ankle to crown of the missing body */
    static final int MOTES = 7;

    private static final Map<UUID, Column> ACTIVE = new HashMap<>();

    private static final class Column {
        ServerLevel level;
        final List<Display.ItemDisplay> motes = new ArrayList<>(MOTES);
        int age;
    }

    /** Starts the mote column for a newly-entered light form. */
    static void begin(ServerPlayer player, ServerLevel level) {
        end(player.getUUID());
        // the persisted siddhi switch hides only the column: the spectator
        // light form, deadline, cooldown and return are never switched
        if (!StillVisuals.on(player, StillVisuals.Visual.UNBIND)) {
            return;
        }
        Column column = new Column();
        column.level = level;
        for (int i = 0; i < MOTES; i++) {
            column.motes.add(spawnMote(player, level));
        }
        ACTIVE.put(player.getUUID(), column);
    }

    /** Moves the column with the drifting form. Called every tick while the
     *  unbind is active; also the re-spawn path after a relog or a dimension
     *  change, since a missing cosmetic must never end the ability itself. */
    static void tick(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!player.isAlive() || !(player.level() instanceof ServerLevel level)) {
            end(id);
            return;
        }
        if (!StillVisuals.on(player, StillVisuals.Visual.UNBIND)) {
            end(id);
            return;
        }
        Column column = ACTIVE.get(id);
        if (column == null) {
            begin(player, level);
            return;
        }
        if (column.level != level) {
            // the old motes vanish with the dimension they were spawned in
            discardAll(column);
            column.motes.clear();
            column.level = level;
            for (int i = 0; i < MOTES; i++) {
                column.motes.add(spawnMote(player, level));
            }
        }
        column.age++;
        for (int i = 0; i < column.motes.size(); i++) {
            Display.ItemDisplay mote = column.motes.get(i);
            if (mote == null || !mote.isAlive()) {
                mote = spawnMote(player, level);
                column.motes.set(i, mote);
            }
            follow(player, mote, i, column.age);
        }
    }

    /** Ends the mote column. Safe to call when none is active. */
    static void end(UUID player) {
        Column column = ACTIVE.remove(player);
        if (column != null) {
            discardAll(column);
        }
    }

    /** Promptly drops one keeper's live column when the persisted siddhi
     *  switch is hidden. */
    static void clearForSwitch(ServerPlayer player) {
        end(player.getUUID());
    }

    /** Discard every live column. */
    static void clearAll() {
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            end(id);
        }
    }

    /** Test hook: discard all cosmetic entities before wiping unbind state. */
    static void resetForTests() {
        clearAll();
    }

    private static void discardAll(Column column) {
        for (Display.ItemDisplay mote : column.motes) {
            if (mote != null) {
                mote.discard();
            }
        }
    }

    private static Display.ItemDisplay spawnMote(ServerPlayer player, ServerLevel level) {
        Display.ItemDisplay display = newDisplay(level);
        // item display spawn packets carry the entity position; never let a
        // fresh mote blink at the world origin before its first follow tick
        display.snapTo(player.getX(), player.getY() + 0.5, player.getZ());
        display.addTag(TAG);
        display.addTag(OWNER_TAG + player.getUUID());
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
        display.getSlot(0).set(new ItemStack(Items.END_ROD));
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        display.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        display.setViewRange(0.45f);
        display.setTransformation(new Transformation(new Vector3f(0.0f, -0.5f, 0.0f),
                new Quaternionf(), new Vector3f(0.16f, 0.16f, 0.16f),
                new Quaternionf()));
        return display;
    }

    /** Places one mote of the column: an even rise from ankle to crown with a
     *  small per-mote sway so the stack reads as drifting light. */
    private static void follow(ServerPlayer player, Display.ItemDisplay mote,
            int index, int age) {
        double phase = index * 1.7;
        double drift = Math.sin(age * 0.15 + phase) * 0.06;
        double sway = Math.cos(age * 0.11 + phase) * 0.06;
        double y = player.getY() + 0.25 + index * 0.28 + Math.sin(age * 0.09 + phase) * 0.02;
        mote.snapTo(player.getX() + drift, y, player.getZ() + sway, 0.0f, 0.0f);
    }

    /** test-visible live mote entities for one keeper, never another player's */
    static List<Display.ItemDisplay> motesForTest(UUID player) {
        Column column = ACTIVE.get(player);
        List<Display.ItemDisplay> out = new ArrayList<>();
        if (column == null) {
            return out;
        }
        for (Display.ItemDisplay mote : column.motes) {
            if (mote != null && mote.isAlive()) {
                out.add(mote);
            }
        }
        return out;
    }

    /** test-visible live mote count for one keeper */
    static int moteCount(UUID player) {
        return motesForTest(player).size();
    }
}
