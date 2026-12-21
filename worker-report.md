# ExoticGarden plants — incomplete

No mechanic has been ported in this checkout. The baseline build passed all 75 GameTests with zero DataLint issues. No exoticplant tests exist for this slice yet.

## Verified differences

- Upstream `listeners/PlantsListener.java:308–315` rolls once per short grass broken outside creative: 6%, then one uniform selection from the enabled pool. The pack has 34 INTERACT recipes with a GRASS center. `Mechanics.java:252–260` maps GRASS to the terrain block and defaults to a 10% chance. An additional break listener alone would leave this incorrect terrain drop active.
- Upstream `listeners/PlantsListener.java:160–209` pastes the species schematic for a tree and picks a different mature block layout for bushes, single plants and double plants. Eleven species schematics exist under upstream `src/main/resources/schematics`. The current generic plant timer does not paste them.
- Upstream `listeners/PlantsListener.java:301–325,356–371,385–396` handles both harvest interactions and prevents fertilization for bonemeal-disabled saplings. Harvest and regrowth still need implementation and behavioral tests.

## WIRING

No new runtime class is ready to register.
