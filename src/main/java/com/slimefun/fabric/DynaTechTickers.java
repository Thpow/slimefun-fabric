package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * DynaTech block-effect tickers (upstream AbstractElectricTicker machines):
 * - WeatherController: a sunflower/lilac/creeper-head catalyst item in the machine
 *   inventory (not consumed) drives clear/rain/thunder weather, 1200-tick duration
 *   per activation, energy per activation (upstream WeatherController.tick).
 * - AntigravityBubble: players within 16 blocks are granted flight while in range
 *   (upstream AntigravityBubble.tick); flight is revoked when they leave.
 * - BarbedWire: whitelisted hostile mobs within range are pushed away from the
 *   block (upstream BarbedWire.tick; entity whitelist config flattened to the
 *   vanilla hostile set).
 */
public final class DynaTechTickers implements ModInitializer {

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            var storage = SlimefunStorage.get(server);
            for (String key : storage.keysWithId("DYNATECH_WEATHER_CONTROLLER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickWeather(server, storage, key);
            }
            for (String key : storage.keysWithId("DYNATECH_ANTIGRAVITY_BUBBLE")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickBubble(server, storage, key);
            }
            for (String key : storage.keysWithId("DYNATECH_BARBED_WIRE")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickBarbed(server, storage, key);
            }
            for (String key : storage.keysWithId("DYNATECH_POTION_SPRINKLER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickSprinkler(server, storage, key);
            }
            for (String key : storage.keysWithId("DYNATECH_WIRELESS_CHARGER")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickWirelessCharger(server, storage, key);
            }
        });
    }

    private static ServerLevel levelOf(net.minecraft.server.MinecraftServer server, String key) {
        String[] p = key.split(";");
        if (p.length != 4) return null;
        var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.Identifier.parse(p[0])));
        return level instanceof ServerLevel sl ? sl : null;
    }

    private static BlockPos posOf(String key) {
        String[] p = key.split(";");
        return new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    private static void tickWeather(net.minecraft.server.MinecraftServer server,
            SlimefunStorage storage, String key) {
        ServerLevel level = levelOf(server, key);
        if (level == null || !level.hasChunkAt(posOf(key))) return;
        if (storage.charge(key) < 128) return;
        var state = storage.machineState(key);
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) continue;
            var weather = level.getWeatherData();
            if (stack.is(Items.SUNFLOWER) && (weather.isRaining() || weather.isThundering())) {
                weather.setClearWeatherTime(1200);
                weather.setRaining(false);
                weather.setThundering(false);
                storage.setCharge(key, storage.charge(key) - 128);
                return;
            }
            if (stack.is(Items.LILAC) && !weather.isRaining()) {
                weather.setClearWeatherTime(0);
                weather.setRaining(true);
                weather.setThundering(false);
                weather.setRainTime(1200);
                storage.setCharge(key, storage.charge(key) - 128);
                return;
            }
            if (stack.is(Items.CREEPER_HEAD) && !weather.isThundering()) {
                weather.setClearWeatherTime(0);
                weather.setRaining(true);
                weather.setThundering(true);
                weather.setRainTime(1200);
                weather.setThunderTime(1200);
                storage.setCharge(key, storage.charge(key) - 128);
                return;
            }
        }
    }

    private static void tickBubble(net.minecraft.server.MinecraftServer server,
            SlimefunStorage storage, String key) {
        ServerLevel level = levelOf(server, key);
        if (level == null) return;
        BlockPos pos = posOf(key);
        if (!level.hasChunkAt(pos)) return;
        var state = storage.machineState(key);
        String granted = state.getStringOr("bubble_players", "");
        java.util.Set<String> now = new java.util.HashSet<>();
        if (storage.charge(key) >= 16) {
            AABB box = new AABB(pos).inflate(16);
            for (Player p : level.getEntitiesOfClass(Player.class, box)) {
                now.add(p.getStringUUID());
                if (!p.getAbilities().mayfly && !p.isCreative() && !p.isSpectator()) {
                    p.getAbilities().mayfly = true;
                    p.onUpdateAbilities();
                }
            }
        }
        for (String uuidStr : granted.split(",")) {
            if (uuidStr.isEmpty() || now.contains(uuidStr)) continue;
            var uuid = java.util.UUID.fromString(uuidStr);
            Player p = server.getPlayerList().getPlayer(uuid);
            if (p != null && !p.isCreative() && !p.isSpectator()) {
                p.getAbilities().mayfly = false;
                p.getAbilities().flying = false;
                p.fallDistance = 0;
                p.onUpdateAbilities();
            }
        }
        state.putString("bubble_players", String.join(",", now));
    }

    private static void tickBarbed(net.minecraft.server.MinecraftServer server,
            SlimefunStorage storage, String key) {
        ServerLevel level = levelOf(server, key);
        if (level == null) return;
        BlockPos pos = posOf(key);
        if (!level.hasChunkAt(pos)) return;
        if (storage.charge(key) < 8) return;
        AABB box = new AABB(pos).inflate(4);
        boolean pushed = false;
        for (var mob : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, box)) {
            var dir = mob.position().subtract(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5).normalize().scale(1.5);
            mob.setDeltaMovement(dir);
            pushed = true;
        }
        if (pushed) storage.setCharge(key, storage.charge(key) - 8);
    }

    /** Upstream PotionSprinkler: a potion item in the machine (not consumed) applies its
     *  base effect to each living entity within 10 blocks exactly once per machine. */
    private static void tickSprinkler(net.minecraft.server.MinecraftServer server,
            SlimefunStorage storage, String key) {
        ServerLevel level = levelOf(server, key);
        if (level == null) return;
        BlockPos pos = posOf(key);
        if (!level.hasChunkAt(pos)) return;
        if (storage.charge(key) < 64) return;
        var state = storage.machineState(key);
        net.minecraft.nbt.ListTag inv = state.getListOrEmpty("in");
        net.minecraft.world.item.alchemy.PotionContents contents = null;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(inv.getCompoundOrEmpty(i));
            if (stack.is(Items.POTION)) {
                contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
                break;
            }
        }
        if (contents == null) return;
        String applied = state.getStringOr("sprinkler_done", "");
        java.util.Set<String> done = new java.util.HashSet<>(java.util.Arrays.asList(applied.split(",")));
        boolean any = false;
        AABB box = new AABB(pos).inflate(10);
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
            String id = entity.getStringUUID();
            if (done.contains(id)) continue;
            for (var effect : contents.getAllEffects()) {
                entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect));
            }
            done.add(id);
            any = true;
        }
        if (any) {
            storage.setCharge(key, storage.charge(key) - 64);
            state.putString("sprinkler_done", String.join(",", done));
        }
    }

    /** Upstream WirelessCharger: recharges slimefun rechargeable items in player
     *  inventories within 10 blocks, machine energy cost per item per tick. */
    private static void tickWirelessCharger(net.minecraft.server.MinecraftServer server,
            SlimefunStorage storage, String key) {
        ServerLevel level = levelOf(server, key);
        if (level == null) return;
        BlockPos pos = posOf(key);
        if (!level.hasChunkAt(pos)) return;
        if (storage.charge(key) < 16) return;
        AABB box = new AABB(pos).inflate(16);
        for (Player p : level.getEntitiesOfClass(Player.class, box)) {
            for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
                ItemStack stack = p.getInventory().getItem(slot);
                if (stack.isEmpty()) continue;
                float capacity = ItemCharge.capacityOf(stack);
                if (capacity <= 0) continue;
                if (ItemCharge.getCharge(stack) < capacity && storage.charge(key) >= 16) {
                    storage.setCharge(key, storage.charge(key) - 16);
                    ItemCharge.addCharge(stack, 16);
                }
            }
        }
    }
}
