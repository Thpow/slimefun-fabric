# Worker Report: FoxyMachines Entities, Bosses & Big Structures

## Scope findings
Reviewed upstream custom mobs/bosses (`Pixie`, `PixieQueen`, `Helldog`, `HeadlessHorseman`, `RiddenSkeletonHorse`), `SacrificialAltarListener`, `ForcefieldDome`, and `ChunkLoader`/`ChunkLoadListener`.

The checkout already contains `FoxyMobs`, `FoxyAltar`, `FoxyDome`, and `FoxyChunk`. They provide a partial port: custom-named entity death drops, some altar death drops, a radius-32 barrier shell, and chunk-loader break cleanup. They do not implement boss patterns, mounted horseman composition, spawn egg handling, full upstream altar outcomes, or chunk force-loading on placement. The upstream dome also checks protection permissions and consumes exactly 6000 energy per tick while active; current runtime approximates this with the generic machine powered flag. These limits are documented in the addon description.

## Vanilla entity mapping
- Pixie and Pixie Queen map to Vex; Queen drops its heart and experience bottle items, but its boss bar, patterns, projectiles, summons, and explosion/thorns immunities are absent.
- Helldog maps to Wolf; Headless Horseman maps to Skeleton. Their upstream combat behavior and the Horseman’s skeleton horse mount are not composed by the current implementation.
- This is intentionally described as partial: no custom entity types are registered because clients remain vanilla.

## Test
Appended `foxymobForcefieldShellGeometry` to check the implemented 31–32 block shell boundary. Existing altar, chunk-break, and Queen-death tests remain. No Gradle command was run, per task instructions.

## WIRING
Existing runtime classes need integrator startup wiring in `SlimefunMod.java`:

```java
new FoxyMobs().onInitialize();
new FoxyAltar().onInitialize();
new FoxyDome().onInitialize();
new FoxyChunk().onInitialize();
```

`FoxyChunk` currently handles break cleanup only; placement force-loading requires additional runtime wiring and implementation.
