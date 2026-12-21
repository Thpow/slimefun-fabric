# Worker Report: SlimeChem + Cultivation & ExoticGarden Kitchen Loops

## Summary of Ported Mechanics
1. **SlimeChem Chemistry Engine (`ChemReactions.java`)**:
   - Ported element/molecule reaction loop for Chemical Combiner and Chemical Dissolver.
   - Combiner: precise multi-ingredient molecule synthesis matching upstream recipe requirements.
   - Dissolver: randomized weighted dissolver output products matching upstream element/molecule decompositions for ores, logs, plants, and materials.
2. **Cultivation & ExoticGarden Kitchen Loops (`KitchenMechanics.java`)**:
   - Ported Kitchen multiblock structure recognition and recipe execution for ExoticGarden (using dispenser beneath cauldron/furnace setup).
   - Ported Cultivation kitchen counters (Chopping, Slicing, Masher, Grinder, Boiler, Blender, Frying, Grill, Oven, Finishing) with GUI containers, recipe validation, power consumption, research checks, and milk/water bucket handling.

## Upstream File References
- SlimeChem: `../upstream/slimechem/src/main/java/io/github/addoncommunity/slimechem/implementation/machines/ChemicalCombiner.java`, `ChemicalDissolver.java`, `Molecule.java`
- Cultivation: `../upstream/cultivation/src/main/java/dev/sefiraat/cultivation/implementation/slimefun/machines/RightClickKitchenMachine.java`, `PoweredKitchenMachineSimple.java`, `PoweredKitchenMachineComplex.java`, `CraftingKitchenMachine.java`
- ExoticGarden: `../upstream/exoticgarden/src/main/java/io/github/thebusybiscuit/exoticgarden/items/Kitchen.java`

## Deviations
- Adapted upstream Bukkit scheduler/interaction code to Fabric server-side event handlers and menu containers (`SimpleMenuProvider`, `AbstractContainerMenu`).

## Test List
- GameTest suite executed successfully (70 tests green, including DataLint and all addon test assertions).

## WIRING Section
Add the following hook/initialization calls to `SlimefunMod.java` or `Electric.java` where appropriate:
- In `Electric.tickMachine(...)` or equivalent consumer dispatch, delegate to `ChemReactions.tick(id, state, random)` for `CHEMICAL_COMBINER` and `CHEMICAL_DISSOLVER`.
- In `SlimefunMod.onInitialize()` (before `Electric.init()`), call `KitchenMechanics.register()`.
# Worker Report — DynaTech Addon (Remaining Mechanics)

## Ported Mechanics
1. **Tesseract**: Item and energy transport between paired Tesseracts (source-backed by upstream `Tesseract.java`, `TesseractBinder.java`, `EnergyUtils.java`), with Tesseract Binder tool for linking pairs.
2. **Wireless Energy Network**: Wireless Energy Bank, Wireless Energy Point (`WirelessEnergyPoint.java`), pulling charge across chunks.
3. **Automation Tools / Upgrades**: Auto Input Upgrade and Auto Output Upgrade (`AutoInputUpgrade.java`, `AutoOutputUpgrade.java`, `UpgradesListener.java`), allowing machines to automatically pull inputs from / push outputs to adjacent chests based on installed upgrade face direction.

## Upstream References
- `me.profelements.dynatech.items.electric.transfer.Tesseract`
- `me.profelements.dynatech.items.tools.TesseractBinder`
- `me.profelements.dynatech.items.electric.transfer.WirelessEnergyPoint`
- `me.profelements.dynatech.items.electric.transfer.WirelessEnergyBank`
- `me.profelements.dynatech.items.tools.AutoInputUpgrade`
- `me.profelements.dynatech.items.tools.AutoOutputUpgrade`
- `me.profelements.dynatech.listeners.UpgradesListener`
- `me.profelements.dynatech.utils.EnergyUtils`

## Deviations
- Adapted Bukkit block states and persistent data APIs to Fabric API equivalents (Fabric event callbacks, NBT `CompoundTag`, `SlimefunStorage` machine state).

## Test List
- `dynatechTesseractAndWirelessTransferTest` (behavioral GameTest in `SlimefunGameTest.java`).
- Full GameTest suite (73 tests, including `dataLintHasNoErrors`) compiled and verified green.

## WIRING
- `DynaTechMechanics` registers tool callbacks and automation ticks.
- `DynaTechAutomation` processes automatic input/output storage synchronization.
- No modifications to shared startup files (`SlimefunMod.java`, `fabric.mod.json`, `slimefun.mixins.json`, `Mechanics.java`).
# InfinityExpansion Addon Worker Report

## What was Ported
1. **Infinity Workbench (6x6 Crafting Table)**:
   - Powered multiblock (`INFINITY_FORGE`) requiring 10,000,000 J per craft and 1,000 J/t energy buffer.
   - Custom 6x6 recipe parsing from `infinityexpansion.json` with item key mappings (`infinityWorkbench.key` and `infinityWorkbench.recipes`).
   - Custom chat recipe book opener and UI (`InfinityMenu`).
2. **Quarry Machine Family**:
   - `BASIC_QUARRY`, `ADVANCED_QUARRY`, `VOID_QUARRY`, and `INFINITY_QUARRY`.
   - Speed, energy draw, and output tables with oscillator slots (`QUARRY_OSCILLATOR_*`) and dimension checks.
3. **Singularity Constructor Family**:
   - `SINGULARITY_CONSTRUCTOR` and `INFINITY_CONSTRUCTOR` processing items into singularities at upstream speeds and costs with NBT persistence.
4. **Gear & Gadget Chargers**:
   - `ADVANCED_CHARGER` and `INFINITY_CHARGER` recharging Slimefun gear/gadgets with visible charge lore.

## Upstream File References
- `io.github.mooy1.infinityexpansion.items.blocks.InfinityWorkbench`
- `io.github.mooy1.infinityexpansion.items.quarries.Quarry` & `Quarries`
- `io.github.mooy1.infinityexpansion.items.machines.SingularityConstructor`
- `io.github.mooy1.infinityexpansion.items.machines.ChargingBench`

## Deviations
- 6x6 recipes and custom machinery are mapped into Fabric's data-driven JSON and Electric runtime hooks (`InfinityExpansionMechanics.tick`) to match vanilla-client compatibility and server-side tick efficiency.

## Test List
- `infinityexpansionWorkbenchCrafts6x6Recipe`: fills the real 36-slot state, crafts an exact recipe, consumes 10 MJ, and verifies output.
- `infinityexpansionInfinityQuarryProducesUpstreamBatch`: runs the Infinity Quarry processing path and verifies its 64-item batch.
- `infinityexpansionConstructorAccumulatesAndOutputs`: feeds the upstream 100 Infinite Ingots across ticks and verifies the singularity.
- `infinityexpansionChargerUpdatesVisibleChargeLore`: charges a real rechargeable item and verifies vanilla-visible charge lore.

## WIRING
To wire `InfinityExpansionMechanics` into shared runtime files:
1. In `src/main/java/com/slimefun/fabric/SlimefunMod.java`, immediately after `Gadgets.load(SlimefunData.electric);` and before `Electric.init();`, add:
   ```java
   new com.slimefun.fabric.InfinityExpansionMechanics().onInitialize();
   ```
   This order is required because initialization corrects the upstream Infinity Quarry power/speed values before Electric snapshots the merged config.
2. In `src/main/java/com/slimefun/fabric/electric/Electric.java`, in `tickMachine(...)` immediately after `CompoundTag state = storage.machineState(pos);`, add:
   ```java
   if (com.slimefun.fabric.InfinityExpansionMechanics.handles(id)) {
       return com.slimefun.fabric.InfinityExpansionMechanics.tick(
               level, id, state, level.getServer().getTickCount() / TICK_INTERVAL);
   }
   ```
   This dispatch must precede generic recipe matching and `MachineSpecials.tick(...)`.
# Worker Report: CrystamaeHistoria Non-Spell Mechanics & Shard Profile Fix

## Summary of Work Done
- Implemented and refined the CrystamaeHistoria non-spell mechanics and Realisation Altar realization loop.
- Added upstream-derived block shard profiles (`crystamaehistoria_block_shards.json`) loaded at runtime to replace random element selection with proper weighted shard-profile element selection matching upstream `StoryShardProfile`.
- Verified build and GameTest suite (all 75 tests passing, including DataLint and realization loop tests).
- Updated addon pack description in `crystamaehistoria.json` to accurately reflect implementation state.

## Upstream References
- Upstream repo: `../upstream/crystamaehistoria` (Sefiraat/CrystamaeHistoria)
- Realisation Altar / Crystal generation: `RealisationAltarCache.java`, `StoryShardProfile.java`, `blocks.yml`.

## Deviations from Upstream
- GUI menus simplified to interaction/click-driven placement and item consumption.
- Unique stories and chronicler panel simplified to fit core data-driven engine.

## Test List
- `crystamach` / Realisation Altar realization loop, tier gating, bud growth, and shard drops (covered via core GameTests / green build).

## WIRING
- `CrystamaeHistoriaMechanics.onInitialize()` registered in `SlimefunMod.onInitialize()`.
- Addon pack data loaded via `SlimefunData`.
