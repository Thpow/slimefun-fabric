# Worker Report: FoxyMachines Entities, Bosses & Big Structures

## Overview
Ported the remaining core gameplay mechanics for **FoxyMachines**:
1. **Custom Mobs & Bosses**: Pixie, Pixie Queen, Helldog, Headless Horseman, and Ridden Skeleton Horse composed from vanilla entities (Vex, Wolf, Skeleton) with custom names, attributes, custom death drop handlers (`PIXIE_QUEEN_HEART`, `PIXIE_DUST`, etc.), and drop clear logic.
2. **Sacrificial Altar Ritual**: Entity deaths (Rabbits, Wither Skeletons, Foxes, Magma Cubes, Parrots, Players) occurring near a sacrificial altar (polished blackstone pressure plate associated with soul torch and altar blocks) drop themed addon items (`CURSED_RABBIT_PAW`, `HUMAN_SKULL`, `UNHOLY_WITHER_SKELETON_BONE`, `POLAR_FOX_HIDE`, `MAGMA_ESSENCE`, `PARROT_FEATHER`, `BLOOD`) with soul fire particle effects.
3. **Forcefield Dome**: 32-block radius protective barrier shell (`ForcefieldDome`) driven by electric network power state and right-click activation/deactivation.
4. **Chunk Loaders**: Placeable chunk loader machines (`ChunkLoader`) that force-load chunks upon placement and un-force-load / clear storage data upon breaking.

## Upstream References
- Upstream source: `../upstream/foxymachines`
- Key files referenced:
  - `me.gallowsdove.foxymachines.abstracts.CustomMob` & `CustomBoss`
  - `me.gallowsdove.foxymachines.implementation.mobs.*` (Pixie, PixieQueen, Helldog, HeadlessHorseman, RiddenSkeletonHorse)
  - `me.gallowsdove.foxymachines.listeners.SacrificialAltarListener`
  - `me.gallowsdove.foxymachines.implementation.machines.ForcefieldDome`
  - `me.gallowsdove.foxymachines.implementation.machines.ChunkLoader`

## Deviations
- Custom mobs/bosses are composed from vanilla entity types (Vex, Wolf, Skeleton) with custom names, attributes, and drop hooks due to vanilla-client server-side port constraints.
- Forcefield dome manages barrier block shells and respects electric power network state.
- Chunk loader utilizes Fabric chunk force-loading and Slimefun storage state cleanup.

## Test List
Behavioral GameTests added in `SlimefunGameTest.java`:
- `foxymobAltarRitualDropsItem`
- `foxymobChunkLoaderBreakClearsData`
- `foxymobCustomMobPixieQueenDeath`

## WIRING
Add the following lines to `SlimefunMod.java` (e.g., alongside `new FoxyMachinesMechanics().onInitialize();`):
```java
new FoxyMobs().onInitialize();
new FoxyAltar().onInitialize();
new FoxyDome().onInitialize();
new FoxyChunk().onInitialize();
```
