package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.BlockPlaceContext;

/**
 * Kalpa garden wonders (design 9.3): large, expensive, cosmetic set pieces
 * that can exist only inside the placer's consecrated sanctuary. A completed
 * Kalpa grants one slot; because placed wonders are tracked slimefun blocks
 * owned by the placer, breaking or exploding one automatically frees the slot.
 */
public final class StillWonders {

    private static boolean registered;

    private StillWonders() {}

    public static boolean isWonder(String sfId) {
        StillData.load();
        return sfId != null && StillData.wonderIds.contains(sfId);
    }

    /** Self-wired from StillPath; keeps this feature out of shared startup files. */
    public static synchronized void registerOnce() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(StillWonders::tick);
    }

    /** Placement gate called before vanilla consumes the wonder item. */
    public static boolean canPlace(ServerPlayer player, BlockPlaceContext context, String sfId) {
        if (!isWonder(sfId)) {
            return true;
        }
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        int slots = slots(storage, player);
        int used = usedSlots(storage, player.getUUID());
        if (used >= slots) {
            player.sendSystemMessage(Component.literal("§8The garden has no open wonder slot — complete another Kalpa."), true);
            return false;
        }
        if (!insideOwnSanctuary(player, context.getClickedPos(), storage)) {
            player.sendSystemMessage(Component.literal("§8A wonder must stand inside your consecrated sanctuary."), true);
            return false;
        }
        return true;
    }

    public static int slots(SlimefunStorage storage, ServerPlayer player) {
        var still = storage.still(player.getUUID());
        return Math.max(still.getIntOr("wonderSlots", 0), still.getIntOr("kalpa", 0));
    }

    /** Counts the player's placed wonders across every dimension. */
    public static int usedSlots(SlimefunStorage storage, java.util.UUID owner) {
        StillData.load();
        int used = 0;
        for (String id : StillData.wonderIds) {
            for (String key : storage.keysWithId(id)) {
                String[] parts = key.split(";");
                if (parts.length != 4) {
                    continue;
                }
                try {
                    String blockOwner = storage.blockOwner(parts[0], Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                    if (owner.toString().equals(blockOwner)) {
                        used++;
                    }
                } catch (NumberFormatException ignored) {
                    // malformed legacy keys cannot consume a slot
                }
            }
        }
        return used;
    }

    /** The placer's current consecrated seat defines the sanctuary bounds. */
    private static boolean insideOwnSanctuary(ServerPlayer player, BlockPos pos,
            SlimefunStorage storage) {
        var view = storage.still(player.getUUID());
        String seatKey = view.getStringOr("seat", "");
        if (seatKey.isEmpty()) {
            return false;
        }
        String dim = player.level().dimension().identifier().toString();
        BlockPos seat = StillSanctuary.parseKey(seatKey, dim);
        var seatState = storage.machineStateOrNull(seatKey);
        if (seat == null || seatState == null || !seatState.getBooleanOr("consecrated", false)) {
            return false;
        }
        int tier = seatState.getIntOr("tier", 0);
        var def = StillData.sanctuaries.get(tier);
        int radius = def != null ? def.radius() : 48;
        double dx = pos.getX() - seat.getX();
        double dz = pos.getZ() - seat.getZ();
        return dx * dx + dz * dz <= (radius + 0.5) * (radius + 0.5);
    }

    /** Placement bookkeeping; the slot itself is derived from the tracked block. */
    public static void onPlaced(ServerLevel level, BlockPos pos, String sfId) {
        if (!isWonder(sfId)) {
            return;
        }
        registerOnce();
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        var state = storage.machineState(key(level, pos));
        state.putBoolean("wonder", true);
        state.putLong("wonderPlacedAt", System.currentTimeMillis());
        storage.touchMachines();
    }

    /** Ambient motion, budgeted to nearby players and a handful of particles. */
    private static void tick(MinecraftServer server) {
        if ((server.overworld().getGameTime() % 20) != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Set<String> seen = new HashSet<>();
        StillData.load();
        for (String id : StillData.wonderIds) {
            for (String key : storage.keysWithId(id)) {
                if (!seen.add(key)) {
                    continue;
                }
                String[] parts = key.split(";");
                if (parts.length != 4) {
                    continue;
                }
                ServerLevel level;
                BlockPos pos;
                try {
                    level = server.getLevel(ResourceKey.create(Registries.DIMENSION,
                            Identifier.parse(parts[0])));
                    pos = new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[3]));
                } catch (RuntimeException e) {
                    continue;
                }
                if (level == null || level.players().stream()
                        .noneMatch(p -> p.blockPosition().distSqr(pos) <= 32.0 * 32.0)) {
                    continue;
                }
                ambient(level, pos, id);
            }
        }
    }

    private static void ambient(ServerLevel level, BlockPos pos, String id) {
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        var rng = level.getRandom();
        if ("STILL_WONDER_FLOATING_ISLAND".equals(id)) {
            for (int i = 0; i < 4; i++) {
                level.sendParticles(i % 2 == 0 ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.END_ROD,
                        cx + (rng.nextDouble() - 0.5) * 3.2, pos.getY() + 4.2 + rng.nextDouble() * 1.8,
                        cz + (rng.nextDouble() - 0.5) * 3.2,
                        1, 0, -0.015, 0, 0);
            }
        } else if ("STILL_WONDER_ORBITING_MOON".equals(id)) {
            // particle ephemeris: a slow luminous moon circling the armillary rig
            double angle = (level.getGameTime() % 3600) * Math.PI * 2 / 3600.0;
            double mx = cx + Math.cos(angle) * 2.2;
            double mz = cz + Math.sin(angle) * 2.2;
            double my = pos.getY() + 3.8 + Math.sin(angle * 2) * 0.35;
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 7;
                level.sendParticles(ParticleTypes.END_ROD,
                        mx + Math.cos(a) * 0.45, my + Math.sin(a * 2) * 0.18,
                        mz + Math.sin(a) * 0.45,
                        1, 0, 0, 0, 0);
            }
        } else if ("STILL_WONDER_UPWARD_WATERFALL".equals(id)) {
            for (int i = 0; i < 6; i++) {
                double phase = ((level.getGameTime() / 4.0 + i) % 6) / 6.0;
                level.sendParticles(ParticleTypes.SPLASH,
                        cx + (rng.nextDouble() - 0.5) * 0.5, pos.getY() + 0.5 + phase * 4.2,
                        cz + (rng.nextDouble() - 0.5) * 0.5,
                        1, 0.02, 0.08, 0.02, 0.01);
            }
            level.sendParticles(ParticleTypes.CLOUD, cx, pos.getY() + 4.8, cz,
                    2, 0.25, 0.05, 0.25, 0.005);
        }
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier().toString() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
