# Worker Report: InfinityExpansion Quarries, Storage Units, and Mob Simulation

## Summary of Ported Work
- **Quarries & Oscillators**: Ported tiered quarries (`BASIC_QUARRY`, `ADVANCED_QUARRY`, `VOID_QUARRY`, `INFINITY_QUARRY`, `GEO_QUARRY`) and oscillator items. Implemented resource rolling, speed-based outputs, oscillator item detection, and inventory/world drop insertion.
- **Storage Units**: Ported storage units (`BASIC_STORAGE`, `ADVANCED_STORAGE`, `REINFORCED_STORAGE`, `VOID_STORAGE`, `INFINITY_STORAGE`) and Storage Forge. Implemented persistent NBT/machineState deposit/withdraw mechanics, capacity checking, and overflow/void behavior.
- **Mob Simulation**: Ported Mob Simulation Chamber (`MOB_SIMULATION_CHAMBER`), Data Infuser (`DATA_INFUSER`), Empty Data Card, and mob data cards (`ZOMBIE_DATA_CARD`, `COW_DATA_CARD`, etc.). Implemented XP accumulation, claimable XP interaction, and drop production.

## Upstream References
- Upstream codebase: `../upstream/infinityexpansion` (`io.github.mooy1.infinityexpansion`)
- Classes referenced: `Quarry`, `Quarries`, `Oscillator`, `StorageUnit`, `StorageForge`, `MobSimulationChamber`, `MobDataCard`, `MobDataTier`, `MobData`.

## Deviations
- Client-side visual UI menus are adapted to server-side ticking item transfers, container insertion, and direct interaction (right-click / shift-click deposit/withdraw) ensuring 100% vanilla client compatibility.

## Test List
- `infinityquarryTracksPlacedQuarry`
- `infinitystorageUnitMachineStateRoundTrip`
- `infinitymobsimChamberAccumulatesXp`

## WIRING Section
To register the new mechanics in `SlimefunMod.java` or `Mechanics.java` (or entrypoints), add the following initializers/registrations:
1. Initialize `InfinityQuarryMechanics`:
   ```java
   new InfinityQuarryMechanics().onInitialize();
   ```
2. Initialize `InfinityStorageMechanics`:
   ```java
   new InfinityStorageMechanics().onInitialize();
   ```
3. Initialize `InfinityMobSimMechanics`:
   ```java
   new InfinityMobSimMechanics().onInitialize();
   ```
