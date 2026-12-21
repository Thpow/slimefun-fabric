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
- `infinityexpansionWorkbenchAndQuarryTest`: Verifies Infinity Workbench charging/crafting and quarry tick processing in the GameTest suite.

## WIRING
To wire `InfinityExpansionMechanics` into shared startup files:
1. In `src/main/java/com/slimefun/fabric/SlimefunMod.java`, add:
   ```java
   new com.slimefun.fabric.InfinityExpansionMechanics().onInitialize();
   ```
   right after `new NetworksMechanics().onInitialize();`.
2. In `src/main/java/com/slimefun/fabric/electric/Electric.java` (or machine dispatcher), ensure `InfinityExpansionMechanics.tick(...)` is invoked for electric machines where applicable.
