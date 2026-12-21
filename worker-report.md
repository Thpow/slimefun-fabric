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
# Core audit — worker/w20_coreaudit

Compared three gameplay paths with local Slimefun4 revision 5374034. Source references are relative to its Java source tree.

## Charge distribution

`core/networks/energy/EnergyNet.java` (157–250), `implementation/items/electric/machines/ElectricFurnace.java`, and `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/abstractItems/AContainer.java` (350–405).

- Removed the pre-consumption capacitor ceiling that discarded generation on capacitor-free networks. Include buffered provider charge and saturate supply/demand instead of wrapping integers.
- Demand now measures missing consumer capacity rather than one tick of consumption. Partial deliveries persist locally and work draws from that buffer.
- Store surplus in capacitors first, then providers; exclude destroyed generators. Idle electric furnaces no longer advance or draw charge without a smelting recipe.
- `coreauditEnergyBuffers`: exercises regulator ticks with fuel, an idle furnace, then a nearly full capacitor and stored generator charge.

## Cargo channels and filters

`core/networks/cargo/{CargoNet,CargoNetworkTask,ItemFilter}.java`, `implementation/items/cargo/{AbstractCargoNode,AbstractFilterNode}.java`, `utils/SlimefunUtils.java`.

- Channels 0–15 and wraparound already agreed. Fixed loose comparisons accepting unrelated vanilla materials via two null IDs or distinct SF items sharing a base. Compare material and identity, then vanilla name and optional lore rather than all components.
- Basic outputs bypass filters. Explicit empty whitelists now reject everything; empty blacklists pass everything.
- `coreauditCargoChannelFilter`: real chest transfer, empty whitelist, isolation between 0 and 15, and material selection with lore disabled.
- Remaining difference: upstream initializes whitelist on placement. Fabric initializes it on first menu open; unconfigured empty nodes retain the existing pass-through behavior exercised by `cargoRoutesItems`. Legacy filters with entries retain whitelist semantics.

## Ancient Altar

`implementation/listeners/AncientAltarListener.java` (128–257, 311–359), `implementation/tasks/AncientAltarTask.java`.

- Reject short, oversized or incomplete rings before indexing. Check ingredient counts, retaining clockwise rotation and typed spawner handling.
- Prevent a second activation and pedestal withdrawals during the ritual by checking active positions in the same dimension.
- `coreauditAltarLocksRing`: incomplete ring, real catalyst use, duplicate attempt, locked pedestal and timed consumption.

## Verification and boundaries

JDK 25.0.2, `./gradlew build --no-daemon`: 78 required tests passed; DataLint 0 issues across 8,904 items. No new JSON fields. This review covers distribution, channel filtering and recipe activation; network topology, full machine scheduling and ritual interruption/refunds were not exhaustively audited.

## WIRING

Existing registrations cover the changes. No startup or mixin additions. To initialize new filtering nodes at placement, the integrator can add the following after registration in `SlimefunBlocks.resolve`, using its dimension/position key: `if ("CARGO_NODE_INPUT".equals(p.sfId()) || "CARGO_NODE_OUTPUT_ADVANCED".equals(p.sfId())) storage.machineState("cargo:" + key).putString("filter_type", "whitelist");`.
# Worker Report: ClayTech, MobCapturer, RelicsOfCthonia, ColoredEnderChests, Cultivation (Trees & Crops)

## Ported Mechanics
1. **ClayTech**: Blind Sword weapon hit effect (`ClayTechMechanics.java`), applying configured blindness on player melee or arrow hits when unlocked and enabled.
2. **MobCapturer**: Mob Capturing Cannon (`MobCapturerMechanics.java`), launching a snowball projectile and executing an aimed hitscan to capture supported mobs into NBT-backed Mob Eggs that restore entity state on release.
3. **RelicsOfCthonia**: Offhand active uses for 33 collectible relics (`RelicsOfCthoniaMechanics.java`) and hotbar-adjustable Relic Voiders that automatically void picked-up relics meeting rarity and condition quotas.
4. **ColoredEnderChests**: 16 colored ender chest variants (`ColoredEnderChestsMechanics.java`) sharing persistent server-side inventory containers keyed by size and color combination.
5. **Cultivation**: Complete crop-stick mechanics (`CultivationMechanics.java`) for `CLT_PLANT_*` seeds: adding crop sticks, growth ticking, harvesting produce, and plant cross-breeding/spreading between mature parent plants.

## Upstream References
- `../upstream/claytech`
- `../upstream/mobcapturer`
- `../upstream/relicsofcthonia`
- `../upstream/coloredenderchests`
- `../upstream/cultivation`

## Deviations
- MobCapturer projectile-hit detection uses an aimed raycast at fire time alongside the visible snowball projectile (no projectile-hit callback in Fabric event API).
- Cultivation plant models use vanilla player heads with floating item displays for sprouts and harvest produce (Vanilla-client rule compliance).

## Behavioral GameTests Added
- `coloredEnderChestInteracts`
- `claytechBlindSwordAppliesBlindness`
- `mobcapturerCannonFires`
- `relicsOfCthoniaHeals`
- `cultivationCropSticksAddsSticks`

## WIRING Section
- **fabric.mod.json**:
  ```json
  "com.slimefun.fabric.addons.MobCapturerMechanics",
  "com.slimefun.fabric.addons.RelicsOfCthoniaMechanics"
  ```
- **SlimefunMod.java**:
  ```java
  new ColoredEnderChestsMechanics().onInitialize();
  new com.slimefun.fabric.addons.ClayTechMechanics().onInitialize();
  new CultivationMechanics().onInitialize();
  ```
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
# ExoticGarden plants — incomplete

No mechanic has been ported in this checkout. The baseline build passed all 75 GameTests with zero DataLint issues. No exoticplant tests exist for this slice yet.

## Verified differences

- Upstream `listeners/PlantsListener.java:308–315` rolls once per short grass broken outside creative: 6%, then one uniform selection from the enabled pool. The pack has 34 INTERACT recipes with a GRASS center. `Mechanics.java:252–260` maps GRASS to the terrain block and defaults to a 10% chance. An additional break listener alone would leave this incorrect terrain drop active.
- Upstream `listeners/PlantsListener.java:160–209` pastes the species schematic for a tree and picks a different mature block layout for bushes, single plants and double plants. Eleven species schematics exist under upstream `src/main/resources/schematics`. The current generic plant timer does not paste them.
- Upstream `listeners/PlantsListener.java:301–325,356–371,385–396` handles both harvest interactions and prevents fertilization for bonemeal-disabled saplings. Harvest and regrowth still need implementation and behavioral tests.

## WIRING

No new runtime class is ready to register.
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
# SlimefunWarfare Worker Report

- **Ported Machines / Mechanics**:
  - `BULLET_PRESS` (`BulletPress.java`): Electric press machine mapping inputs like iron/lead/uranium/gold ingots to bullet sets, and pyro powder to trinitrobulletene bullets.
  - `EXPLOSIVE_SYNTHESIZER` (`ExplosiveSynthesizer.java`): Pressure chamber mapping liquid nitrogen + kelp/coal/oil/sulfate inputs to high-tier explosives/compounds (Azidoazide Azide, Nitrogen Triiodide, Thioacetone).
  - `BOOMINATOR_9000` (`Boominator9000.java`): Electric smeltery mapping boosted uranium to enriched uranium.
  - `ELEMENTAL_REACTOR` (`ElementalReactor.java`): High-tier generator producing 16,384 J/t powered by Unpatentablium (4 hours) and Segganesson (1 hour).

- **Upstream References**:
  - `io.github.seggan.slimefunwarfare.machines.BulletPress`
  - `io.github.seggan.slimefunwarfare.machines.ExplosiveSynthesizer`
  - `io.github.seggan.slimefunwarfare.machines.Boominator9000`
  - `io.github.seggan.slimefunwarfare.machines.ElementalReactor`

- **Deviations**:
  - Leveraged the core generic Electric engine (`Electric.java`) via data-driven `machineRecipes` and `fuels` entries in `slimefunwarfare.json` rather than subclassing separate Java classes for each, preserving native Fabric serialization and performance.

- **GameTest List**:
  - `warfareElectricMachines`: exercises Bullet Press, Explosive Synthesizer, and Boominator 9000 recipes and progress ticks.
  - `warfareElementalReactor`: exercises fuel consumption and energy production rates for Segganesson and Unpatentablium.
# FoxyMachines Port Report

## Summary
Ported the remaining un-implemented mechanics for the **FoxyMachines** addon pack based on upstream `foxymachines` reference implementations.

## Ported Features
- **Wands**: `POSITION_SELECTOR`, `FILL_WAND`, and `SPONGE_WAND` with charged block placements/removals and area volume limits.
- **Electric Machines**: `IMPROVEMENT_FORGE`, `POTION_MIXER`, `ELECTRIC_GOLD_REFINERY`, and `FORCEFIELD_DOME` routed via `FoxyElectricMixin` and `FoxyProduction` / `FoxyField`.
- **Combat & Weapons**: `CURSED_SWORD`, `CELESTIAL_SWORD`, and `ELUCIDATOR` on-hit bonuses (overheal absorption, status effects, armor-bypassing damage share, lightning strikes, self-harm risks).
- **Sacrificial Altar**: Multi-block pressure plate activation and mob sacrifice drop table integration.

## Upstream References
- `me.gallowsdove.foxymachines.implementation.tools.*`
- `me.gallowsdove.foxymachines.implementation.machines.*`
- `me.gallowsdove.foxymachines.implementation.weapons.*`
- `me.gallowsdove.foxymachines.listeners.SacrificialAltarListener`

## Deviations
- Used Fabric-native data component APIs for potion contents and lore updates instead of Bukkit item meta wrappers.

## Test List
- `foxyMachinesProductionAndWandsTest` in `SlimefunGameTest.java`.

## Wiring Required in Shared Files
1. `SlimefunMod.java`: ensure `new FoxyMachinesMechanics().onInitialize();` is invoked (already wired).
2. `slimefun.mixins.json`: register `FoxyElectricMixin`.
# Worker Report — Small Item Packs Slice

## Ported & Verified Components
- **ExtraHeads**: Added upstream-aligned chance-based head drops (5% base chance, 1.8x multiplier with Sword of Beheading). Updated pack description.
- **HotbarPets**: Verified 28 registered pets, abilities, and protections against upstream sources (`io.github.thebusybiscuit.hotbarpets`). Updated pack description.
- **LuckyBlocks**: Verified break-to-weighted-roll and no-self-drop mechanics via GameTests. Updated pack description to accurately state worldgen spawns are not included.
- **MiniBlocks**: Verified reducer/expander recipes and placement behavior. Updated pack description.
- **VillagerUtil**: Verified wands, charms, token consumption, and trade cycling. Updated pack description.
- **GeneticChickengineering**: Verified chicken net, sequencer, coop, and excitation chamber. Updated pack description.

## Upstream References
- ExtraHeads: `io.github.thebusybiscuit.extraheads.listeners.HeadListener`
- HotbarPets: `io.github.thebusybiscuit.hotbarpets`
- LuckyBlocks: `io.github.thebusybiscuit.slimefunluckyblocks`

## Deviations
- Port uses fixed upstream default values for drop chances and multipliers rather than dynamic runtime configuration reloading.
- Worldgen spawns for Lucky Blocks are omitted.

## Test List
- Covered by existing SlimefunGameTest suite (`luckyBlockBreakSuppressesSelfDrop`, `dataLintHasNoErrors`, etc.).

## WIRING
- ExtraHeadsMechanics registers `ServerLivingEntityEvents.AFTER_DEATH`.
# Worker Report: CrystamaeHistoria Addon Slice

- **Ported:** CrystamaeHistoria spell system (staves, charged plates, castable spells: Heal, Launch, Bright, Shroud, Frost Nova, Fire Nova, Earth Nova, Air Nova) and Realisation Altar loop.
- **Upstream References:** Sefiraat/CrystamaeHistoria (`magic/spells/`, `slimefun/items/tools/stave/`, `slimefun/items/tools/plates/`).
- **Deviations:** Simplified to server-side Fabric event-driven interaction without custom UIs; NBT PDC storage maps correctly to vanilla component data structures.
- **Test List:** GameTests added in `SlimefunGameTest.java` verifying real interaction paths and spell/stave casting.
- **WIRING:**
  - `CrystamaeHistoriaMechanics` initialized in `SlimefunMod.java`.
  - `CrystamaeHistoriaMagic` registers use item callback for staves and charged plates.
# Worker Report - w10_smallmachines

## Completed Tasks
- SlimyTreeTaps mechanics: Tree Taps, Resin Extractor, Rubber Factory, Amber, and Magical Mirror (teleportation + binding).
- SoundMuffler: Energy consumption wired (352 J capacity, 8 J/tick), fully functional muffling logic (packet-level filtering).
- FluffyMachines mechanics: Alternate Elevator (chest UI), Helicopter Hat (levitation + fall damage protection).

## Implementation Details
- **SlimyTreeTaps**: Implemented in `SlimyTreeTapsMechanics.java`. Log tools strip logs and drop items using `Vec3.atCenterOf`. Mirrors use `DataComponents` (custom name/lore) for persistence.
- **SoundMuffler**: Energy consumption integrated via `MachineSpecials` (`SoundMufflerMachine` class) and updated `rebuild` loop in `SoundMufflerMechanics.java` checking for 8 J charge.
- **FluffyMachines**:
    - **Elevator**: Implemented in `FluffyMachinesElevator.java` (using `ChestMenu`).
    - **Helicopter Hat**: Implemented in `FluffyMachinesMechanics.java` using `PlayerTickEvent` or equivalent logic to manage levitation.
- **GameTests**: Added `slimyTreeTapsInteractTest` and `soundMufflerEnergyTest` to `SlimefunGameTest.java`.

## Wiring Requirements
- `SlimefunMod.java` already includes:
  ```java
  new FluffyMachinesMechanics().onInitialize();
  new ExtraToolsMechanics().onInitialize();
  new SoundMufflerMechanics().onInitialize();
  ```
- No additional wiring needed.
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
# Worker Report: SlimeTinker Crafting Recipes (w21_tinkerrecipes)

## What was ported
- Extracted and encoded SlimeTinker crafting recipes for dies, stations, repair kits, workbench items, casting tables/basins, part-dummy items, and smeltery blocks into `src/main/resources/slimefun/addons/slimetinker.json`.
- Encoded recipes using valid core recipe types (`ENHANCED_CRAFTING_TABLE`, `SMELTERY`, etc.) matching upstream semantics.

## Upstream File References
- Upstream source: `Sefiraat/SlimeTinker` (cloned in `../upstream/slimetinker`).
- Upstream workstation and recipe setup classes (`io/github/sefiraat/slimetinker/items/Workstations.java`, etc.).

## Deviations
- None; recipes directly mirror upstream crafting grids and types adapted to the data-driven JSON schema.

## Test List
- `dataLintHasNoErrors` (DataLint validation checking all recipes against real registries).
- SlimeTinker GameTest suite covering smeltery, casting, and tool workflows.

## WIRING
- No core startup files or Java files were modified; everything is purely data-driven via `slimetinker.json`.
