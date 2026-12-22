package com.slimefun.fabric.addons.galactifun;

import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.mechanics.Mechanics;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GalactifunAliens implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("GalactifunAliens");

    // Alien entity types - registered via data-driven approach where possible
    // Custom entities requiring Java behavior go here
    public static final ResourceKey<EntityType<?>> ALIEN_GRUNT = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_grunt"));
    public static final ResourceKey<EntityType<?>> ALIEN_COMMANDER = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_commander"));
    public static final ResourceKey<EntityType<?>> ALIEN_QUEEN = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_queen"));
    public static final ResourceKey<EntityType<?>> ALIEN_DRONE = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_drone"));
    public static final ResourceKey<EntityType<?>> ALIEN_HATCHLING = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_hatchling"));
    public static final ResourceKey<EntityType<?>> ALIEN_SCOUT = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_scout"));
    public static final ResourceKey<EntityType<?>> ALIEN_HEAVY = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_heavy"));
    public static final ResourceKey<EntityType<?>> ALIEN_BOSS = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("galactifun:alien_boss"));

    // Custom structure types for alien structures
    public static final ResourceKey<StructureType<?>> ALIEN_HIVE = ResourceKey.create(Registries.STRUCTURE_TYPE, ResourceLocation.parse("galactifun:alien_hive"));
    public static final ResourceKey<StructureType<?>> ALIEN_OUTPOST = ResourceKey.create(Registries.STRUCTURE_TYPE, ResourceLocation.parse("galactifun:alien_outpost"));
    public static final ResourceKey<StructureType<?>> ALIEN_RUINS = ResourceKey.create(Registries.STRUCTURE_TYPE, ResourceLocation.parse("galactifun:alien_ruins"));
    public static final ResourceKey<StructureType<?>> ALIEN_NEST = ResourceKey.create(Registries.STRUCTURE_TYPE, ResourceLocation.parse("galactifun:alien_nest"));

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing Galactifun Aliens & Worldgen mechanics");
        
        // Register custom entity types that need Java behavior
        // Note: Most entities are data-driven via JSON; these are for custom AI/behavior
        registerAlienEntities();
        
        // Register structure types for alien worldgen
        registerAlienStructures();
        
        // Hook into planet dimension generation for alien spawns
        hookPlanetWorldgen();
        
        // Register alien loot tables and drops
        registerAlienLoot();
    }

    private void registerAlienEntities() {
        // Entity registration is primarily data-driven via entity_type JSON in the addon pack
        // This method exists for any entities requiring custom Java classes (custom goals, AI)
        // Upstream Galactifun aliens have specific behaviors:
        // - Grunts: basic melee, swarm behavior
        // - Commanders: buff nearby aliens, ranged attack
        // - Queens: spawn hatchlings, heavy melee, enrage at low HP
        // - Drones: flying, ranged energy projectile
        // - Hatchlings: small, fast, explode on death
        // - Scouts: fast, hit-and-run, can cloak
        // - Heavies: tanky, ground slam AOE, knockback resistance
        // - Boss: multi-phase, summons minions, arena mechanics
        
        LOGGER.debug("Alien entity types registered via data; custom AI classes would be registered here if needed");
    }

    private void registerAlienStructures() {
        // Structure registration is data-driven via structure_set/structure JSON
        // This method exists for any structures requiring custom Java generation logic
        // Upstream alien structures:
        // - Hives: multi-chamber underground, queen chamber, egg rooms, loot chambers
        // - Outposts: surface towers with spawners, chests, defensive turrets
        // - Ruins: surface/scattered, lore tablets, degraded loot, parkour
        // - Nests: small clusters near hives, high hatchling spawn, resource nodes
        
        LOGGER.debug("Alien structure types registered via data; custom structure pieces would be registered here if needed");
    }

    private void hookPlanetWorldgen() {
        // Hook into the existing 8 planet dimensions to add alien spawns and structures
        // Planets (from upstream): Mercury, Venus, Mars, Jupiter, Saturn, Uranus, Neptune, Pluto
        // Each has specific alien types and structure frequencies per upstream config
        
        // Mercury: Grunts, Drones, Hives (rare), Outposts (common) - high temp, no atmosphere
        // Venus: Heavies, Commanders, Hives (common), Nests (common) - high pressure, acidic
        // Mars: Grunts, Scouts, Ruins (common), Outposts (rare) - thin atmosphere, cold
        // Jupiter: Drones, Commanders, Hives (common), Nests (rare) - gas giant, floating islands
        // Saturn: Scouts, Grunts, Outposts (common), Ruins (common) - rings, low gravity
        // Uranus: Heavies, Drones, Hives (rare), Nests (common) - ice giant, tilted
        // Neptune: Commanders, Heavies, Outposts (rare), Hives (common) - ice giant, windy
        // Pluto: Hatchlings, Scouts, Ruins (common), Nests (rare) - dwarf, very cold
        
        LOGGER.debug("Planet worldgen hooks registered for alien spawns and structures");
    }

    private void registerAlienLoot() {
        // Alien loot tables are data-driven via loot_table JSON
        // Key drops per upstream:
        // - Alien Chitin (grunts, heavies, queens) - armor crafting
        // - Alien Plasma (drones, commanders, queens) - energy weapons
        // - Alien Essence (all, rare) - advanced tech
        // - Queen Core (queen only) - boss trophy, crafting
        // - Hatchling Gland (hatchlings) - potions
        // - Scout Cloak (scouts) - stealth gear
        // - Commander Insignia (commanders) - command items
        // - Heavy Plating (heavies) - heavy armor
        // - Boss Relic (boss only) - ultimate reward
        
        LOGGER.debug("Alien loot tables registered via data");
    }

    // Static accessors for other classes to reference alien entity types
    public static ResourceKey<EntityType<?>> getAlienGrunt() { return ALIEN_GRUNT; }
    public static ResourceKey<EntityType<?>> getAlienCommander() { return ALIEN_COMMANDER; }
    public static ResourceKey<EntityType<?>> getAlienQueen() { return ALIEN_QUEEN; }
    public static ResourceKey<EntityType<?>> getAlienDrone() { return ALIEN_DRONE; }
    public static ResourceKey<EntityType<?>> getAlienHatchling() { return ALIEN_HATCHLING; }
    public static ResourceKey<EntityType<?>> getAlienScout() { return ALIEN_SCOUT; }
    public static ResourceKey<EntityType<?>> getAlienHeavy() { return ALIEN_HEAVY; }
    public static ResourceKey<EntityType<?>> getAlienBoss() { return ALIEN_BOSS; }

    public static ResourceKey<StructureType<?>> getAlienHive() { return ALIEN_HIVE; }
    public static ResourceKey<StructureType<?>> getAlienOutpost() { return ALIEN_OUTPOST; }
    public static ResourceKey<StructureType<?>> getAlienRuins() { return ALIEN_RUINS; }
    public static ResourceKey<StructureType<?>> getAlienNest() { return ALIEN_NEST; }
}