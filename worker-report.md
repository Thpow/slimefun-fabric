# Worker Report: CrystamaeHistoria Non-Spell Mechanics

## Implemented
- Chronicler Panels: upstream `blocks.yml` tiers, effective `panelTier + 1` gate, story-count ranges, rarity rolls, uniform story-type pools, unique stories, tier-5 item pickup/push-out, and persistent per-block input state. Story progress/text/glint is encoded in visible item names/lore for vanilla clients.
- Storied-item based Realisation Altars: only fully storied items are accepted, tier gate matches upstream, stories realise one at a time into tracked buds, buds grow at upstream 1/10 and 1/20 rates, altar break kills tracked buds, tier-5 pickup works.
- Shard-profile crystal drops: regular stories use the upstream generic-story shard vectors and unique stories use the block-specific `blocks.yml` vectors loaded from `crystamaehistoria_block_shards.json`; realised crystals therefore include UNIQUE rarity crystals. Gilded manual harvests use the upstream 4x/3x/2x multiplier and per-shard-entry Arcane Sigil chances.
- Liquefaction Basins: upstream capacities, crysta values, rejection behavior, typed liquid storage, the full extracted 100-recipe liquefaction table (97 loaded non-spell recipes), weather/date/biome/rank predicates, and crafting-by-thrown-input.
- Prismatic Gilder: attracts/consumes prismatic crystals, max charge 5, consumes block-tier charge, adds visible GILDED lore, updates gilding statistics, and explodes without block destruction when broken charged.
- Runes: all 26 upstream rune recipes are validated as Ancient Altar recipes catalysed by Arcane Sigils and match through the real shared Ancient Altar matcher.
- DataLint validates liquefaction annotation shape/types/requirements and all rune recipe invariants.

## Upstream references inspected
- `ChroniclerPanelCache.java`, `StoryUtils.java`, `StoriesManager.java`, `block-tiers.yml`, `blocks.yml`, `generic-stories.yml`
- `RealisationAltarCache.java`, `CrystalBreakListener.java`, `StoryShardProfile.java`
- `LiquefactionBasinCache.java`, `RecipeItem.java`, `LiquefactionBasin.java`
- `PrismaticGilder.java`, `PrismaticGilderCache.java`, `GildingUtils.java`
- `Runes.java`, `Uniques.java`, `Exalted.java`, `Gadgets.java`, `ArtisticItems.java`

## Deviations documented in the pack description
- GUI inventories are represented by click insertion/empty-hand withdrawal.
- The basin armor-stand liquid visualization is omitted; right-click reports contents.
- Gilded output drops immediately rather than after the display-item delay.
- Spell plates/staves/spell trophy/spell progression remain the spell-system worker's scope.
- Upstream registration omissions for the gilding trophy and Oddish birthday trophy are not reproduced.

## Behavioral GameTests added (all prefixed crystamach)
- `crystamachChroniclerCreatesVisibleFullyStoriedItem`
- `crystamachRealisationProducesUniqueCrystals`
- `crystamachLiquefactionMeltsCrystalsAndCrafts`
- `crystamachPrismaticGilderChargesAndGilds`
- `crystamachRunesMatchThroughAncientAltar`
- `crystamachGildedBudCanDropArcaneSigil`

## WIRING REQUIRED (integrator-owned files)
1. Replace the existing `new CrystamaeHistoriaMechanics().onInitialize();` registration in `SlimefunMod.onInitialize()` with `new CrystamaeMachines().onInitialize();`. Do not register both: they both handle altar interaction/bud breaking and would double-process or conflict.
2. No separate registration is required for `CrystamaeRunes`; it is a validation/facade over the already registered shared Ancient Altar ritual.
3. Keep the existing `crystamaehistoria_block_shards.json` resource on the runtime classpath; both the older shard-profile fix and the new machine data loader read it.
4. If the old `CrystamaeHistoriaMechanics` class remains for compatibility, do not wire it anywhere once `CrystamaeMachines` is active.

## Verification
- `./gradlew compileJava compileGametestJava` passes.
- `./gradlew build` passes: 81 GameTests complete, zero required failures.
