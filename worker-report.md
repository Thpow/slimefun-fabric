# Galactifun planetary machinery slice

## Ported

- Added source-verified 6x6 assembly patterns for rocket tiers, both rocket engines, ion engine, nose cone, life-support module, fusion reactor, diamond-anvil cell, and stargate ring. The book cycles read-only recipe previews; matching patterns consume the powered table's stored 2048 J and produce the item. Contents return on menu close.
- Added validated `assembly6` key/pattern data. `DataLint` checks all output/ingredient identifiers, six rows and columns, and pattern symbols.
- Added Oxygen Filler behavior that consumes one oxygen gas canister per oxygen unit and updates the chest suit's visible oxygen lore. Full suits move to output.
- Added powered Electrolyzer split and Chemical Reactor reverse synthesis over the shared recipe definitions, with 10-second operations, count-aware matching, atomic output capacity checks, and persistent progress.
- Tests: `galactifunAssemblyRocket`, `galactifunOxygenFiller`, and `galactifunCanisterCycle` exercise previews, energy gating, full-suit handling, gas/bucket conversions, output blocking, stoichiometry and fuel consumption.

## Upstream references

- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/items/AssemblyTable.java`: 6x6 input surface, energy-gated crafting, book recipe viewer, and 2048-J charge reset.
- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/BaseItems.java`: oxygen filler capacity/energy/speed, Electrolyzer and reactor recipes, and 6x6 rocket, fusion, atmospheric harvester and machine definitions (notably lines 557-580, 688-731).
- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/items/OxygenFiller.java`: energy gating, suit oxygen increment, and completed-item output.
- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/items/Electrolyzer.java`: split recipes and default 512 capacity, 128 energy consumption, speed 1.
- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/items/AtmosphericHarvester.java`: planet atmosphere output composition and pressure weighting.
- `../upstream/galactifun/src/main/java/io/github/addoncommunity/galactifun/base/BaseMats.java`: assembly material patterns and output-first assembly helper.

## Deviations

- The Assembly Table's book provides exact patterns because this pack's existing guide recipes are only 3x3 thumbnails. This port includes the listed patterns above; other upstream assembly material patterns are not yet represented.
- Per the requested port behavior, Oxygen Filler consumes supplied oxygen gas rather than using upstream's planet/sealed-area eligibility rule. It increments one oxygen unit per powered machine tick.
- Upstream's `MachineBlock.addRecipe(output, inputs...)` semantics make Chemical Reactor recipes reverse transformations of Electrolyzer outputs. Existing data recipe previews are retained; runtime synthesis uses the verified inverse direction.
- Atmospheric Harvester remains the existing catalyst-block implementation: it does not implement upstream planet atmosphere selection, pressure weighting, or gas composition. No unsupported planetary gas behavior was invented.
- Gas canisters are the upstream gas items; there is no separate empty-canister mechanic in the inspected upstream source.

## Verification

- `java -version`: 25.0.2.
- `./gradlew compileJava compileGametestJava --no-daemon` — passed.
- `./gradlew build --no-daemon` — passed; 73/73 GameTests, including DataLint, passed.

## WIRING

The scope excludes `electric/Electric.java`, so the two hooks below are required to activate the new menu and machine tick implementations through the production dispatcher:

1. In `Electric.register()`'s `UseBlockCallback` branch for registered electric machines (around the `MachineMenu.open(...)` call), dispatch `GF_ASSEMBLY_TABLE` to `GalactifunAssembly.open(player, key, title)` before the standard menu call.
2. In `Electric.tickMachine(...)`, before generic recipe matching, if `GalactifunMachines.handles(id)`, return `GalactifunMachines.tick(storage, pos, id)`.

The machine helper returns `true` only when the powered tick should be billed. Assembly stores a full 2048-J charge through its powered tick; crafting atomically spends it. The assembly book/menu will not be reachable in production until hook 1 is applied, and Oxygen Filler/reactor/electrolyzer will not tick until hook 2 is applied.
