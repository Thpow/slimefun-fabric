# ExoticGarden kitchen/tree slice wiring

## Required integrator registration

Add both runtime initializers after addon data, recipes, items, researches, and generic mechanics have initialized in `SlimefunMod.onInitialize()`:

```java
new ExoticKitchen().onInitialize();
new ExoticTrees().onInitialize();
```

Add both mixin class names to `src/main/resources/slimefun.mixins.json`:

```json
"ExoticTreesSaplingMixin",
"ExoticTreesLeavesMixin"
```

Those two startup files are integrator-owned, so this worker did not edit them. The runtime classes otherwise have no additional `fabric.mod.json` or entrypoint requirements.

`ExoticTrees` deliberately retries the dynamic sapling-tag scan lazily and again at server start: block tags are not bound during mod initialization, so scanning them eagerly crashes startup before gameplay begins.

## Upstream behavior represented

- `items/Kitchen.java`: the Kitchen is a SELF-triggered 3x3 multiblock using brick stairs/bricks/pressure plate/iron trapdoor/bookshelf/furnace/dispenser/crafting table. Interaction matches all nine dispenser slots positionally, consumes one item per occupied recipe slot, converts milk buckets to empty buckets, inserts or merges the result in the adjacent furnace result slot (east/west/north/south lookup order), and schedules the upstream metal-place/lava-extinguish sounds.
- `listeners/PlantsListener.java`: breaking short grass outside Creative performs one 6% roll and, on success, one uniform selection from the combined vanilla seed/sapling plus ExoticGarden grass-drop pool.
- `listeners/PlantsListener.java` + `schematics/Schematic.java`: a tracked oak sapling keeps vanilla light/random-tick/stage/bonemeal behavior until final tree generation, then the species schematic replaces generation. Schematic leaves receive sapling identity with 25% probability; player heads receive fruit identity and texture.
- Fruit harvest scans a 3x3x3 neighborhood when leaves/heads are broken, supports right-click fruit harvest, and natural leaf decay returns the tracked sapling item instead of vanilla leaf loot.

## Data notes

`addons/exoticgarden.json` now uses 105 `KITCHEN` recipes and 34 `BREAKING_GRASS` entries. The old GRASS-centered `INTERACT` guide recipes were intentionally removed because the generic Mechanics engine would otherwise produce independent per-entry drops, contradicting upstream's single-roll uniform-pool behavior.
