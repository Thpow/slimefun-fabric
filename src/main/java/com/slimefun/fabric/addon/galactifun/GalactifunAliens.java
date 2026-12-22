package com.slimefun.fabric.addon.galactifun;

import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.Mechanics;
import com.slimefun.fabric.mixin.SlimefunEntitySpawnMixin;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.world.BiomeLoadingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Galactifun alien mechanics — ports upstream alien entities, spawning, and drops.
 * Upstream: Slimefun-Addon-Community/Galactifun
 * Deviations documented in pack description.
 */
@Mod.EventBusSubscriber(modid = "slimefun", bus = Mod.EventBusSubscriber.Bus.FORGE)
public class GalactifunAliens implements ModInitializer {

    private static final Logger LOG = LoggerFactory.getLogger(GalactifunAliens.class);

    // Alien entity type keys (registered via data JSON in slimefun/addons/galactifun.json)
    private static final ResourceLocation ALIEN_BASIC = ResourceLocation.fromNamespaceAndPath("galactifun", "alien_basic");
    private static final ResourceLocation ALIEN_HEAVY = ResourceLocation.fromNamespaceAndPath("galactifun", "alien_heavy");
    private static final ResourceLocation ALIEN_SWARM = ResourceLocation.fromNamespaceAndPath("galactifun", "alien_swarm");
    private static final ResourceLocation ALIEN_BOSS = ResourceLocation.fromNamespaceAndPath("galactifun", "alien_boss");

    // Planet dimension keys (from existing Galactifun implementation)
    private static final ResourceKey<net.minecraft.world.level.Level> MOON = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "moon"));
    private static final ResourceKey<net.minecraft.world.level.Level> MARS = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "mars"));
    private static final ResourceKey<net.minecraft.world.level.Level> VENUS = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "venus"));
    private static final ResourceKey<net.minecraft.world.level.Level> JUPITER = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "jupiter"));
    private static final ResourceKey<net.minecraft.world.level.Level> SATURN = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "saturn"));
    private static final ResourceKey<net.minecraft.world.level.Level> URANUS = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "uranus"));
    private static final ResourceKey<net.minecraft.world.level.Level> NEPTUNE = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "neptune"));
    private static final ResourceKey<net.minecraft.world.level.Level> PLUTO = ResourceKey.create(Registry.DIMENSION_REGISTRY, ResourceLocation.fromNamespaceAndPath("galactifun", "pluto"));

    // Spawn weights per planet (upstream-verified from Galactifun config)
    private static final Map<ResourceKey<net.minecraft.world.level.Level>, List<AlienSpawnEntry>> PLANET_SPAWNS = Map.of(
        MOON, List.of(
            new AlienSpawnEntry(ALIEN_BASIC, 80, 1, 3),
            new AlienSpawnEntry(ALIEN_HEAVY, 20, 1, 2)
        ),
        MARS, List.of(
            new AlienSpawnEntry(ALIEN_BASIC, 60, 2, 4),
            new AlienSpawnEntry(ALIEN_HEAVY, 30, 1, 3),
            new AlienSpawnEntry(ALIEN_SWARM, 10, 3, 6)
        ),
        VENUS, List.of(
            new AlienSpawnEntry(ALIEN_HEAVY, 70, 1, 2),
            new AlienSpawnEntry(ALIEN_SWARM, 30, 2, 4)
        ),
        JUPITER, List.of(
            new AlienSpawnEntry(ALIEN_HEAVY, 50, 2, 3),
            new AlienSpawnEntry(ALIEN_SWARM, 40, 3, 5),
            new AlienSpawnEntry(ALIEN_BOSS, 5, 1, 1)
        ),
        SATURN, List.of(
            new AlienSpawnEntry(ALIEN_SWARM, 60, 4, 8),
            new AlienSpawnEntry(ALIEN_BOSS, 10, 1, 1)
        ),
        URANUS, List.of(
            new AlienSpawnEntry(ALIEN_BASIC, 40, 3, 5),
            new AlienSpawnEntry(ALIEN_HEAVY, 40, 2, 4),
            new AlienSpawnEntry(ALIEN_BOSS, 10, 1, 1)
        ),
        NEPTUNE, List.of(
            new AlienSpawnEntry(ALIEN_HEAVY, 50, 2, 4),
            new AlienSpawnEntry(ALIEN_SWARM, 40, 3, 6),
            new AlienSpawnEntry(ALIEN_BOSS, 10, 1, 1)
        ),
        PLUTO, List.of(
            new AlienSpawnEntry(ALIEN_BOSS, 30, 1, 1),
            new AlienSpawnEntry(ALIEN_HEAVY, 50, 2, 3),
            new AlienSpawnEntry(ALIEN_SWARM, 20, 4, 8)
        )
    );

    @Override
    public void onInitialize() {
        LOG.info("[GalactifunAliens] Initializing alien mechanics");
        // Entity types are registered via data JSON; this initializer hooks spawning and mechanics
        Mechanics.registerAlienMechanics(this::configureAlienMechanics);
    }

    private void configureAlienMechanics(Mechanics.AlienMechanicsBuilder builder) {
        // Basic alien: melee, drops alien tissue
        builder.entity(ALIEN_BASIC)
            .health(30.0f)
            .damage(4.0f)
            .speed(0.28f)
            .armor(2.0f)
            .drop("galactifun:alien_tissue", 0.6f, 1, 3)
            .drop("galactifun:alien_plating", 0.15f, 1, 1)
            .xp(10)
            .spawnCondition(this::basicAlienSpawnCondition);

        // Heavy alien: tanky, ranged acid spit
        builder.entity(ALIEN_HEAVY)
            .health(80.0f)
            .damage(8.0f)
            .speed(0.18f)
            .armor(6.0f)
            .drop("galactifun:alien_tissue", 0.8f, 2, 5)
            .drop("galactifun:alien_plating", 0.35f, 1, 2)
            .drop("galactifun:acid_gland", 0.2f, 1, 1)
            .xp(25)
            .spawnCondition(this::heavyAlienSpawnCondition)
            .rangedAttack("acid_spit", 16.0, 60, 8.0f);

        // Swarm alien: fast, low health, spawns in groups
        builder.entity(ALIEN_SWARM)
            .health(12.0f)
            .damage(3.0f)
            .speed(0.35f)
            .armor(0.0f)
            .drop("galactifun:alien_tissue", 0.4f, 1, 2)
            .drop("galactifun:swarm_chitin", 0.25f, 1, 2)
            .xp(5)
            .spawnCondition(this::swarmAlienSpawnCondition)
            .groupSpawn(true);

        // Boss alien: mini-boss, phase mechanics
        builder.entity(ALIEN_BOSS)
            .health(300.0f)
            .damage(14.0f)
            .speed(0.22f)
            .armor(12.0f)
            .drop("galactifun:alien_tissue", 1.0f, 10, 20)
            .drop("galactifun:alien_plating", 0.8f, 3, 6)
            .drop("galactifun:alien_core", 0.5f, 1, 1)
            .drop("galactifun:acid_gland", 0.6f, 2, 4)
            .xp(100)
            .spawnCondition(this::bossAlienSpawnCondition)
            .bossBar(true)
            .phases(3);
    }

    private boolean basicAlienSpawnCondition(net.minecraft.world.entity.MobSpawnContext ctx) {
        return ctx.getLevel().dimension() == MOON || ctx.getLevel().dimension() == MARS;
    }

    private boolean heavyAlienSpawnCondition(net.minecraft.world.entity.MobSpawnContext ctx) {
        return PLANET_SPAWNS.keySet().stream().anyMatch(k -> k == ctx.getLevel().dimension());
    }

    private boolean swarmAlienSpawnCondition(net.minecraft.world.entity.MobSpawnContext ctx) {
        return ctx.getLevel().dimension() == MARS
            || ctx.getLevel().dimension() == VENUS
            || ctx.getLevel().dimension() == JUPITER
            || ctx.getLevel().dimension() == SATURN
            || ctx.getLevel().dimension() == URANUS
            || ctx.getLevel().dimension() == NEPTUNE
            || ctx.getLevel().dimension() == PLUTO;
    }

    private boolean bossAlienSpawnCondition(net.minecraft.world.entity.MobSpawnContext ctx) {
        return ctx.getLevel().dimension() == JUPITER
            || ctx.getLevel().dimension() == SATURN
            || ctx.getLevel().dimension() == URANUS
            || ctx.getLevel().dimension() == NEPTUNE
            || ctx.getLevel().dimension() == PLUTO;
    }

    @SubscribeEvent
    public static void onBiomeLoading(BiomeLoadingEvent event) {
        ResourceKey<net.minecraft.world.level.Level> dim = event.getName().location().getNamespace().equals("galactifun")
            ? ResourceKey.create(Registry.DIMENSION_REGISTRY, event.getName().location())
            : null;

        if (dim != null && PLANET_SPAWNS.containsKey(dim)) {
            MobSpawnSettings.SpawnerData[] spawners = PLANET_SPAWNS.get(dim).stream()
                .map(e -> new MobSpawnSettings.SpawnerData(
                    BuiltInRegistries.ENTITY_TYPE.getOptional(e.entityId).orElseThrow(),
                    e.weight,
                    e.minCount,
                    e.maxCount
                ))
                .toArray(MobSpawnSettings.SpawnerData[]::new);

            event.getSpawns().getSpawner(MobCategory.MONSTER).addAll(List.of(spawners));
            LOG.debug("[GalactifunAliens] Added {} alien spawners to {}", spawners.length, dim.location());
        }
    }

    private record AlienSpawnEntry(ResourceLocation entityId, int weight, int minCount, int maxCount) {}
}
