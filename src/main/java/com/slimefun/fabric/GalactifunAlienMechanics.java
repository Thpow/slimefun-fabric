package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Server-side vanilla-mob implementation of Galactifun's alien species. */
public final class GalactifunAlienMechanics {
    private static final int MAX_ALIENS_PER_PLAYER = 4;
    private static final List<Species> VENUS = List.of(
            species("FIRESTORM", "Firestorm", "blaze", 40, 10, Light.ANY, 0),
            species("SKYWHALE", "Skywhale", "phantom", 100, 3, Light.BRIGHT, 100));
    private static final List<Species> MARS = List.of(
            species("MARTIAN", "§4Martian", "zombie_villager", 32, 1, Light.ANY, 0));
    private static final List<Species> MOON = List.of(
            species("MUTANT_CREEPER", "Mutant Creeper", "creeper", 40, 5, Light.DARK, 0));
    private static final List<Species> TITAN = List.of(
            species("LEECH", "§eLeech", "silverfish", 10, 1, Light.DARK, 0),
            species("TITAN", "Titan", "illusioner", 32, 5, Light.DARK, 0),
            species("TITAN_KING", "Titan King", "illusioner", 300, .1, Light.DARK, 0),
            species("SKYWHALE", "§fSkywhale", "phantom", 100, 3, Light.BRIGHT, 100));

    enum Light { ANY, DARK, BRIGHT }
    record Species(String id, String name, String entity, double health,
            double chance, Light light, int heightOffset) {}
    private GalactifunAlienMechanics() {}

    private static Species species(String id, String name, String entity, double health,
            double chance, Light light, int heightOffset) {
        return new Species(id, name, entity, health, chance, light, heightOffset);
    }

    /** Call once per 100 ticks per dimension from the Galactifun space tick loop. */
    public static void tick(ServerLevel level) {
        List<Species> roster = speciesFor(level.dimension().identifier().toString());
        if (!roster.isEmpty() && !level.players().isEmpty()) {
            tickWorld(level, roster, MAX_ALIENS_PER_PLAYER, level.getRandom());
        }
    }

    static List<Species> speciesFor(String dimension) {
        return switch (dimension) {
            case "slimefun:venus" -> VENUS;
            case "slimefun:mars" -> MARS;
            case "slimefun:the_moon" -> MOON;
            case "slimefun:titan" -> TITAN;
            default -> List.of();
        };
    }

    /** Direct spawn-loop path for GameTests; dimensions need not be datapack-loaded. */
    static int tickWorld(ServerLevel level, List<Species> roster, int capPerPlayer,
            net.minecraft.util.RandomSource random) {
        if (level.players().isEmpty()) return 0;
        List<Species> shuffled = new ArrayList<>(roster);
        Collections.shuffle(shuffled, new java.util.Random(random.nextLong()));
        int cap = level.players().size() * capPerPlayer;
        int count = alienCount(level), addedTotal = 0;
        for (Species entry : shuffled) {
            if (count >= cap) break;
            int added = attemptSpawn(level, entry, random, cap - count);
            count += added;
            addedTotal += added;
        }
        return addedTotal;
    }

    static int alienCount(ServerLevel level) {
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Mob mob && mob.getCustomName() != null
                    && isAlienName(mob.getCustomName().getString())) count++;
        }
        return count;
    }

    static int attemptSpawn(ServerLevel level, Species species,
            net.minecraft.util.RandomSource random, int remaining) {
        int spawned = 0;
        if (remaining <= 0) return 0;
        List<LevelChunk> chunks = new ArrayList<>();
        for (var player : level.players()) {
            int pcx = player.chunkPosition().x(), pcz = player.chunkPosition().z();
            for (int cx = pcx - 8; cx <= pcx + 8; cx++) {
                for (int cz = pcz - 8; cz <= pcz + 8; cz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk != null && !chunks.contains(chunk)) chunks.add(chunk);
                }
            }
        }
        for (LevelChunk chunk : chunks) {
                int cx = chunk.getPos().x(), cz = chunk.getPos().z();
                if (spawned >= remaining || random.nextDouble() * 100 > species.chance()) continue;
                int x = (cx << 4) + random.nextInt(16), z = (cz << 4) + random.nextInt(16);
                BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        new BlockPos(x, level.getMinY(), z));
                int light = level.getBrightness(LightLayer.BLOCK, pos);
                if (!level.getBlockState(pos).isAir() || !lightAllowed(species.light(), light)) continue;
                var type = BuiltInRegistries.ENTITY_TYPE.getValue(
                        net.minecraft.resources.Identifier.withDefaultNamespace(species.entity()));
                Entity created = type.create(level, EntitySpawnReason.NATURAL);
                if (!(created instanceof Mob mob)) continue;
                mob.setPos(x + .5, pos.getY() + species.heightOffset(), z + .5);
                var health = mob.getAttribute(Attributes.MAX_HEALTH);
                if (health != null) {
                    health.setBaseValue(species.health());
                    mob.setHealth((float) species.health());
                }
                mob.setCustomName(Component.literal(species.name()));
                mob.setCustomNameVisible(true);
                // Upstream Alien#spawn uses removeWhenFarAway(true), so aliens
                // follow vanilla despawn rules once players leave the area.
                if (species.id().equals("SKYWHALE") && mob instanceof net.minecraft.world.entity.monster.Phantom phantom) {
                    phantom.setPhantomSize(100);
                }
                if (level.addFreshEntity(mob)) spawned++;
            }
        return spawned;
    }

    private static boolean lightAllowed(Light rule, int light) {
        return rule == Light.ANY || (rule == Light.DARK ? light <= 7 : light > 7);
    }

    private static boolean isAlienName(String name) {
        for (List<Species> roster : List.of(VENUS, MARS, MOON, TITAN)) {
            for (Species species : roster) {
                if (species.name().equals(name)) return true;
            }
        }
        return false;
    }
}
