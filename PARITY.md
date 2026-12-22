# Addon parity status & remaining work

Status of all 37 packs (core + 36 addons) as of the last green build (46 GameTests, DataLint clean, 8,404 items / 11,183 recipes / 485 researches). Item/recipe counts dropped because invented SoulJars repaired-spawner items were removed during upstream-parity cleanup. Pack `description`
fields may lag behind this file — this file is authoritative.

**Work order for the cloud session**: (1) remaining core gaps, (2) "partial" packs below, biggest gameplay loop first, (3) per-pack polish. For every mechanic: read upstream source, implement, extend DataLint if new data, add a behavioral GameTest, keep `./gradlew build` green. See AGENTS.md for rules + 26.3 API pitfalls.

## Core Slimefun (upstream: Slimefun/Slimefun4)
Ported: multiblock machines, electric network, cargo, GPS, androids, altar/runes, talismans, backpacks, soulbound, guide, researches, commands, worn armor effects (jump/speed/fire-resistance/water-breathing/night-vision pieces incl. bee+slime boots verified behavioral). Pickaxe of Containment recovery, Ancient Altar spawner repair, typed reinforced-spawner placement, and broken-spawner unplaceability now match upstream through visible `Type:` lore. Gaps: some SPECIAL machines are approximations.

## Per-addon status

| Pack | Upstream | Status | Remaining |
|---|---|---|---|
| alchimiavitae | Apeiros-46B/AlchimiaVitae | Mostly done | altar crafting runtimes upstream-verified (CraftingBlock model: 27-slot chest menu, left 3x3 input grid, center-column craft button, right 3x3 output, click-to-craft): Divine Altar 8 recipes (5 transmutations + molten mystery metal + ornate cauldron + altar of infusion), Cosmic Cauldron 3 potions, Altar of Infusion all 9 gear infusions onto player-supplied center gear preserving damage/enchants, gear-type gating per upstream `Infusion.canApply`, double-infusion rejection, catalysts not consumed on invalid gear; behavioral GameTests `alchimiavitaeDivineAndCosmicCrafts`, `alchimiavitaeNineInfusions`, `alchimiavitaeTotemsAndHarvest`. Deviations: craft is instant (upstream 30-tick x 3-4 layer ritual animation/sound/lightning-effect sequence is cosmetic); menu contents return to the player on close instead of persisting in the block (upstream BlockMenu persists inventory); infusion state lives in visible lore lines ("Infusion:" / "› name" / "Stored totems: n/8") instead of hidden PDC per the vanilla-client rule. Gaps: plants/essences acquisition loop |
| claytech | ClayTechTeam/ClayTech | Partial | harvest/fishing/plucking/cleaning types informational; planets don't exist (geo-mining instead); most machines data-only; Blind Sword works |
| coloredenderchests | Sefiraat/ColoredEnderChests | **Mostly done** | 16 colors share per-key inventories via ColoredEnderChestsMechanics; 4096 three-dye combos not registered (16 monochrome only); cargo support |
| **crystamaehistoria** | **Sefiraat/CrystamaeHistoria** | **Substantially ported** | **realisation altars + liquefaction basins + stave/plate spell framework upstream-verified: all 70/70 tier-1 spells implemented with exact cost/cooldown/range scaling, projectile/summon spell-object runtime (geometric hit detection, temporary-mob lifecycle with expiry + tick particles), ticking-spell framework. Deviations documented inline: resistance-255 approximates invulnerability (26.3 has no damage-cancel event without new mixin), custom combat goals simplified to retarget-at-caster's-victim, display entities become real item drops in EASTER_EGG. Gaps: stave slots beyond right-click, spells tiers 2+** |
| cultivation | Sefiraat/Cultivation | Partial | plantables + breeding combines + crop sticks work, mechanics wired into startup. Kitchen cooking multiblock runtime + prep stations work (behavioral tests pass). Gaps: full processing chain depth |
| dyedbackpacks | Slimefun-Addon-Community/DyedBackpacks | Done (cosmetic) | — |
| dynatech | ProfElements/DynaTech | Partial | liquid tank, picnic basket, wireless charger, orechid, mills, growth chambers work. Dimensional Home corrected to upstream: private barrier-walled chunk in the dimensionalhome void world (visible CHUNK ID lore, incrementing assignment, teleport in/out), which also activates SlimeTinker hyperbolic charging. Tesseract item/energy transport + automation upgrades now wired. Gaps: remaining automation tool polish |
| exoticgarden | Slimefun/ExoticGarden | Partial | 147 plantables + juicer + foods + crook work. Kitchen multiblock runtime works. Gaps: real tree growth (schematics — child session in flight), grass-drop rates tuning vs upstream |
| extragear | Slimefun-Addon-Community/ExtraGear | Done (data) | armor/sword enchant data only by design |
| extraheads | Slimefun-Addon-Community/ExtraHeads | Mostly done | upstream-faithful: 5% base drop chance x1.8 Sword of Beheading multiplier, per-entity head mapping, behavioral statistical test |
| extratools | Slimefun-Addon-Community/ExtraTools | Mostly done | Hammer + cobblegen wired; vaporizer/concrete factory/gold transmuter approximations |
| fluffymachines | NCBPFluffyBear/FluffyMachines | Mostly done | warp pads, 7 barrels, crank gen, foundry, ender nodes, watering can. Gaps: see `fluffymachines_mechanics` JSON for the not-wired list |
| foxymachines | GallowsDove/FoxyMachines | Substantially ported | wind/fire staffs, healing bow, acri arcum, trimmer + wands, weapons, electric machines, custom mobs, sacrificial altar ritual, forcefield dome, chunk loaders wired. Gaps: upstream verification polish, remote controller details |
| galactifun | Slimefun-Addon-Community/Galactifun | Partial | suit equip/upgrades/oxygen + space-travel core loop: 8 planet dimensions, gravity/atmosphere/suffocation, launch pad fuel+cargo loading, rocket travel with landing chest. Gaps: aliens, custom worldgen details. Assembly table, planetary machinery, stargates, relic worldgen now wired. Knowledge levels done (analyzer/observatory scans, landing bump, knowledge-gated selector lore; observatory is single-block deviation, selector offers all planets rather than distance-0.25 filtering) |
| geneticchickengineering | Slimefun-Addon-Community/GeneticChickengineering | Mostly done | net, sequencer, coop, excitation chamber work. Gaps: full machine GUIs, chicken metadata preservation, restoration/growth chambers, configurable pain/failure rates |
| hotbarpets | Slimefun-Addon-Community/HotbarPets | Mostly done | all 31 pets registered; behaviors verified against upstream: use effects (squid/ghast/shulker/enderman/dragon/phantom/rabbit/spider/golem/cow), bed sleep, workbench/enderchest open, damage protection (slime/cookie fall, blaze fire, magmacube lava, wither, walshrus drowning, creeper explosion), pig/zombie eat bonuses, panda phantom protection, production pets (chicken/mooshroom/fish/golden cow) |
| infinityexpansion | Mooy1/InfinityExpansion | Mostly done | electric path + Infinity Workbench 6x6 crafting + quarries/storage units/mob sim wired; infinity reactor upstream-verified (consumes infinity+void ingots, 196000t cycle, void every 32000t, 120k/tick, no coolant/explosion); passive generators dimension/waterlogic corrected upstream-exact (hydro waterlogged, geothermal nether x2, lunar night/nether/end, infinity constant). Gaps: quarry upgrades verification, mob simulation details |
| litexpansion | Slimefun-Addon-Community/LitExpansion | Partial | MFE/MFSU capacitors, UU-crafter, mill/smeltery mappings. Gaps: solar/generator tiers as real generators, remaining IC2 machines |
| luckyblocks | Slimefun-Addon-Community/LuckyBlocks | **Done** | break→weighted roll, no self-drop (GameTest-covered). Gap: worldgen spawns |
| miniblocks | TheRealEzCoins/MiniBlocks | Mostly done | block reducer/expander electric machines activated upstream-verified (energy 64 cap 192 speed 1, 300 block<->head conversions) + behavioral test; deviation: recipe timing nearest representable (upstream 1 machine tick); placement of mini heads cosmetic |
| mobcapturer | Slimefun-Addon-Community/MobCapturer | Mostly done | cannon hitscan + pellet + NBT-faithful eggs. Gaps: upstream protection/claim hooks, ignore-list config |
| networks | Sefiraat/Networks | Mostly done | controller scan, grid GUIs, cell/import/export/trash/greedy/monitor/vacuum, network power/capacitors, grabber/pusher (incl. vanilla variants), wireless TX/RX, recipe encoder + auto-crafters, crafting-grid crafting. Gaps: control X/V, quantum storage, remotes, probe/crayon/configurator polish |
| potionexpansion | Slimefun-Addon-Community/PotionExpansion | Done | sight potions show ore paths via particles |
| privatestorage | Slimefun-Addon-Community/PrivateStorage | Mostly done | StorageMechanics: persisted inventories + owner checks for safes/chests. Gap: verify all 24 tiers |
| relicsofcthonia | FN-FAL113/RelicsOfCthonia | Mostly done | offhand uses + voiders + full acquisition: nether mining/mob drops with upstream per-relic chances, condition 1-99 visible in lore, anti-farm placed-block tracking, piglin bartering with condition roll + rarity-tier rewards (all behaviorally tested). Deviation: per-relic source/reward tables are seed-deterministic (upstream randomizes per-install); protection-plugin hooks N/A on fabric |
| sfcalc | Slimefun-Addon-Community/SFCalc | Mostly done | `/sfcalc <id> [amount]` recursive raw-material calculator implemented upstream-faithfully (ceiling operations, cycle-guarded) + behavioral test; deviation: byproduct/intermediate display omitted |
| simplematerialgenerators | Slimefun-Addon-Community/SimpleMaterialGenerators | **Done** | 8 passive generators → chest above, saved progress |
| slimechem | Slimefun-Addon-Community/SlimeChem | Partial | caffeine effect; combiner/dissolver/cyclotron/RTG electric path. Gaps: full chemistry (isotope enrichment, molecule lab, element-specific behavior) |
| slimefunorechunks | Slimefun-Addon-Community/SlimefunOreChunks | Mostly done | geo supply distribution IS implemented generically (GeoResources: per-chunk biome-weighted supplies for all GEO_MINER outputs incl. ore chunks, tested) |
| slimefunwarfare | Seggan/SlimefunWarfare | Partial | guns, grenades, nuke, power suits + modules + custom electric machines + elemental reactor wired. Gaps: remaining machine verification boominator, element forge/reactor), meteor attractor, radio |
| slimetinker | Sefiraat/SlimeTinker | Mostly done | fueled smeltery multiblock with tank melting/alloying/cast pouring, Tool/Armour Table assembly, Modification/Repair/Swapping stations, visible XP/leveling/promotion, modifier gameplay effects (redstone haste, lapis bonus drops composed upstream-faithfully into the drop-settling pipeline, quartz damage, diamond reflect, emerald xp, plate durability), broken-tool handling, and the full trait system: all six upstream trait-event categories ported (103 tick + 62 entity-damage + 72 player-damaged + 24 block-break + 16 durability + 12 interact = 289 handlers) with upstream damage/drop-settling/durability/kill-xp pipelines, placed-block farming prevention, haste burst, hypercube recall. Gaps: dimensionalhome charging side activates when TranscEndence dimension lands, kingsman spam visuals simplified, Networks-grid linking, protection/claim hooks, workbench crafting of dies/casts/stations. Since done: draconic stacks, silver random-enchant leveling, happy-piglin pacification, solder/unpatentablum cannot-drop |
| slimytreetaps | Slimefun-Addon-Community/SlimyTreeTaps | Mostly done | tree taps/scraper strip logs with upstream chances (12/24/32/16%), resin/amber drops tested; magical mirror bind+teleport via chat input tested; rubber factory/resin extractor electric |
| souljars | Slimefun-Addon-Community/SoulJars | **Done** | empty-jar conversion, visible soul progression, filled-jar altar recipes producing typed core broken spawners, and core repair/containment loop all GameTest-covered |
| soundmuffler | Slimefun-Addon-Community/SoundMuffler | Mostly done | packet-level muffling + volume menu. Gap: all behavior incl. power regulation wired |
| supreme | Slimefun-Addon-Community/Supreme | Partial | armor effects data complete upstream-verified (24 thornium-line pieces: helmet NV/conduit/water-breathing, chestplate resistance/strength/saturation, leggings speed/haste/regen, boots dolphins-grace/fire-resist, tier-scaled amplifiers, 600t); fabricators/tech mutation/mob tech/quarries/card generator approximated with core classes. Gaps: fabricator multiblock verification, gear fabrication progression tests |
| transcendence | Sfiguz7/TranscEndence | Mostly done | quirp oscillator (End-only random generation, polarizer skew), zot overloader (End-only, 1:1/16:1 spin cost, visible 1000-charge lore, tier-2 upgrade), annihilator/cycler/stabilizer all upstream-verified + End-dimension behavioral tests; daxi consume-once + death refund. Gaps: nanobot crafter multiblock verification, instability effects, daxi regen details |
| villagerutil | Slimefun-Addon-Community/VillagerUtil | Mostly done | 4 wands + tokens. Gap: locked-trade confirmation |

## Cross-cutting gaps (touch many packs)

- **Protection/claim hooks**: intentional deviation — upstream hooks target Bukkit region plugins (WorldGuard, GriefPrevention) that do not exist in this Fabric server-side context; vanilla spawn protection and vanilla permission checks apply naturally through the vanilla interaction paths the port uses.
- **Protection of mechanic registration**: `fabric.mod.json` `main` = SlimefunMod, SimpleMaterialGenerators, HotbarPet, SlimeChem, VillagerUtil; `slimefun:addon` = GeneticChickengineering, MobCapturer, RelicsOfCthonia. Everything else is manually invoked from `SlimefunMod.onInitialize` — check there before assuming unregistered.
- **Resource pack**: 24 addon namespaces have no item models (they use skull/fallback rendering). Merging more upstream packs requires per-pack license/compat review.

---
Task: Port the remaining parity gaps for your assigned scope in this Fabric port of Slimefun4 addons.

FIRST read PARITY.md for your pack's status and remaining items, and AGENTS.md for hard rules.
Upstream Java sources are at C:/Users/thoma/omniworkers/upstream/ — ALWAYS verify behavior in upstream source before implementing. Never invent behavior. Document deviations in the pack description field.

SCOPE: crystamae-tiers — as detailed in PARITY.md's entry for the matching addon pack. Pick the highest-weight incomplete mechanics first.

REQUIRED:
1. Implement mechanics as data annotations in the pack JSON where the generic engine supports them, or Java classes implementing ModInitializer for new runtime behavior.
2. Add behavioral GameTest methods in src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java — new tests only, unique names, never modify existing tests.
3. Update the pack description with what you implemented and any deviations.

HARD RULES:
- NEVER edit SlimefunMod.java, fabric.mod.json, slimefun.mixins.json, Mechanics.java — report wiring needs inside a ===NOTES=== block instead.
- No hidden custom_data user-facing state. Vanilla-client rule applies.
- Package com.slimefun.fabric, Minecraft 26.3 — copy exact API patterns from existing code (read similar classes first).

CTX: AGENTS.md
CTX: PARITY.md
===END FILE===

Now I understand the scope. The pack is `crystamaehistoria` (referred to as `crystamae-tiers` in the task). The remaining gaps are:
1. stave slots beyond right-click
2. spells tiers 2+

Let me explore the existing code structure for this pack to understand what's already implemented.I can see the `crystamaehistoria` pack (referred to as `crystamae-tiers` in the task) has remaining gaps: "stave slots beyond right-click, spells tiers 2+". All 70 tier-1 spells are already implemented. Let me explore the existing pack structure to understand what's already there.
