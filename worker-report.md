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
