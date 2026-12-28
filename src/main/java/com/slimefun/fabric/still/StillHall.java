package com.slimefun.fabric.still;

import com.slimefun.fabric.Holograms;
import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Server-wide Hall of Stillness (design 9.3). The leaderboard is derived from
 * the authoritative per-player Still records instead of duplicated prestige
 * rows, and every consecrated Empty Seat projects it as a hologram.
 */
public final class StillHall {

    public record Entry(String name, int kalpa, long insightTotal) {}

    private StillHall() {}

    /** Highest Kalpa first, then lifetime Insight as the tiebreak. */
    public static List<Entry> leaderboard(SlimefunStorage storage) {
        List<Entry> out = new ArrayList<>();
        var all = storage.allStill();
        for (String key : all.keySet()) {
            var still = all.getCompoundOrEmpty(key);
            int kalpa = still.getIntOr("kalpa", 0);
            if (kalpa <= 0) {
                continue;
            }
            out.add(new Entry(still.getStringOr("name", "Unknown keeper"), kalpa,
                    still.getLongOr("insightTotal", 0)));
        }
        out.sort(Comparator.comparingInt(Entry::kalpa).reversed()
                .thenComparing(Comparator.comparingLong(Entry::insightTotal).reversed())
                .thenComparing(Entry::name));
        return out;
    }

    public static Component leaderboardText(SlimefunStorage storage) {
        StringBuilder text = new StringBuilder("§6Hall of Stillness");
        List<Entry> entries = leaderboard(storage);
        if (entries.isEmpty()) {
            text.append("\n§8No Kalpa has yet been completed");
        } else {
            int shown = Math.min(8, entries.size());
            for (int i = 0; i < shown; i++) {
                Entry entry = entries.get(i);
                text.append('\n').append("§f").append(entry.name())
                        .append(" §7— Kalpa ").append(entry.kalpa());
            }
        }
        return Component.literal(text.toString());
    }

    /** Refresh the Hall projection above every tracked Empty Seat. */
    public static void updateHolograms(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Component text = leaderboardText(storage);
        for (String key : storage.keysWithId("STILL_EMPTY_SEAT")) {
            String[] parts = key.split(";");
            if (parts.length != 4) {
                continue;
            }
            ServerLevel level;
            try {
                level = server.getLevel(ResourceKey.create(Registries.DIMENSION,
                        Identifier.parse(parts[0])));
            } catch (RuntimeException e) {
                continue;
            }
            if (level == null) {
                continue;
            }
            try {
                BlockPos pos = new BlockPos(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                Holograms.panel(level, pos.above(2), key, text);
            } catch (NumberFormatException e) {
                // malformed legacy keys are ignored rather than breaking the ritual
            }
        }
    }
}
