# slimefun-fabric — agent guide

Server-side Fabric port of Slimefun4 + 37 addon packs for **Minecraft 26.3**, package
`com.slimefun.fabric`. Plain Gradle (not the parent's Kotlin DSL). Everything runs on
the server; clients are **vanilla** (resource pack supplied separately).

## Commands (run from this directory)

- `./gradlew build` — compile + GameTest suite (28 tests incl. `dataLintHasNoErrors`).
  Must be green before any push. This is the only verification gate.
- `./gradlew runServer` — dev server on :25565, RCON :25575 (see `run/server.properties`).
- `./gradlew compileJava` / `compileGametestJava` — compile only.
- Windows note: shell is Git Bash; `./gradlew` is on PATH, `javap` is NOT on PATH.

## Hard rules (violations cause the bugs users report)

1. **Vanilla-client rule**: sf blocks/items must be indistinguishable from vanilla
   on the client. Never swap a visible item's base type at runtime, never store
   user-facing state in hidden `custom_data` — use visible lore / `custom_name` /
   `item_model`. Identity (`ID_KEY` in custom_data) is fine; hidden *state* is not.
2. **No silent fallbacks**: invalid item base → SLIME_BALL fallback is the
   "juicer makes slimeballs" bug class. `DataLint` validates every base, recipe ref,
   effect, entity, enchantment and mechanic annotation against the real registries and
   **fails the build**. If you add data fields, extend `DataLint` to validate them.
3. **Behavioral regression tests**: for every mechanic you port, add a GameTest in
   `src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java` — new tests only,
   unique names, never modify existing tests.
4. **Verify against upstream source** before implementing a mechanic (links in
   PARITY.md). No invented behavior; document deviations in the pack's `description`.
5. **Shared startup files** (`SlimefunMod.java`, `fabric.mod.json`,
   `slimefun.mixins.json`, `Mechanics.java`) are owned by the integrator. New mechanics
   classes should `implements ModInitializer` (or `SlimefunAddon` for addon packs) and
   report the wiring they need instead of editing those files.

## Architecture map

- `SlimefunData` — loads `src/main/resources/slimefun/*.json` + `addons/*.json`
  (37 packs, ~8.4k items, 11.2k recipes). All content is data-driven.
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
  `AbstractArrow` → `net.minecraft.world.entity.projectile.arrow.AbstractArrow` (check).
- Entity NBT: `saveWithoutId`/`load` take `ValueOutput`/`ValueInput` — use
  `TagValueOutput.createWithContext(ProblemReporter, HolderLookup.Provider)` /
  `TagValueInput.create(...)`.
- `MobEffectInstance` takes `Holder<MobEffect>` (`BuiltInRegistries.ENTITIES.get(...)`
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
- `BlockPos`/`Vec3i` are immutable; `Level` methods take `BlockPos`.
- `ItemStack` copy: `stack.copy()`; `stack.getCount()`; `stack.isEmpty()`.
- `net.minecraft.world.item.Item` — `getDefaultInstance()`.
- `Block` — `defaultBlockState()`.
- `net.minecraft.core.BlockPos` — `BlockPos.ZERO`, `BlockPos.containing(...)`.
- `net.minecraft.world.level.Level` — `getBlockState`, `setBlock`, `getBlockEntity`, `addFreshEntity`.
- `net.minecraft.world.entity.Entity` — `addFreshEntity`, `setPos`, `remove(RemovalReason)`.
- `net.minecraft.world.item.Items` — vanilla item constants.
- `net.minecraft.world.item.ItemStack` — `ItemStack(Item)`, `setCount`, `getCount`.
- `net.minecraft.nbt.CompoundTag` — `putInt`, `getInt`, `putString`, `getString`, `putBoolean`, `getBoolean`.
- `net.minecraft.network.chat.Component` — `Component.literal(...)`.
- `net.minecraft.world.entity.player.Player` — `getInventory()`, `add(ItemStack)`, `drop(...)`.
- `net.minecraft.world.entity.player.Inventory` — `add(ItemStack)` returns boolean, `placeItemBackInInventory`, `getSelected`, `selected`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `setChanged()`.
- `net.minecraft.world.level.block.state.BlockState` — `getValue(Property)`.
- `net.minecraft.world.level.Level` — `getBlockState(pos)`, `setBlockAndUpdate(pos, state)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `level()`, `blockPos()`.
- `net.minecraft.world.item.crafting.RecipeType` — `RecipeType.CRAFTING`, `RecipeType.SMELTING`.
- `net.minecraft.world.item.crafting.RecipeHolder` — `value()`, `id()`.
- `net.minecraft.world.item.crafting.Ingredient` — `test(stack)`.
- `net.minecraft.world.item.ItemStack` — `getOrCreateTag()`, `getTag()`, `setTag(CompoundTag)`.
- `net.minecraft.world.item.Item` — `getDescriptionId(stack)`.
- `net.minecraft.world.level.block.Block` — `getStateForPlacement(...)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `saveAdditional(CompoundTag)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `loadAdditional(CompoundTag)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `getUpdatePacket()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `handleUpdateTag(CompoundTag)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `getBlockState()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `setBlockState(BlockState)`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `getLevel()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `getBlockPos()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `isRemoved()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `remove()`.
- `net.minecraft.world.level.block.entity.BlockEntity` — `setRemoved()`.
- `onInitialize()` is called at mod init; `onInitializeClient()` does not exist on server.
- `SlimefunAddon` — extends `ModInitializer`, auto-registered via `META-INF/services/fabric.api.modInitializerV0`.

Let me look at the actual repo files now. First, let me find the claytech-rockets pack JSON and PARITY entry.Let me explore the repository structure and find the claytech-rockets pack files.
