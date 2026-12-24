# ExoticGarden plant slice wiring

## Upstream behavior verified

- `listeners/PlantsListener.java` generates trees with a 22% chunk-populate roll (unless a bush roll already won), then chooses a random tree and searches downward from world max height to y > 30 for its configured soil and a flat 5 by 5 footprint. Tree soils are dirt/grass block except Coconut, which uses sand.
- A planted ExoticGarden sapling intercepts vanilla structure growth and pastes that fruit's `schematics/<FRUIT>_TREE.schematic`. The upstream paste maps legacy oak/spruce/birch/jungle/acacia/dark-oak logs and leaves plus player heads. Each schematic leaf gets Slimefun identity as the corresponding sapling with probability 25%; every head becomes the fruit item. The 11 schematics are in `../upstream/exoticgarden/src/main/resources/schematics`.
- Grass drops happen only when breaking `Material.GRASS` (short grass), outside Creative, with one 6% roll. A success chooses exactly one item uniformly from `ExoticGarden.getGrassDrops()`; the default upstream `grass-drops` config is empty.
- A berry harvest returns one berry item and replaces its mature form with the corresponding planted bush marker represented by an oak sapling. Double/ore plants remove the upper mature block and regrow the marker at the lower block. Right-click harvesting does not cancel the interaction; normal break harvesting cancels block removal and drops one produce.
- Fertilization is cancelled only for saplings whose `BonemealableItem` setting has `disable-bonemeal: true`; the setting defaults to false. Tree fruit is harvested by breaking nearby leaf/head blocks or right-clicking the fruit head. Tree leaf decay drops tracked leaf items and fruit within a 3x3x3 neighborhood.
- Crook source chance is 25% for an extra vanilla sapling from any leaves block, in addition to ordinary break drops. Current `ExoticGardenMechanics` already contains this independent mechanic and is outside this slice.

## Integration needed

The tree schematic format and block placement need a dedicated runtime class and lifecycle hook. Current `ExoticGardenMechanics` owns only Crook initialization and cannot register this new class by itself; the integrator must initialize `ExoticGardenTrees` (and `ExoticGardenPlants`, if harvest/bonemeal behavior is implemented there) from the shared startup path. That shared file is integrator-owned, so no registration was attempted here.

The grass data cannot be corrected by setting a 6% chance on each current GRASS-centered INTERACT recipe: `Mechanics` evaluates those as independent drops, while upstream performs one 6% roll followed by one uniform selection. It needs a single configured pool / dedicated grouped-drop runtime path, or an equivalent engine change by its owner. Existing upstream default pool is empty, so populating it from all GRASS recipes would also change upstream behavior.

Plant annotations likewise need a distinct mature-state/regrowth path. The existing generic `plant` timer does not represent the upstream block morphs, type-specific soils, or bonemeal setting; extending it would require editing `Mechanics.java`, which is integrator-owned.

## Status

This checkout does not expose a startup hook in the permitted files for new runtime classes, and the generic plant/grass handlers cannot express upstream semantics through additive JSON alone. No runtime code or GameTests were added because they would be inert or assert the wrong behavior until startup and generic mechanic owners wire the required hooks. No Gradle build was run, per slice instructions.
