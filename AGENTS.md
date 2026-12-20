# slimefun-fabric — agent guide

Server-side Fabric port of Slimefun4 + 37 addon packs for **Minecraft 26.3**, package
`com.slimefun.fabric`. Plain Gradle (not the parent's Kotlin DSL). Everything runs on
the server; clients are **vanilla** (resource pack supplied separately).

## Commands (run from this directory)

- `./gradlew build` — compile + GameTest suite (28 tests incl. `dataLintHasNoErrors`).
  Must be green before any push. This is the only verification gate.
- `./gradlew runServer` — dev server on :25565, RCON :25575 (see `run/server.properties`).
- `./gradlew compileJava` / `compileGametestJava` — fast iteration.
- Windows note: shell is Git Bash; `./gradlew` works, `javap` is NOT on PATH.

## Hard rules (violations cause the bugs users report)

1. **Vanilla-client rule**: sf blocks/items must be indistinguishable from vanilla on
   the client. Never swap a visible item's base type at runtime, never store
   user-facing state in hidden `custom_data` — use visible lore / `custom_name` /
   `item_model`. Identity (`ID_KEY` in custom_data) is fine; hidden *state* is not.
2. **No silent fallbacks**: invalid item base → SLIME_BALL fallback is the
   "juicer makes slimeballs" bug class. `DataLint` validates every base, recipe ref,
   effect, entity, enchantment and mechanic annotation against the real registries and
   **fails the build**. If you add data fields, extend `DataLint` to validate them.
3. **Behavioral regression tests**: for every mechanic you port, add a GameTest in
   `src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java` that exercises the real
   path (e.g. `Machines.interact(...)` for multiblocks,
   `player.gameMode.destroyBlock(pos)` for break mechanics). Do not only test data.
4. **Verify against upstream source** before implementing a mechanic (links in
   PARITY.md). No invented behavior; document deviations in the pack's `description`.
5. **Shared startup files** (`SlimefunMod.java`, `fabric.mod.json`,
   `slimefun.mixins.json`, `Mechanics.java`) are owned by the integrator. New mechanics
   classes should `implements ModInitializer` (or `SlimefunAddon` for addon packs) and
   report the wiring they need instead of editing those files.

## Architecture map

- `SlimefunData` — loads `src/main/resources/slimefun/*.json` + `addons/*.json`
  (37 packs, ~8.4k items, ~11.2k recipes). All content is data-driven.
- `SlimefunItems` — item registry, `stack(id)` / `idOf(stack)`, custom-model-data map.
- `SlimefunBlocks` / `SlimefunStorage` — placed-block tracking + persistent per-block
  `machineState` (NBT-backed; use it for all block state).
- `Mechanics` — generic data-driven engine: `plant`, `break_drop`, `use_craft`,
  `combine`, `capture`/`release`, `soul_jar`/`set_spawner`, `lucky`, `pet`,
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
  `AbstractArrow` → `net.minecraft.world.entity.projectile.arrow.AbstractArrow` (check).
- Entity NBT: `saveWithoutId`/`load` take `ValueOutput`/`ValueInput` — use
  `TagValueOutput.createWithContext(ProblemReporter, HolderLookup.Provider)` /
  `TagValueInput.create(...)`.
- `MobEffectInstance` takes `Holder<MobEffect>` (`BuiltInRegistries.MOB_EFFECT.get(...)`
  returns Optional<Holder>).
- Enchantments: `registryAccess.lookupOrThrow(Registries.ENCHANTMENT)` +
  `ResourceKey.create`; `BuiltInRegistries.ENCHANTMENT` does not exist.
- Particles to one player: construct `ClientboundLevelParticlesPacket` directly.
  `ParticleTypes.FLASH` needs `ColorParticleOption.create(ParticleTypes.FLASH, rgb)`.
- GameTest: `helper.makeMockPlayer(...)` returns a non-ServerPlayer mock; use
  `helper.makeMockServerPlayer(GameType.SURVIVAL)` and cast to `ServerPlayer` for
  `gameMode.destroyBlock`.
- JDK 25 + MC 26.3: G1 GC can crash with EXCEPTION_ACCESS_VIOLATION — server run
  config sets `-XX:+UseParallelGC` (in `build.gradle`).
- `pack.mcmeta` (26.3): root needs `min_format`/`max_format` (not `supported_formats`
  when >64); overlays were removed entirely — all 353 item models live in the zip root.
- Vanilla `player_head` item model has a centering `transformation`; the pack's skull
  fallback must keep it or uncoded heads render as a corner of a head.

## Definition of done for a mechanic

Upstream-verified semantics + DataLint extended if new data + behavioral GameTest +
`./gradlew build` green + pack `description` updated. See PARITY.md for what remains.
