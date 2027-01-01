package com.slimefun.fabric.horizons;

import com.google.gson.JsonObject;
import com.slimefun.fabric.SlimefunStorage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Classic multiblock dressing (art direction 4.5): when a
 * {@code crafting/Machines} multiblock craft succeeds, the shared
 * {@code multiblock_craft} timeline fires at the dispenser core in the
 * machine's discipline accent colour, and machines opted in via the
 * fx.json {@code multiblock} section receive a display-rig accent on
 * first use. All of it is data: machine -> discipline/rig mapping,
 * cooldown and timeline name live in fx.json, the rigs in rigs.json.
 *
 * <p>Spam-clicking is budget-bounded by a per-core cooldown (default
 * 16 ticks) kept in memory only; the timelines themselves stay inside
 * the fx.json particle budgets enforced by DataLint.
 */
public final class MultiblockFx {

    private static final Map<String, Integer> LAST_FIRE = new HashMap<>();

    private MultiblockFx() {
    }

    private static JsonObject section() {
        JsonObject root = FxTimeline.data();
        return root.has("multiblock") ? root.getAsJsonObject("multiblock") : null;
    }

    /** Test hook: the machine -> discipline/rig mapping, or null. */
    public static JsonObject machineEntry(String machineName) {
        JsonObject section = section();
        if (section == null || !section.has("machines")) {
            return null;
        }
        JsonObject machines = section.getAsJsonObject("machines");
        return machines.has(machineName) ? machines.getAsJsonObject(machineName) : null;
    }

    /**
     * Dresses one successful craft: discipline-coloured timeline at the
     * core plus the opt-in rig accent on first use. Cheap no-op for
     * machines without a data entry and inside the cooldown window.
     */
    public static void crafted(String machineName, ServerLevel level, BlockPos corePos) {
        JsonObject entry = machineEntry(machineName);
        if (entry == null) {
            return;
        }
        JsonObject section = section();
        int cooldown = section.has("cooldown") ? section.get("cooldown").getAsInt() : 16;
        String key = level.dimension().identifier() + ";" + corePos.getX() + ";"
                + corePos.getY() + ";" + corePos.getZ();
        int tick = level.getServer().getTickCount();
        Integer last = LAST_FIRE.get(key);
        if (last == null || tick - last >= cooldown) {
            LAST_FIRE.put(key, tick);
            String discipline = entry.has("discipline") ? entry.get("discipline").getAsString() : "works";
            String hex = Palette.disciplines().getOrDefault(discipline, "#FFFFFF");
            int rgb = Integer.parseInt(hex.substring(1), 16);
            String timeline = section.has("timeline") ? section.get("timeline").getAsString()
                    : "multiblock_craft";
            FxTimeline.start(level, Vec3.atBottomCenterOf(corePos), timeline,
                    Map.of("colour", (double) rgb));
            SnhSounds.play(level, corePos, "craft_complete." + discipline);
        }
        if (entry.has("rig")) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            CompoundTag state = storage.machineStateOrNull(key);
            String rigName = entry.get("rig").getAsString();
            // a dispenser rebuilt into a different multiblock must trade its
            // sigil: the core is shared vanilla, so the recorded rig — not the
            // block — decides which machine the accent belongs to
            String recorded = state != null ? state.getStringOr(Rigs.KEY, "") : "";
            if (!rigName.equals(recorded)) {
                Rigs.retarget(level, corePos, rigName);
            }
        }
    }

    /** Test hook: ticks since the core last fired, or -1 when never. */
    public static int ticksSinceFire(ServerLevel level, BlockPos corePos) {
        String key = level.dimension().identifier() + ";" + corePos.getX() + ";"
                + corePos.getY() + ";" + corePos.getZ();
        Integer last = LAST_FIRE.get(key);
        return last == null ? -1 : level.getServer().getTickCount() - last;
    }
}
