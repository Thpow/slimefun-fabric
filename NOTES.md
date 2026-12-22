# Wiring Needs for Alchimiavitae Altar Parity Gaps

- Implement a `ModInitializer` class `AlchimiavitaeAltar` in `com.slimefun.fabric` to register altar blocks and recipes.  
- Ensure altar blocks use `SlimefunBlock` with a `MachineState` NBT field for infusion progress and catalyst consumption.  
- Add data annotations in `alchimiavitae.json` for altar crafting runtimes (30‑tick ritual animation) and menu persistence (player inventory persists across block interactions).  
- Update the `description` field to state that altar crafting runtimes and visible lore adjustments match upstream specifications.  
- Register new GameTest methods in `SlimefunGameTest.java` (e.g., `testAlchimiavitaeDivineAltarCrafting`, `testAlchimiavitaeCosmicCauldronPotions`, `testAlchimiavitaeInfusionGear`) to verify altar interaction, potion brewing, and gear infusion behavior.  
- Verify that `DataLint` validates any new fields; extend `DataLint` if necessary.  