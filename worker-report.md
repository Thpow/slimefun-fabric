# Worker Report: Galactifun World Slice (w16)

## Overview
Ported Galactifun world-generation refinements and the full Stargate system:

- **Stargates** (`GalactifunStargate.java`): 15-ring layout verification, 23 End Gateway
  portal cells, hex address generation (`gfsgAddress`), 9-slot controller menu (slots 3/4/5),
  destination travel with east-side exit rerouting, `locked` break protection.
- **Planetary material passes** (`GalactifunWorld.java`): moon (andesite/2% gold ore interior,
  2-block light-gray concrete powder top), mars (terracotta/10% iron ore below y15 interior,
  4-block red sand top), venus (blackstone/basalt/yellow terracotta y-bands), io
  (blackstone above y75, yellow terracotta below), titan (stone/coal ore interior, biome noise
  surface selection incl. carbon spikes), europa/enceladus flat ice layers (bedrock y0,
  packed ice through y30, ice/blue ice through y60), earth-orbit void clearing.
  All passes also clear terrain below the y=0 bedrock layer (upstream worlds start at y=1).
- **Populators**: mars exposed ancient debris (1%) + packed-ice squares (50%), venus/io
  volcano vents (117/115 minY) + lava lakes (y<75), titan fungus trees + laserite ore veins
  (redstone ore base) + water lakes (y<58), enceladus cryovolcano structure paste / water
  pocket (3%), earth-orbit asteroid/comet spheres + iron blocks (10%), fallen satellite
  relics (0.5%) on all non-orbit alien worlds.
- **Block mappings**: breaking worldgen blocks in alien worlds drops slimefun items
  (moon dust/rock/cheese, mars dust/rock/fallen meteor/dry ice, titan dry ice/methane ice/
  laserite, venus sulfur/ventstone, io sulfur). Player-placed blocks are exempt via
  `TinkerPlacedBlocks` (upstream `removePlacedBlock` semantics).

## Upstream References
- `io.github.addoncommunity.galactifun.base.items.StargateController` / `StargateRing`
- `io.github.addoncommunity.galactifun.api.worlds.populators.relics.FallenSatellitePopulator`
- `io.github.addoncommunity.galactifun.api.worlds.populators.{Lake,Ore,Volcano}Populator`
- `io.github.addoncommunity.galactifun.api.worlds.{AlienWorld,SimpleAlienWorld,FlatWorld}`
- `io.github.addoncommunity.galactifun.base.universe.{Mars,Venus,jupiter.Io,saturn.Titan,
  earth.TheMoon,earth.EarthOrbit,jupiter.Europa,saturn.Enceladus}`
- `io.github.addoncommunity.galactifun.core.managers.WorldManager#onBreak`
- `cryovolcano.gs` structure file (byte-verified x-major paste order)

## Deviations
- Terrain shape comes from the integrator's patched-overworld noise settings, so upstream's
  simplex height functions, moon craters, and mars cave carving are not reproduced; only the
  material composition passes are applied on top.
- Upstream's enceladus cryovolcano populator is commented out upstream; this port enables it
  deliberately (documented improvement) so the sole `.gs` structure content exists in-game.
- All worldgen writes are constrained to the generating chunk (Fabric has no Bukkit
  `LimitedRegion` spillover); satellite wings exactly on a chunk edge can clip.
- Upstream explosion/explosive-pick conversion of mapped blocks needs the integrator-owned
  shared explosion pipeline; `GalactifunWorld.mappedDropId(Level, BlockState)` is exposed
  for that purpose.
- Bukkit's sequential per-chunk `Random` is replaced by deterministic per-position hashing
  for material probabilities (same distributions, decorrelated positions).

## Test List
- `galactifunWorldSatellitePlacesRelics` (pre-existing)
- `galactifunWorldSatelliteSecondWingRollIsIndependent`
- `galactifunWorldMappingsAndTitanBiomeThresholds`
- `galactifunWorldVolcanoVentAndLakeColumn`
- `galactifunWorldCryovolcanoPastesStructure`
- `galactifunWorldFlatLayersAndMoonMaterials`
- `galactifunWorldLaseriteOreVein`
- `galactifunWorldSphereAndMappedBreak`
- `galactifunStargateActivatesAndDeactivates`, `galactifunStargateDestinationReroutesToEastExit` (pre-existing)

## Wiring Section
To wire the new mechanics into the integrator's startup/event listeners (without modifying shared files):
1. Register `GalactifunStargate.register()` inside `SlimefunMod.onInitialize()` (or via addon init).
2. Register `GalactifunWorld.register()` — hooks `ServerChunkEvents.CHUNK_GENERATE` (planet
   refinement dispatch keyed off `slimefun:` dimension ids) and `PlayerBlockBreakEvents.BEFORE`
   (block mappings).
3. Explosion conversion (optional parity): in the shared explosion pipeline, use
   `GalactifunWorld.mappedDropId(level, state)` + `SlimefunItems.stack(id)` to replace drops
   of mapped blocks, mirroring upstream `WorldManager#handleExplosion`.
