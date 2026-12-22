# slimefun-fabric — agent guide

Server-side Fabric port of Slimefun4 addons for **Minecraft 26.3**, package
`com.slimefun.fabric`. Plain Gradle (not the parent's Kotlin DSL). Everything runs on
the server; clients are **vanilla** (resource pack supplied separately).

## Commands (run from this directory)

- `./gradlew build` — compile + GameTest suite (28 tests incl. `dataLintHasNoErrors`).
  Must be green before any push. This is the only verification gate.
- `./gradlew runServer` — dev server on :25565, RCON :25575 (see `run/server.properties`).
- `./gradlew compileJava` / `compileGametestJava` — compile only.
- Windows note: shell is Git Bash; `./gradlew` does work, `javap` is NOT on PATH.

## Hard rules
1. **Vanilla-client rule**: sf blocks/items must be indistinguishable from vanilla
   on the client. Never swap a visible item's base type at runtime, never store
   user-facing state in hidden `custom_data` — use visible lore / `custom_name` /
   `item_model`. Identity (`ID_KEY` in custom_data) is fine; hidden *state* is not.
2. **No silent fallbacks**: invalid item base → SLIME_BALL fallback is the
   "juicer makes slimeballs" bug class. `DataLint` validates every base, recipe ref,
   effect, entity, enchantment and mechanic annotation against the real registries and
   **fails the build**. If you add data fields, extend `DataLint` to validate them.
3. **Behavioral regression tests**: for every mechanic you port, add a GameTest in
   `src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java` (never modify existing tests).
4. **Verify against upstream source** before implementing a mechanic (links in
   PARITY.md). No invented behavior; document deviations in the pack's `description`.
5. **Shared startup files** (`SlimefunMod.java`, `fabric.mod.json`,
   `slimefun.mixins.json`, `Mechanics.java`) are owned by the integrator. New mechanics
   classes should `implements ModInitializer` (or `SlimefunAddon` for addon packs) and
   report the wiring they need instead of editing those files.

## Architecture map
- `SlimefunData` — loads `src/main/resources/slimefun/*.json` + `addons/*.json`
  (37 packs, ~8.4k items, ~11.2k items, ~11.2k recipes). All content is data-driven.
- `SlimefunItems` — item registry, `stack(id)` / `idOf(stack)`, custom-model-data map.
- `SlimefunBlocks` / `SlimefunStorage` — placed-block tracking + persistent per-block
  `machineState` (NBT-backed; use it for all block state).
- `Mechanics` — generic data-driven engine: `plant`, `break_drop`, `use_craft`,
  `combine`, `capture`/`release`, `soul_jar`, `lucky`, `pet`,
  INTERACT-recipe classification. Prefer adding JSON annotations here over new Java.
- `crafting/Machines` — multiblock defs from `machines.json` (`Machines.interact`).
- `crafting/SlimefunRecipes` + `electric/` — recipe types + electric machine runtime
  (`electric.json` `machineConfig`/`machineRecipes`).
- `DataLint` — registry validation; runs at init (logs) and as a GameTest (fails build).
- `mixin/` — 36 mixins; `SlimefunBlockDropMixin` drops the sf item on break
  (`Mechanics.suppressSelfDrop` exempts lucky blocks).
- `guide/GuideGui` — chest-GUI guide with per-addon sections + armor category.
- `resourcepack/` — merged "super pack" (zips + extracted); served to clients by an
  external pack host on :25580 (see `run/server.properties` resource-pack-sha1).

## Minecraft 26.3 API pitfalls (all hit in production)
- `player.drop(stack, false)` → `player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY)`.
- `entity.hurtMarked = true` → `entity.markHurt()`.
- `ServerPlayer.serverLevel()` → `.level()`; `EntityType.X` constants → `EntityTypes.X`.
- `Sheep` → `net.minecraft.world.entity.animal.sheep.Sheep`;
  `Snowball` → `net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball`;
  `AbstractArrow` → `net.minecraft.world.items.Item` (check).
- Entity NBT: `saveWithoutId`/`load` take `ValueOutput`/`ValueInput` — use
  `TagValueOutput.createWithContext(`

===END FILE===

Now I have the PARITY.md. The warfare pack is "Skeleton only" with "no items/recipes/researches yet — full port needed". Let me now explore the directory structure to understand:
1. The current slimefunwarfare.json file
2. Existing Java code patterns
3. The test file
4. The upstream source

Let me read the current warfare json and explore the structure.Now I understand the warfare pack is a skeleton needing a full port. Let me explore the existing structure to understand patterns before implementing.
