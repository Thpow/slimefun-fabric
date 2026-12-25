package com.slimefun.fabric.addons;

import com.slimefun.fabric.GalactifunSpace;
import com.slimefun.fabric.SlimefunStorage;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ClayTechPlanets {
    public record Planet(ResourceKey<Level> dimension, String name, Item icon, int distance,
            boolean habitable, boolean cold, int gravityDivisor, int harm) {
        int fuelTo(Planet target) {
            return 25 + Math.abs(distance - target.distance);
        }
    }

    public static final Planet EARTH = new Planet(Level.OVERWORLD, "Earth", Items.GRASS_BLOCK, 0, true, false, 1, 0);
    public static final Planet MOON = new Planet(key("claytech_moon"), "CMoon", Items.GLAZED_TERRACOTTA.gray(),
            100, false, true, 3, 1);
    public static final Planet MARS = new Planet(key("claytech_mars"), "CMars", Items.GLAZED_TERRACOTTA.yellow(),
            100, true, false, 1, 0);
    static final List<Planet> PLANETS = List.of(EARTH, MOON, MARS);
    private static final Map<ServerPlayer, Map<Holder<MobEffect>, MobEffectInstance>> GRAVITY = new WeakHashMap<>();
    private static final int GRAVITY_DURATION = 25;

    private ClayTechPlanets() {}

    private static ResourceKey<Level> key(String path) {
        return ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("slimefun", path));
    }

    static Planet forLevel(Level level) {
        for (Planet planet : PLANETS) {
            if (planet.dimension().equals(level.dimension())) {
                return planet;
            }
        }
        return null;
    }

    static void register() {
        ClayTechChunkGenerator.register();
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (MOON.dimension().equals(level.dimension())) {
                populateMoon(level, chunk);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GRAVITY.entrySet().removeIf(entry -> {
                var player = entry.getKey();
                if (player.isRemoved() || !MOON.dimension().equals(player.level().dimension())) {
                    removeGravity(player, entry.getValue());
                    return true;
                }
                return false;
            });
            long now = server.getTickCount();
            if (now % 20 != 0) {
                return;
            }
            var moon = server.getLevel(MOON.dimension());
            if (moon != null) {
                for (var player : moon.players()) {
                    tickPlayer(player, MOON, now);
                }
            }
        });
    }

    public static void tickPlayer(ServerPlayer player, Planet planet, long now) {
        if (planet.gravityDivisor() != 1 && player.isAlive()) {
            int amplifier = planet.gravityDivisor() - 1;
            applyGravity(player, MobEffects.JUMP_BOOST, amplifier);
            applyGravity(player, MobEffects.SLOW_FALLING, amplifier);
        } else {
            var effects = GRAVITY.remove(player);
            if (effects != null) removeGravity(player, effects);
        }
        var mode = player.gameMode.getGameModeForPlayer();
        if (planet.habitable() || !player.isAlive() || mode == GameType.CREATIVE || mode == GameType.SPECTATOR
                || GalactifunSpace.oxygenSealedAt(player.level().getServer(),
                        player.level().dimension().identifier().toString(), player.getBlockX(), player.getBlockY(),
                        player.getBlockZ())) {
            ClayTechOxygen.resetDrain(player);
        } else {
            ClayTechOxygen.tickMoon(player, now, planet.harm());
        }
    }

    private static void applyGravity(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
        var previous = player.getEffect(effect);
        var gravity = new MobEffectInstance(effect, GRAVITY_DURATION, amplifier, false, false, false);
        if (player.addEffect(gravity) && previous == null) {
            GRAVITY.computeIfAbsent(player, ignored -> new HashMap<>()).put(effect, player.getEffect(effect));
        }
    }

    private static void removeGravity(ServerPlayer player, Map<Holder<MobEffect>, MobEffectInstance> effects) {
        effects.forEach((type, owned) -> {
            if (player.getEffect(type) == owned && owned.getDuration() <= GRAVITY_DURATION
                    && !owned.isInfiniteDuration() && !owned.isVisible()) {
                player.removeEffect(type);
            }
        });
    }

    private static void populateMoon(ServerLevel level, LevelChunk chunk) {
        var random = RandomSource.create(level.getSeed() ^ chunk.getPos().pack());
        vein(level, chunk, random, 3 + random.nextInt(2), 3, 6, 1, 100, Blocks.IRON_BLOCK, "CT_CLAY_FUSION_ORE");
        vein(level, chunk, random, 8 + random.nextInt(3), 12, 18, 1, 100, Blocks.COAL_ORE, null);
        vein(level, chunk, random, 5 + random.nextInt(4), 5, 8, 1, 100, Blocks.GOLD_BLOCK, "CT_COPPER_ORE");
        vein(level, chunk, random, 2 + random.nextInt(2), 3, 5, 1, 100, Blocks.DIAMOND_ORE, null);
        vein(level, chunk, random, 1, 3, 6, 21, 30, Blocks.GRANITE, "CT_KREEP_ROCK");
    }

    private static void vein(ServerLevel level, LevelChunk chunk, RandomSource random, int tries, int minSize,
            int maxSize, int bottom, int top, Block ore, String id) {
        var chunkPos = chunk.getPos();
        var storage = SlimefunStorage.get(level.getServer());
        String dimension = level.dimension().identifier().toString();
        for (int attempt = 0; attempt < tries; attempt++) {
            int x = chunkPos.getMinBlockX() + 1 + random.nextInt(14);
            int z = chunkPos.getMinBlockZ() + 1 + random.nextInt(14);
            int y = bottom + random.nextInt(top - bottom + 1);
            int size = minSize + random.nextInt(maxSize - minSize + 1);
            for (int i = 0, placed = 0; i < size * 3 && placed < size; i++) {
                var pos = new BlockPos(x + random.nextInt(3) - 1,
                        Math.clamp(y + random.nextInt(3) - 1, bottom, top), z + random.nextInt(3) - 1);
                if (chunk.getBlockState(pos).is(Blocks.STONE)) {
                    chunk.setBlockState(pos, ore.defaultBlockState(), 0);
                    if (id != null) {
                        storage.putBlock(dimension, pos.getX(), pos.getY(), pos.getZ(), id);
                    }
                    placed++;
                }
            }
        }
    }
}
