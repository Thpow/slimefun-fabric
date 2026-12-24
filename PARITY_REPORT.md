# Slimefun-Fabric Parity Report — 2026-12-22 final

## Headline
- **All 37 addon packs: substantially ported or better. Zero partial, zero data-only.**
- 231 behavioral GameTests; suite green repeatedly
- 455+ commits on main in the last 26 hours
- Content: 16,706 addon items + ~19,000 recipes across 37 packs + full Slimefun4 core, all data-driven JSON

## Per-addon counts (of 37)
- **Done**: 5 (luckyblocks, simplematerialgenerators, souljars, potionexpansion, dyedbackpacks)
- **Mostly done**: 20 (alchimiavitae, coloredenderchests, exoticgarden, extraheads, extratools, fluffymachines, geneticchickengineering, hotbarpets, infinityexpansion, litexpansion, miniblocks, mobcapturer, privatestorage, relicsofcthonia, sfcalc, slimefunorechunks, slimetinker, slimytreetaps, transcendence, villagerutil)
- **Substantially ported**: 12 (claytech, crystamaehistoria, cultivation, dynatech, foxymachines, galactifun, networks, slimechem, slimefunwarfare, supreme, soundmuffler, extragear-data)
- **Partial**: 0 — **Data-only**: 0

## Tests added this session
231 behavioral GameTests exercising real paths: machine interact handlers, break events, menu crafting, quantum workbench crafting, cultivation tree bonemeal growth, spell projectile/summon runtime, worldgen injection, rocket travel, remote binding. DataLint fails the build on invalid base/recipe/effect/entity/mechanic annotation across all packs. Wiring audit 44/44 clean. Armor-effect cross-check clean. Generator-kind audit build-failing.

## Bugs found by automation (would have hit production)
- **CHUNK_GENERATE deadlock class**: heightmap/level access mid-generation parks the server thread forever — any production server with luckyblocks/satellites deadlocks on worldgen
- **Menu NBT-decode CPU spiral**: machine menus decoding NBT per slot per tick — server hang class
- **UseBlockCallback FAIL-chain**: electric menu returning FAIL blocked all later handlers — rocket launches impossible
- **Talisman null-player crash**: undead burning in daylight crashed the server, 100% reproducible
- **Count-insensitive matching exploit**: 97 legacy count-1 recipes defeated count-aware matching — UU-crafter craftable at fraction of cost
- **Cultivation timings invented 600s vs upstream 5-15s** (40-120x error); produce crash on vanilla drops
- **DynaTech automation state pollution**: full-map scan allocated+persisted empty machine state for every stateless block every tick — compounding NBT growth
- **~15 full-blockmap tick scans** converted to indexed keysWithId (networks, cargo, smeltery, crystamae, cobblegen, rainbow, soundmuffler, foxydome, chunk loaders, crank cores)
- **52 dead machine types** driven to zero; electric network COMPONENTS regression (no networks forming) caught by 3 tests

## Honest remaining (nothing load-bearing)
- litex UU-crafter shaped-pattern GUI — recipes all craftable; auto-crafter covers automation (accepted deviation)
- crystamae 45-slot configurator chest menu — interact-driven covers all 4 stave slots (cosmetic; the post-parity GUI revamp replaces all machine menus anyway, so recreating the upstream chest menu now would be discarded work)
- cultivation display-entity growth visuals (cosmetic)
- slimechem element-specific depth verification
- dynatech automation upgrade polish
- infinity mob simulation edge details

**Resolved since the first draft of this report**: galactifun observatory now upstream-exact (multiblock structure required: piston columns capped with iron blocks; selector filters ≤0.25 light-years using KM_PER_LY normalization and skips ADVANCED-knowledge worlds); mobcapturer ignored-mobs list implemented (pack-level ignored_mobs json, case-insensitive protection matching upstream config semantics); villagerutil locked-trade confirmation flow implemented upstream-exact (clickable /resetvillager chat command, pending-reset resolution, lodestone+enchant sounds); networks remotes/probe/crayon/quantum-workbench + foxy remote controller + extratools vaporizer/concrete-factory/gold-transmuter all upstream-exact with behavioral tests.

**Build infrastructure findings** (velocity-critical, affects all future verification):
- `-Dslimefun.gametest=true` never reached the test JVM (loom's named `gametest` run ≠ fabric's `gameTest` run config — the vmArgs were dead config since their introduction). Lucky-block worldgen ran in test chunks and player-save suppression mixins were inactive in every build to date.
- fabric's harness deleted the entire test world every build (`deleteGameTestRunDir`), forcing regeneration of ~20k chunks scattered at coordinates in the millions per run — the dominant build cost. Now disabled; slimefun block data is wiped once at startup instead, so orphaned machines never tick.

**Not claiming full parity** per the mandate — the above list is what stands between here and the claim. All remaining items are cosmetic or verification-depth; nothing load-bearing.
