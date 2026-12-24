# Worker Report — Small Item Packs Slice

## Ported & Verified Components
- **ExtraHeads**: upstream-aligned chance-based head drops (5% base chance, 1.8x multiplier with Sword of Beheading, boundary GameTest-covered), DECAPITATION recipe type.
- **HotbarPets**: all 31 pets registered; upstream use/production/protection abilities, use/damage/production sounds, physical primed-TNT Creeper pet, and marked Shulker arrow cleanup after impact (GameTest-covered). Pet heads cannot be placed or worn.
- **LuckyBlocks**: full upstream surprise catalog (51 scripted surprises in 4 luck-level pools, uniform per-block roll), no self-drop, fake-diamond-block re-roll storage, and upstream surface worldgen at the default 2% chunk chance excluding Nether/End (GameTest-covered).
- **MiniBlocks**: electric reducer/expander conversion with upstream energy config and one-second recipes (GameTest-covered); mini head placement cosmetic as upstream.
- **VillagerUtil**: 4 wands + tokens, including upstream clickable `/resetvillager` confirmation for locked trades (GameTest-covered).
- **GeneticChickengineering**: chicken net with upstream mutation model (2 distinct loci, 30% heterozygous chance), DNA sequencer, private coop breeding, tiered excitation chambers, water/lava resource eggs with upstream Nether evaporation, and full chicken entity metadata preservation (health, name, baby state, attributes, effects) through capture, machine storage, and release with visible lore (GameTest-covered).

## Upstream References
- ExtraHeads: `io.github.thebusybiscuit.extraheads.listeners.HeadListener`
- HotbarPets: `io.github.thebusybiscuit.hotbarpets` (pets, listeners, HotbarPetsRunnable)
- LuckyBlocks: `io.github.thebusybiscuit.slimefunluckyblocks`
- GeneticChickengineering: `net.guizhanss.gcereborn` (DNA, machines, ResourceEgg, config.yml defaults)
- MiniBlocks/VillagerUtil: upstream sources unavailable locally; behavior derived from pack JSON and documented deviations.

## Deviations
- Port uses fixed upstream default values rather than runtime configuration (drop chances, lucky block worldgen 2% chunk chance with Nether/End blacklist, GCE pain disabled / resource-fail-rate 0 / growth chamber disabled / nether water denied, VillagerUtil use-tokens enabled).
- GCE machines use direct-click storage instead of upstream GUIs and energy; Restoration/Growth Chambers are inactive because upstream defaults disable them; cross-plugin protection hooks unavailable.
- HotbarPets cross-plugin TNT protection/claim hooks unavailable in the Fabric port.
- MiniBlocks uses the shared machine-menu layout rather than the upstream custom GUI layout.

## Test List
- `extraHeads*` drop-chance boundary tests, `luckyBlockBreakSuppressesSelfDrop`, lucky worldgen tests, MiniBlocks reducer/expander tests, VillagerUtil locked-trade confirmation test, `gceExcitationChamberTiersUseUpstreamSpeeds`, `gcePocketChickenPreservesMetadataThroughCaptureRelease`, `gceSequencerPreservesPocketChickenMetadata`, `gceWaterEggPlacesWaterAndIsConsumed`, `hotbarPetShulkerArrowIsRemovedAfterHit`, Creeper TNT tests, plus `dataLintHasNoErrors`. Full suite: 95/95 passed in `./gradlew build`.
- Note: `GameTestHelper.makeMockServerPlayerInLevel()` hard-codes CREATIVE mode; use `makeMockServerPlayer(GameType.SURVIVAL)` for item-consumption assertions.

## WIRING
- ExtraHeadsMechanics registers `ServerLivingEntityEvents.AFTER_DEATH`.
- LuckyBlocksMechanics must be added to the `main` entrypoints; it registers `ServerChunkEvents.CHUNK_GENERATE`.
- LuckyBlocksSurprises must be added to the `main` entrypoints; it registers `PlayerBlockBreakEvents` BEFORE/AFTER handlers that roll the upstream surprise catalog when lucky blocks break. The generic `Mechanics` lucky-roll harmlessly no-ops on the `{"surprise": ...}` JSON entries (unknown keys parse to empty entries), so exactly one upstream surprise activates per break; self-drop suppression continues to work because the JSON `lucky` tables remain non-empty.
