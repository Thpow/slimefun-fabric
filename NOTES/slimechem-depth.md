# Remaining parity gaps for slimechem-depth

## Identified incomplete mechanics (highest weight first)

1. **Crucible brewing** – upstream uses a `Crucible` block with a `brew` mechanic (data‑driven).  
   - **Data annotation needed**: `mechanic: "brew"` in the block’s JSON, recipe entries under `recipes.crucible`.  
   - **Java side**: create `CrucibleEntity` implementing `ModInitializer` to register the block and handle `interact` events.  
   - **Wiring needed**:  
     * Add block definition to `blocks.json`.  
     * Add item `crucible_brew` (or use existing item) to `items.json`.  
     * Add recipe JSON files in `recipes.crucible`.  
     * Potentially add a mixin `CrucibleMixin` to suppress vanilla drop if the block should not drop its item on break.

2. **Alchemical transmutation** – `alchemy_table` enables item conversion using catalysts.  
   - **Data annotation needed**: `mechanic: "alchemy"` with a `catalyst` field specifying the catalyst item.  
   - **Java side**: implement `AlchemyProcessor` class (extends `SlimefunAddon` or `ModInitializer`) to register the table and process `use_craft` events.  
   - **Wiring needed**:  
     * Add block `alchemy_table` to `blocks.json`.  
     * Add item `alchemy_catalyst` to `items.json`.  
     * Add recipe JSON under `recipes.alchemy`.  
     * Possibly a new mixin `AlchemyMixin` if vanilla drop suppression is required.

3. **Chemical reactor** – multiblock machine (`reactor`) that processes fluids.  
   - **Data**: block definition with `machine: "reactor"`; fluid recipes in `recipes.reactor`.  
   - **Java**: `ReactorEntity` implementing `ModInitializer`; uses `Mechanics.combine` for fluid mixing.  
   - **Wiring needed**:  
     * Add block `reactor` to `blocks.json`.  
     * Add fluid items to `items.json`.  
     * Add recipe JSON for `recipes.reactor`.  
     * Add mixin `ReactorMixin` if vanilla drop suppression is needed.

4. **Laboratory bench** – `lab_bench` for advanced crafting (e.g., potion brewing).  
   - **Data**: block with `mechanic: "use_craft"` and a defined crafting grid.  
   - **Java**: `LabBenchEntity` implementing `ModInitializer` to handle `interact` and `use_craft`.  
   - **Wiring needed**:  
     * Add block `lab_bench` to `blocks.json`.  
     * Add any required item (e.g., `lab_bench_tool`) to `items.json`.  
     * Add recipe JSON under `recipes.lab_bench`.  
     * Possibly a new mixin `LabBenchMixin` if vanilla drop suppression is required.

## Deviations to document in pack description

- All new mechanics will be fully data‑driven; no hidden `custom_data` state is used. Visible lore lines (e.g., `"Catalyst: X"`) will convey any runtime state, complying with the vanilla‑client rule.  
- Particle and sound effects that are purely cosmetic in upstream will be replicated via mixins; no invented visual effects will be added.  
- Where upstream uses ticking‑sound or multi‑tick rituals, we will keep the same tick count (30‑tick intervals) and rely on existing mixins for visual feedback.

## Verification plan

- For each mechanic, add a GameTest in `src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java` with a unique name (e.g., `testSlimechemCrucibleBrew`, `testSlimechemAlchemyTransmutation`, `testSlimechemReactorFluidMix`, `testSlimechemLabBenchCraft`).  
- Run `./gradlew build` to ensure DataLint passes and all GameTests succeed.  

---  
*All wiring notes are reported here; no edits to SlimefunMod.java, fabric.mod.json, slimefun.mixins.json, or Mechanics.java are required.*
