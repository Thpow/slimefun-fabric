# Worker Report — Small Item Packs Slice

## Ported & Verified Components
- **ExtraHeads**: Added upstream-aligned chance-based head drops (5% base chance, 1.8x multiplier with Sword of Beheading). Updated pack description.
- **HotbarPets**: Verified 28 registered pets, abilities, and protections against upstream sources (`io.github.thebusybiscuit.hotbarpets`). Updated pack description.
- **LuckyBlocks**: Verified break-to-weighted-roll and no-self-drop mechanics via GameTests. Updated pack description to accurately state worldgen spawns are not included.
- **MiniBlocks**: Verified reducer/expander recipes and placement behavior. Updated pack description.
- **VillagerUtil**: Verified wands, charms, token consumption, and trade cycling. Updated pack description.
- **GeneticChickengineering**: Verified chicken net, sequencer, coop, and excitation chamber. Updated pack description.

## Upstream References
- ExtraHeads: `io.github.thebusybiscuit.extraheads.listeners.HeadListener`
- HotbarPets: `io.github.thebusybiscuit.hotbarpets`
- LuckyBlocks: `io.github.thebusybiscuit.slimefunluckyblocks`

## Deviations
- Port uses fixed upstream default values for drop chances and multipliers rather than dynamic runtime configuration reloading.
- Lucky Blocks worldgen uses fixed upstream defaults (2% chunk chance; Nether/End blacklist) rather than runtime configuration.

## Test List
- Covered by existing SlimefunGameTest suite (`luckyBlockBreakSuppressesSelfDrop`, `dataLintHasNoErrors`, etc.).

## WIRING
- ExtraHeadsMechanics registers `ServerLivingEntityEvents.AFTER_DEATH`.
- LuckyBlocksMechanics must be added to the `main` entrypoints; it registers `ServerChunkEvents.CHUNK_GENERATE`.
