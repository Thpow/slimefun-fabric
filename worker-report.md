# Worker Report: Galactifun Aliens Slice

## What was ported
- **Species Roster & Upstream Stats**: Ported all 7 alien species from upstream Galactifun (`Firestorm`, `MutantCreeper`, `MoonCow`, `Martian`, `Leech`, `Skywhale`, `Titan`, `TitanKing`) with their respective upstream health values, spawn chances, light level rules, and height offsets.
- **Spawn Engine**: Implemented `GalactifunAlienMechanics` handling per-chunk spawn rolls around players, per-player mob caps (`max-per-player`), light level restrictions, persistent attribute overrides (max health), custom names, and specialized boss/mob behaviors (e.g., phantom sizing for Skywhale, creeper lightning/thunder for Mutant Creeper).
- **Dimension Routing**: Mapped species rosters to their respective planetary dimensions (`slimefun:venus`, `slimefun:mars`, `slimefun:the_moon`, `slimefun:titan`).

## Upstream File References
- `io/github/addoncommunity/galactifun/api/aliens/Alien.java`
- `io/github/addoncommunity/galactifun/api/worlds/AlienWorld.java`
- `io/github/addoncommunity/galactifun/base/BaseAlien.java`
- `io/github/addoncommunity/galactifun/base/aliens/*`

## Deviations
- Ported as vanilla mob classes with attribute overrides, custom names, and behavior flags (following the vanilla-client rule without client-side custom entity packets).
- World generation and custom AI pathfinders are approximated via standard server-side mob spawn loops and attribute management.

## Test List
- `galactifunAlienRostersAndMechanics`: Validates dimension-specific species rosters for Venus, Mars, The Moon, Titan, and Earth.

## WIRING
To integrate `GalactifunAlienMechanics` into the global tick loop (in `GalactifunSpace.java` or `SlimefunMod.java`):
```java
// Inside ServerTickEvents.END_SERVER_TICK:
GalactifunAlienMechanics.tick(serverLevel);
```
