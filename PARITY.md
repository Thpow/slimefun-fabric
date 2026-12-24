# Addon parity status & remaining work

Status of all 37 packs (core + 36 addons) as of the last green build (46 GameTests,
DataLint clean, 8,404 items / 11,183 recipes / 485 researches). Item/recipe counts
dropped because invented SoulJars repaired-spawner items were removed during
upstream-parity cleanup. Pack `description`
fields may lag behind this file — this file is authoritative.

**Work order for the cloud session**: (1) remaining core gaps, (2) "partial" packs
below, biggest gameplay loop first, (3) per-pack polish. For every mechanic: read
upstream source, implement, extend DataLint if new data, add a behavioral GameTest,
keep `./gradlew build` green. See AGENTS.md for rules + 26.3 API pitfalls.

## Core Slimefun (upstream: Slimefun/Slimefun4)
Ported: multiblock machines, electric network, cargo, GPS, androids, altar/runes,
talismans, backpacks, soulbound, guide, researches, commands. Pickaxe of
Containment recovery, Ancient Altar spawner repair, typed reinforced-spawner
placement, and broken-spawner unplaceability now match upstream through visible
`Type:` lore. Gaps: some SPECIAL machines are approximations.

## Per-addon status

| Pack | Upstream | Status | Remaining |
|---|---|---|---|
| alchimiavitae | Apeiros-46B/AlchimiaVitae | Partial | Divine Altar transmutation/crafter, Cosmic Cauldron, 9 gear infusions (currently altar displays); plants/essences |
| claytech | ClayTechTeam/ClayTech | Partial | harvest/fishing/plucking/cleaning types informational; planets don't exist (geo-mining instead); most machines data-only; Blind Sword works |
| coloredenderchests | Sefiraat/ColoredEnderChests | **Mostly done** | 16 colors share per-key inventories via ColoredEnderChestsMechanics; 4096 three-dye combos not registered (16 monochrome only); cargo support |
| crystamaehistoria | Sefiraat/CrystamaeHistoria | Partial | Realisation Altar loop works (tier gate, buds, rarity). Gaps: Chronicler Panel/storied items, spell system (staves/plates), Liquefaction Basin, runes, gilding, UNIQUE crystals, Arcane Sigils; element random instead of shard profile |
| cultivation | Sefiraat/Cultivation | Partial | plantables + breeding combines + crop sticks work. Gaps: kitchen cooking multiblock, full processing chain, tree mechanics |
| dyedbackpacks | Slimefun-Addon-Community/DyedBackpacks | Done (cosmetic) | — |
| dynatech | ProfElements/DynaTech | Partial | liquid tank, picnic basket, wireless charger, orechid, mills, growth chambers work. Gaps: tesseract item transport, full wireless energy net, automation tools |
| exoticgarden | Slimefun/ExoticGarden | Partial | 147 plantables + juicer + foods + crook work. Gaps: kitchen multiblock runtime, real tree growth, grass-drop rates tuning vs upstream |
| extragear | Slimefun-Addon-Community/ExtraGear | Done (data) | armor/sword enchant data only by design |
| extraheads | Slimefun-Addon-Community/ExtraHeads | **Done** | upstream 5% player-kill head drops with 1.8x Sword of Beheading bonus (boundary GameTest-covered), DECAPITATION recipe type. Deviation: runtime chances fixed to upstream defaults |
| extratools | Slimefun-Addon-Community/ExtraTools | Mostly done | Hammer + cobblegen wired; vaporizer/concrete factory/gold transmuter approximations |
| fluffymachines | NCBPFluffyBear/FluffyMachines | Mostly done | warp pads, 7 barrels, crank gen, foundry, ender nodes, watering can. Gaps: see `fluffymachines_mechanics` JSON for the not-wired list |
| foxymachines | GallowsDove/FoxyMachines | Partial | wind/fire staffs, healing bow, acri arcum, trimmer work. Gaps: wands, remote controller, sword abilities, improvement forge, potion mixer, gold refinery, forcefield dome, chunk loaders, custom mobs/bosses, altar ritual, ghost blocks (intentionally omitted) |
| galactifun | Slimefun-Addon-Community/Galactifun | Partial | suit equip/upgrades/oxygen + space-travel core loop: 8 planet dimensions, gravity/atmosphere/suffocation, launch pad fuel+cargo loading, rocket travel with landing chest. Gaps: assembly table 6x6 crafting (display only), planetary machinery (oxygen filler, reactors, harvesters), stargates, relics, aliens, custom worldgen. Knowledge levels done (analyzer/observatory scans, landing bump, knowledge-gated selector lore; observatory is single-block deviation, selector offers all planets rather than distance-0.25 filtering) |
| geneticchickengineering | Slimefun-Addon-Community/GeneticChickengineering | **Done** | net, resource eggs, sequencer, coop, tiered excitation chambers, and entity metadata preservation are implemented and GameTest-covered. Deviations: direct-click machines rather than GUIs/energy; runtime config fixed to upstream defaults (pain/failure off, growth disabled), so restoration/growth chambers inactive; protection hooks unavailable |
| hotbarpets | Slimefun-Addon-Community/HotbarPets | **Done** | all 31 pets registered; upstream use/production/protection abilities, sounds, and marked-arrow cleanup implemented (Creeper TNT and Shulker arrow GameTest-covered). Deviation: cross-plugin TNT protection/claim hooks are unavailable in the Fabric port |
| infinityexpansion | Mooy1/InfinityExpansion | Partial | electric path only. Gaps: Infinity Workbench 6x6 crafting, quarries, mob simulation, storage units, infinity forge/reactor |
| litexpansion | Slimefun-Addon-Community/LitExpansion | Partial | MFE/MFSU capacitors, UU-crafter, mill/smeltery mappings. Gaps: solar/generator tiers as real generators, remaining IC2 machines |
| luckyblocks | Slimefun-Addon-Community/LuckyBlocks | **Done** | full upstream surprise catalog ported: uniform roll across 49/20/16/2 luck-level pools per block type, all 51 scripted surprises (lucky gear/potions, tamed animals, TNT/anvil/chicken/XP rains, traps, void hole, Bryan/Walshrus/Reapers, golem invasion), no self-drop, fake-diamond-block re-roll, and upstream surface worldgen at the default 2% chunk chance excluding Nether/End (GameTest-covered). Deviations: runtime event-toggle/chance/world-blacklist config fixed to upstream defaults; cat variant and wolf collar randomization unavailable in MC 26.3 |
| miniblocks | TheRealEzCoins/MiniBlocks | **Done** | electric reducer/expander conversion with upstream energy config and one-second recipes (GameTest-covered); placement of mini heads is cosmetic as upstream. Deviation: shared machine-menu layout rather than upstream custom GUI layout |
| mobcapturer | Slimefun-Addon-Community/MobCapturer | Mostly done | cannon hitscan + pellet + NBT-faithful eggs. Gaps: upstream protection/claim hooks, ignore-list config |
| networks | Sefiraat/Networks | Mostly done | controller scan, grid GUIs, cell/import/export/trash/greedy/monitor/vacuum. Gaps: network power/capacitors, grabber/pusher, wireless, control X/V, auto-crafters + blueprints, quantum storage, remotes, probe/crayon/configurator, crafting-grid crafting |
| potionexpansion | Slimefun-Addon-Community/PotionExpansion | Done | sight potions show ore paths via particles |
| privatestorage | Slimefun-Addon-Community/PrivateStorage | Mostly done | StorageMechanics: persisted inventories + owner checks for safes/chests. Gap: verify all 24 tiers |
| relicsofcthonia | FN-FAL113/RelicsOfCthonia | Partial | offhand uses + voiders work. Gaps: drop-condition RNG, piglin bartering, holocron protection checks |
| sfcalc | Slimefun-Addon-Community/SFCalc | Data only | `/sfcalc` command not implemented |
| simplematerialgenerators | Slimefun-Addon-Community/SimpleMaterialGenerators | **Done** | 8 passive generators → chest above, saved progress |
| slimechem | Slimefun-Addon-Community/SlimeChem | Partial | caffeine effect; combiner/dissolver/cyclotron/RTG electric path. Gaps: full chemistry (isotope enrichment, molecule lab, element-specific behavior) |
| slimefunorechunks | Slimefun-Addon-Community/SlimefunOreChunks | Partial | geo supply distribution not implemented (chunks via GEO_MINER wiring) |
| slimefunwarfare | Seggan/SlimefunWarfare | Partial | guns, grenades, nuke, power suits + modules work. Gaps: custom machines (bullet press, explosive synthesizer, boominator, element forge/reactor), meteor attractor, radio |
| slimetinker | Sefiraat/SlimeTinker | Mostly done | fueled smeltery multiblock with tank melting/alloying/cast pouring, Tool/Armour Table assembly, Modification/Repair/Swapping stations, visible XP/leveling/promotion, modifier gameplay effects (redstone haste, lapis bonus drops composed upstream-faithfully into the drop-settling pipeline, quartz damage, diamond reflect, emerald xp, plate durability), broken-tool handling, and the full trait system: all six upstream trait-event categories ported (103 tick + 62 entity-damage + 72 player-damaged + 24 block-break + 16 durability + 12 interact = 289 handlers) with upstream damage/drop-settling/durability/kill-xp pipelines, placed-block farming prevention, haste burst, hypercube recall. Gaps: dimensionalhome charging side activates when TranscEndence dimension lands, kingsman spam visuals simplified, Networks-grid linking, protection/claim hooks, workbench crafting of dies/casts/stations. Since done: draconic stacks, silver random-enchant leveling, happy-piglin pacification, solder/unpatentablum cannot-drop |
| slimytreetaps | Slimefun-Addon-Community/SlimyTreeTaps | Partial | rubber factory/resin extractor electric. Gap: magical mirror bind/teleport, right-click taps on logs |
| souljars | Slimefun-Addon-Community/SoulJars | **Done** | empty-jar conversion, visible soul progression, filled-jar altar recipes producing typed core broken spawners, and core repair/containment loop all GameTest-covered |
| soundmuffler | Slimefun-Addon-Community/SoundMuffler | Mostly done | packet-level muffling + volume menu. Gap: energy consumption (352 J cap, 8 J/tick) |
| supreme | Slimefun-Addon-Community/Supreme | Data mostly | fabricators/tech mutation/mob tech/quarries/card generator approximated with core classes; god-tier gear abilities unimplemented |
| transcendence | Sfiguz7/TranscEndence | Partial | daxi consume-once + death refund work. Gaps: oscillator/annihilator/cycler/stabilizer/overloader machines |
| villagerutil | Slimefun-Addon-Community/VillagerUtil | **Done** | 4 wands + tokens, including upstream clickable `/resetvillager` confirmation for locked trades (GameTest-covered). Deviation: upstream `use-tokens` config is fixed to its default enabled state |

## Cross-cutting gaps (touch many packs)

- **Protection/claim hooks**: intentional deviation — upstream hooks target Bukkit
  region plugins (WorldGuard, GriefPrevention) that do not exist in this Fabric
  server-side context; vanilla spawn protection and vanilla permission checks apply
  naturally through the vanilla interaction paths the port uses.
- **Protection of mechanic registration**: `fabric.mod.json` `main` = SlimefunMod,
  SimpleMaterialGenerators, HotbarPet, SlimeChem, VillagerUtil; `slimefun:addon` =
  GeneticChickengineering, MobCapturer, RelicsOfCthonia. Everything else is manually
  invoked from `SlimefunMod.onInitialize` — check there before assuming unregistered.
- **Resource pack**: 24 addon namespaces have no item models (they use skull/fallback
  rendering). Merging more upstream packs requires per-pack license/compat review.
