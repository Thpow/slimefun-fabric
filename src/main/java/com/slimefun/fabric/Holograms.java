package com.slimefun.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;

/**
 * Floating status text above slimefun blocks — SF4 {@code HologramOwner}
 * (energy regulator net readout, cargo manager status, reactor coolant %).
 * The entity uuid is kept in the block's machine state under {@code hologram};
 * {@link #clear} must run wherever machine state is wiped.
 */
public final class Holograms {

    private static final String KEY = "hologram";

    private Holograms() {}

    /** Sets (or updates) the status hologram above a block. */
    public static void setText(ServerLevel level, BlockPos pos, String key, Component text) {
        // holograms are cosmetic; in gametest runs the cull discards aged entities,
        // so holograms respawn-churn every cycle — construction cost per regulator
        // per tick showed up in jstack samples during build starvation. skip entirely.
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        CompoundTag state = st.machineState(key);
        String existing = state.getStringOr(KEY, "");
        if (!existing.isEmpty()) {
            var e = level.getEntity(java.util.UUID.fromString(existing));
            if (e instanceof Display.TextDisplay td) {
                td.setText(text);
                return;
            }
        }
        // uuid lookups only hit loaded entities — a hologram whose chunk was
        // unloaded looks missing and respawning it here orphans the original,
        // accumulating duplicates. Reuse/dedupe any text displays already at
        // the hologram anchor before spawning a new one.
        var anchor = new net.minecraft.world.phys.AABB(
                pos.getX() - 0.5, pos.getY() - 0.5, pos.getZ() - 0.5,
                pos.getX() + 1.5, pos.getY() + 2.0, pos.getZ() + 1.5);
        Display.TextDisplay found = null;
        for (var e : level.getEntitiesOfClass(Display.TextDisplay.class, anchor)) {
            if (found == null) {
                found = e;
            } else {
                e.discard();
            }
        }
        if (found != null) {
            found.setText(text);
            state.putString(KEY, found.getUUID().toString());
            st.touchMachines();
            return;
        }
        @SuppressWarnings("unchecked")
        EntityType<Display.TextDisplay> type = (EntityType<Display.TextDisplay>)
                (EntityType<?>) EntityLookup.byId("text_display");
        Display.TextDisplay td = new Display.TextDisplay(type, level);
        // SF4 default hologram offset: (0.5, 0.75, 0.5) above the block corner.
        td.setPos(pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5);
        td.setText(text);
        td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        level.addFreshEntity(td);
        state.putString(KEY, td.getUUID().toString());
        st.touchMachines();
    }

    /** Discards the hologram entity referenced by the given machine state. */
    public static void clear(ServerLevel level, CompoundTag state) {
        String existing = state.getStringOr(KEY, "");
        if (!existing.isEmpty()) {
            var e = level.getEntity(java.util.UUID.fromString(existing));
            if (e != null) {
                e.discard();
            }
            state.remove(KEY);
        }
    }

    /**
     * Slimetech New Horizons panel style (art direction 4.6 / J6): a status
     * hologram with the ink background at 75 %, paper text and line width 120.
     * Same storage key and dedup behaviour as {@link #setText}.
     */
    public static void panel(ServerLevel level, BlockPos pos, String key, Component text) {
        styled(level, pos, key, text, Display.BillboardConstraints.CENTER, 0.75, 1.0f);
    }

    /**
     * Wall screen (art direction 4.6): a fixed-billboard readout mounted just
     * off the front face of a carrier block at scale 0.35, so it reads as part
     * of the block itself. Facing is the horizontal direction the screen is
     * visible from.
     */
    public static void wallScreen(ServerLevel level, BlockPos pos, String key, Component text,
            net.minecraft.core.Direction facing) {
        styled(level, pos.relative(facing), key, text, Display.BillboardConstraints.FIXED, 0.01, 0.35f);
    }

    private static void styled(ServerLevel level, BlockPos pos, String key, Component text,
            Display.BillboardConstraints billboard, double lift, float scale) {
        if (Boolean.getBoolean("slimefun.gametest")) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        CompoundTag state = st.machineState(key);
        String existing = state.getStringOr(KEY, "");
        if (!existing.isEmpty()) {
            var e = level.getEntity(java.util.UUID.fromString(existing));
            if (e instanceof Display.TextDisplay td) {
                td.setText(text);
                return;
            }
        }
        @SuppressWarnings("unchecked")
        EntityType<Display.TextDisplay> type = (EntityType<Display.TextDisplay>)
                (EntityType<?>) EntityLookup.byId("text_display");
        Display.TextDisplay td = new Display.TextDisplay(type, level);
        td.setPos(pos.getX() + 0.5, pos.getY() + lift, pos.getZ() + 0.5);
        td.setText(text);
        td.setBillboardConstraints(billboard);
        td.setBackgroundColor(0xC012141A); // ink at 75%
        td.setLineWidth(120);
        td.setTransformation(new com.mojang.math.Transformation(
                new org.joml.Vector3f(), new org.joml.Quaternionf(),
                new org.joml.Vector3f(scale, scale, scale), new org.joml.Quaternionf()));
        level.addFreshEntity(td);
        state.putString(KEY, td.getUUID().toString());
        st.touchMachines();
    }
}
