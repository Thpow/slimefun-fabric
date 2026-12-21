package com.slimefun.fabric;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;

/** Upstream 32-block forcefield shell, driven by the electric machine's powered state. */
public final class FoxyDome implements ModInitializer {

    private static final String ITEM_ID = "FORCEFIELD_DOME";
    private static final int RADIUS = 32;
    private static final Map<UUID, String> BREAKING = new HashMap<>();

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            BlockPos pos = hit.getBlockPos();
            if (level.isClientSide() || !ITEM_ID.equals(SlimefunBlocks.idAt(level, pos))) {
                return InteractionResult.PASS;
            }
            String key = positionKey(level, pos);
            var storage = SlimefunStorage.get(level.getServer());
            var state = storage.machineState(key);
            if (state.getLongOr("foxy_cooldown", 0) > level.getGameTime()) {
                player.sendSystemMessage(Component.literal(
                        "You must wait at least 10 seconds before activating the dome again."));
                return InteractionResult.FAIL;
            }
            if (!state.getBooleanOr("foxy_active", false)
                    && !state.getBooleanOr("powered", false)) {
                player.sendSystemMessage(Component.literal("You don't have enough energy."));
                return InteractionResult.FAIL;
            }
            setActive((ServerLevel) level, pos, !state.getBooleanOr("foxy_active", false));
            state.putLong("foxy_cooldown", level.getGameTime() + 200);
            storage.touchMachines();
            return InteractionResult.SUCCESS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel) {
                for (Map.Entry<String, String> entry : SlimefunStorage.get(level.getServer()).blockMap().entrySet()) {
                    if (ITEM_ID.equals(entry.getValue())) {
                        Position dome = parse(level.getServer(), entry.getKey());
                        if (dome != null && active(dome.level(), dome.pos()) && onShell(dome.pos(), pos)) {
                            return false;
                        }
                    }
                }
            }
            if (ITEM_ID.equals(SlimefunBlocks.idAt(level, pos))) {
                BREAKING.put(player.getUUID(), positionKey(level, pos));
                if (level instanceof ServerLevel serverLevel) {
                    setActive(serverLevel, pos, false);
                }
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!Addons.isEnabled("foxymachines") || server.getTickCount() % 20 != 0) {
                return;
            }
            SlimefunStorage storage = SlimefunStorage.get(server);
            for (Map.Entry<String, String> entry : storage.blockMap().entrySet()) {
                if (!ITEM_ID.equals(entry.getValue())) {
                    continue;
                }
                Position dome = parse(server, entry.getKey());
                if (dome != null && active(dome.level(), dome.pos())
                        && !storage.machineState(entry.getKey()).getBooleanOr("powered", false)) {
                    setActive(dome.level(), dome.pos(), false);
                }
            }
        });
    }

    public static void setActive(ServerLevel level, BlockPos center, boolean active) {
        String key = positionKey(level, center);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -RADIUS, -RADIUS),
                center.offset(RADIUS, RADIUS, RADIUS))) {
            if (!onShell(center, pos)) {
                continue;
            }
            if (active && (level.getBlockState(pos).isAir()
                    || level.getBlockState(pos).is(Blocks.WATER)
                    || level.getBlockState(pos).is(Blocks.LAVA))) {
                level.setBlockAndUpdate(pos, Blocks.BARRIER.defaultBlockState());
            } else if (!active && level.getBlockState(pos).is(Blocks.BARRIER)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        storage.machineState(key).putBoolean("foxy_active", active);
        storage.touchMachines();
    }

    public static boolean active(ServerLevel level, BlockPos pos) {
        return SlimefunStorage.get(level.getServer()).machineState(positionKey(level, pos))
                .getBooleanOr("foxy_active", false);
    }

    public static boolean onShell(BlockPos center, BlockPos pos) {
        double distance = center.distSqr(pos);
        return distance >= (RADIUS - 1L) * (RADIUS - 1L)
                && distance <= (long) RADIUS * RADIUS;
    }

    private record Position(ServerLevel level, BlockPos pos) {}

    private static Position parse(net.minecraft.server.MinecraftServer server, String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) return null;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(parts[0])) {
                try {
                    return new Position(level, new BlockPos(Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static String positionKey(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
