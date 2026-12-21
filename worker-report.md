# Worker Report: Supreme Addon

## Summary of Work Ported
- **Core, Magical, and Gear Fabricators**: Implemented multiblock and electric variants for core, magical, and gear crafting (`SupremeFabricators.java`), handling grid matching, consumption, progress advancing, and inventory output.
- **Tech Machines & Card Generators**: Ported mob tech collection, tech mutation, robotic upgrades, and the card-based tech generator (`SupremeTech.java`), respecting upgrade tiers, probabilities, and card multipliers.
- **Quarries & Armor Mechanics**: Implemented tiered quarries (`SupremeMechanics.java`) depositing items into container blocks below, and set up armor piece effect application (resistence, speed, haste, etc.) when worn and unlocked.
- **Registry-Aware NBT Codec**: Extended `Electric.encodeStack`/`decodeStack` to use `RegistryOps` with `SlimefunItems.registryAccess` so complex custom items with enchantments round-trip correctly.
- **GameTests**: Added comprehensive behavioral GameTests in `SlimefunGameTest.java` covering quarries, collectors, mutations, robotic upgrades, generators, and fabricators.

## Upstream References
- `com.github.relativobr.supreme.machine.*`
- `com.github.relativobr.supreme.gear.*`
- `com.github.relativobr.supreme.generators.*`
- `com.github.relativobr.supreme.resource.*`

## Deviations
- Adapted Bukkit-specific schedulers and sound effects to server-side Fabric events and packets.
- Approximated custom inventory menus with NBT-backed `MachineContainer` and dispenser 3x3 grids.

## Test List
- `supremeQuarryRequiresSpaceBelow`
- `supremeMobCollectionAndMutation`
- `supremeRoboticUpgradeAndGenerator`
- `supremeCoreFabricators`
- `supremeMagicalAndGearFabricators`
- `supremeArmorSinglePiece`

## WIRING Section
No edits were made to shared startup files (`SlimefunMod.java`, `fabric.mod.json`, `slimefun.mixins.json`, `Mechanics.java`).
To wire Supreme mechanics into `Mechanics.java` or `SlimefunMod.java`:
- Register `SupremeMechanics.register()` during initialization.
