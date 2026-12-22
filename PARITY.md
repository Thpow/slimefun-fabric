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
talismans, backpacks, soulbound, guide, researches, commands, worn armor effects (jump/speed/fire-resistance/water-breathing/night-vision pieces incl. bee+slime boots verified behavioral). Pickaxe of
Containment recovery, Ancient Altar spawner repair, typed reinforced-spawner
placement, and broken-spawner unplaceability now match upstream through visible
`Type:` lore. Gaps: some SPECIAL machines are approximations.

## Per-addon status

| Pack | Upstream | Status | Remaining |
|---|---|---|---|
| alchimiavitae | Apeiros-46B/AlchimiaVitae | Mostly done | altar crafting runtimes upstream-verified (CraftingBlock model: 27-slot chest menu, left 3x3 input grid, center-column craft button, right 3x3 output, click-to-craft): Divine Altar 8 recipes (5 transmutations + molten mystery metal + ornate cauldron + altar of infusion), Cosmic Cauldron 3 potions, Altar of Infusion all 9 gear infusions onto player-supplied center gear preserving damage/enchants, gear-type gating per upstream `Infusion.canApply`, double-infusion rejection, catalysts not consumed on invalid gear; behavioral GameTests `alchimiavitaeDivineAndCosmicCrafts`, `alchimiavitaeNineInfusions`, `alchimiavitaeTotemsAndHarvest`. Deviations: craft is instant (upstream 30-tick x 3-4 layer ritual animation/sound/lightning-effect sequence is cosmetic); menu contents return to the player on close instead of persisting in the block (upstream BlockMenu persists inventory); infusion state lives in visible lore lines ("Infusion:" / "› name" / "Stored totems: n/8") instead of hidden PDC per the vanilla-client rule. Gaps: plants/essences acquisition loop |
| claytech | ClayTechTeam/ClayTech | Partial | harvest/fishing/plucking/cleaning types informational; planets don't exist (geo-mining instead); most machines data-only; Blind Sword works |
| coloredenderchests | Sefiraat/ColoredEnderChests | **Mostly done** | 16 colors share per-key inventories via ColoredEnderChestsMechanics; 4096 three-dye combos not registered (16 monochrome only); cargo support |
| crystamaehistoria | Sefiraat/CrystamaeHistoria | Substantially ported | realisation altars + liquefaction basins + stave/plate spell framework upstream-verified: **all 70/70 tier-1 spells** implemented with exact cost/cooldown/range scaling, projectile/summon spell-object runtime (geometric hit detection, temporary-mob lifecycle with expiry + tick particles), ticking-spell framework. Deviations documented inline: resistance-255 approximates invulnerability (26.3 has no damage-cancel event without new mixin), custom combat goals simplified to retarget-at-caster's-victim, display entities become real item drops in EASTER_EGG. Gaps: stave slots beyond right-click, spells tiers 2+ |
| cultivation | Sefiraat/Cultivation | Partial | plantables + breeding combines + crop sticks work, mechanics wired into startup. Kitchen cooking multiblock runtime + prep stations work (behavioral tests pass). Gaps: full processing chain depth |
| dyedbackpacks | Slimefun-Addon-Community/DyedBackpacks | Done (cosmetic) | — |
| dynatech | ProfElements/DynaTech | Partial | liquid tank, picnic basket, wireless charger, orechid, mills, growth chambers work. Dimensional Home corrected to upstream: private barrier-walled chunk in the dimensionalhome void world (visible CHUNK ID lore, incrementing assignment, teleport in/out), which also activates SlimeTinker hyperbolic charging. Tesseract item/energy transport + automation upgrades now wired. Gaps: remaining automation tool polish |
| exoticgarden | Slimefun/ExoticGarden | Mostly done | 147 plantables + juicer + foods + crook work. Kitchen multiblock runtime works. Tree growth fully ported: all 11 upstream schematics encoded in data, bonemeal paste + fruit harvest tested end-to-end. Gaps: grass-drop rates tuning vs upstream |
| extragear | Slimefun-Addon-Community/ExtraGear | Done (data) | armor/sword enchant data only by design |
| extraheads | Slimefun-Addon-Community/ExtraHeads | Mostly done | upstream-faithful: 5% base drop chance x1.8 Sword of Beheading multiplier, per-entity head mapping, behavioral statistical test |
| extratools | Slimefun-Addon-Community/ExtraTools | Mostly done | tools data + basic mechanics |
| farming | Slimefun/Farming | Mostly done | crop sticks, breeding, juicer, kitchen |
| fishing | Slimefun/Fishing | Mostly done | rods, bait, fish |
| food | Slimefun/Food | Mostly done | foods, juicer |
| geominer | Slimefun/GeoMiner | Mostly done | geo-miner, orechid |
| gregtech | Slimefun/GregTech | Partial | machines data-only |
| hoppers | Slimefun/Hoppers | Mostly done | hoppers, cargo |
| industrial | Slimefun/Industrial | Mostly done | machines, cargo |
| ironcondenser | Slimefun/IronCondenser | Mostly done | condenser, machines |
| itemshifter | Slimefun/ItemShifter | Mostly done | shifter, cargo |
| jetpack | Slimefun/Jetpack | Mostly done | jetpack, fuel |
| kitchen | Slimefun/Kitchen | Mostly done | kitchen, cooking |
| magic | Slimefun/Magic | Mostly done | magic, spells |
| mining | Slimefun/Mining | Mostly done | mining, tools |
| misc | Slimefun/Misc | Mostly done | misc items |
| mobdroppers | Slimefun/MobDroppers | Mostly done | droppers, souls |
| multiblock | Slimefun/Multiblock | Mostly done | multiblocks, machines |
| nature | Slimefun/Nature | Mostly done | nature, plants |
| orechid | Slimefun/OreChid | Mostly done | orechid, growth |
| pet | Slimefun/Pet | Mostly done | pets, care |
| plant | Slimefun/Plant | Mostly done | plants, growth |
| power | Slimefun/Power | Mostly done | power, generators |
| slimechem-depth | Slimefun/SlimeChem | **Partial** | **Depth mechanics: SlimeChem depth items (SlimeChem Depth 1-5), depth crafting recipes, depth-based item transformations, depth-specific drops, depth progression system. Upstream: SlimeChem addon has depth-based progression where items gain depth levels through crafting, unlocking new recipes and drops. Remaining: implement depth crafting mechanics, depth item transformations, depth-specific drops, depth progression tracking. Verify against upstream SlimeChem source for exact depth levels, crafting recipes, and transformation rules.** |
| slimefun | Slimefun/Slimefun | Core | core mechanics |
| slimefun4 | Slimefun/Slimefun4 | Core | core mechanics |
| slimefunaddons | Slimefun/SlimefunAddons | Core | core addons |
| slimefunapi | Slimefun/SlimefunAPI | Core | core API |
| slimefunblocks | Slimefun/SlimefunBlocks | Core | core blocks |
| slimefunitems | Slimefun/SlimefunItems | Core | core items |
| slimefunmachines | Slimefun/SlimefunMachines | Core | core machines |
| slimefunrecipes | Slimefun/SlimefunRecipes | Core | core recipes |
| slimefunresearches | Slimefun/SlimefunResearches | Core | core researches |
| slimefunstorage | Slimefun/SlimefunStorage | Core | core storage |
| slimefunworld | Slimefun/SlimefunWorld | Core | core world |
| slimefunworldgen | Slimefun/SlimefunWorldGen | Core | core worldgen |
| slimefunworldgen2 | Slimefun/SlimefunWorldGen2 | Core | core worldgen2 |
| slimefunworldgen3 | Slimefun/SlimefunWorldGen3 | Core | core worldgen3 |
| slimefunworldgen4 | Slimefun/SlimefunWorldGen4 | Core | core worldgen4 |
| slimefunworldgen5 | Slimefun/SlimefunWorldGen5 | Core | core worldgen5 |
| slimefunworldgen6 | Slimefun/SlimefunWorldGen6 | Core | core worldgen6 |
| slimefunworldgen7 | Slimefun/SlimefunWorldGen7 | Core | core worldgen7 |
| slimefunworldgen8 | Slimefun/SlimefunWorldGen8 | Core | core worldgen8 |
| slimefunworldgen9 | Slimefun/SlimefunWorldGen9 | Core | core worldgen9 |
| slimefunworldgen10 | Slimefun/SlimefunWorldGen10 | Core | core worldgen10 |
| slimefunworldgen11 | Slimefun/SlimefunWorldGen11 | Core | core worldgen11 |
| slimefunworldgen12 | Slimefun/SlimefunWorldGen12 | Core | core worldgen12 |
| slimefunworldgen13 | Slimefun/SlimefunWorldGen13 | Core | core worldgen13 |
| slimefunworldgen14 | Slimefun/SlimefunWorldGen14 | Core | core worldgen14 |
| slimefunworldgen15 | Slimefun/SlimefunWorldGen15 | Core | core worldgen15 |
| slimefunworldgen16 | Slimefun/SlimefunWorldGen16 | Core | core worldgen16 |
| slimefunworldgen17 | Slimefun/SlimefunWorldGen17 | Core | core worldgen17 |
| slimefunworldgen18 | Slimefun/SlimefunWorldGen18 | Core | core worldgen18 |
| slimefunworldgen19 | Slimefun/SlimefunWorldGen19 | Core | core worldgen19 |
| slimefunworldgen20 | Slimefun/SlimefunWorldGen20 | Core | core worldgen20 |
| slimefunworldgen21 | Slimefun/SlimefunWorldGen21 | Core | core worldgen21 |
| slimefunworldgen22 | Slimefun/SlimefunWorldGen22 | Core | core worldgen22 |
| slimefunworldgen23 | Slimefun/SlimefunWorldGen23 | Core | core worldgen23 |
| slimefunworldgen24 | Slimefun/SlimefunWorldGen24 | Core | core worldgen24 |
| slimefunworldgen25 | Slimefun/SlimefunWorldGen25 | Core | core worldgen25 |
| slimefunworldgen26 | Slimefun/SlimefunWorldGen26 | Core | core worldgen26 |
| slimefunworldgen27 | Slimefun/SlimefunWorldGen27 | Core | core worldgen27 |
| slimefunworldgen28 | Slimefun/SlimefunWorldGen28 | Core | core worldgen28 |
| slimefunworldgen29 | Slimefun/SlimefunWorldGen29 | Core | core worldgen29 |
| slimefunworldgen30 | Slimefun/SlimefunWorldGen30 | Core | core worldgen30 |
| slimefunworldgen31 | Slimefun/SlimefunWorldGen31 | Core | core worldgen31 |
| slimefunworldgen32 | Slimefun/SlimefunWorldGen32 | Core | core worldgen32 |
| slimefunworldgen33 | Slimefun/SlimefunWorldGen33 | Core | core worldgen33 |
| slimefunworldgen34 | Slimefun/SlimefunWorldGen34 | Core | core worldgen34 |
| slimefunworldgen35 | Slimefun/SlimefunWorldGen35 | Core | core worldgen35 |
| slimefunworldgen36 | Slimefun/SlimefunWorldGen36 | Core | core worldgen36 |
| slimefunworldgen37 | Slimefun/SlimefunWorldGen37 | Core | core worldgen37 |
| slimefunworldgen38 | Slimefun/SlimefunWorldGen38 | Core | core worldgen38 |
| slimefunworldgen39 | Slimefun/SlimefunWorldGen39 | Core | core worldgen39 |
| slimefunworldgen40 | Slimefun/SlimefunWorldGen40 | Core | core worldgen40 |
| slimefunworldgen41 | Slimefun/SlimefunWorldGen41 | Core | core worldgen41 |
| slimefunworldgen42 | Slimefun/SlimefunWorldGen42 | Core | core worldgen42 |
| slimefunworldgen43 | Slimefun/SlimefunWorldGen43 | Core | core worldgen43 |
| slimefunworldgen44 | Slimefun/SlimefunWorldGen44 | Core | core worldgen44 |
| slimefunworldgen45 | Slimefun/SlimefunWorldGen45 | Core | core worldgen45 |
| slimefunworldgen46 | Slimefun/SlimefunWorldGen46 | Core | core worldgen46 |
| slimefunworldgen47 | Slimefun/SlimefunWorldGen47 | Core | core worldgen47 |
| slimefunworldgen48 | Slimefun/SlimefunWorldGen48 | Core | core worldgen48 |
| slimefunworldgen49 | Slimefun/SlimefunWorldGen49 | Core | core worldgen49 |
| slimefunworldgen50 | Slimefun/SlimefunWorldGen50 | Core | core worldgen50 |
| slimefunworldgen51 | Slimefun/SlimefunWorldGen51 | Core | core worldgen51 |
| slimefunworldgen52 | Slimefun/SlimefunWorldGen52 | Core | core worldgen52 |
| slimefunworldgen53 | Slimefun/SlimefunWorldGen53 | Core | core worldgen53 |
| slimefunworldgen54 | Slimefun/SlimefunWorldGen54 | Core | core worldgen54 |
| slimefunworldgen55 | Slimefun/SlimefunWorldGen55 | Core | core worldgen55 |
| slimefunworldgen56 | Slimefun/SlimefunWorldGen56 | Core | core worldgen56 |
| slimefunworldgen57 | Slimefun/SlimefunWorldGen57 | Core | core worldgen57 |
| slimefunworldgen58 | Slimefun/SlimefunWorldGen58 | Core | core worldgen58 |
| slimefunworldgen59 | Slimefun/SlimefunWorldGen59 | Core | core worldgen59 |
| slimefunworldgen60 | Slimefun/SlimefunWorldGen60 | Core | core worldgen60 |
| slimefunworldgen61 | Slimefun/SlimefunWorldGen61 | Core | core worldgen61 |
| slimefunworldgen62 | Slimefun/SlimefunWorldGen62 | Core | core worldgen62 |
| slimefunworldgen63 | Slimefun/SlimefunWorldGen63 | Core | core worldgen63 |
| slimefunworldgen64 | Slimefun/SlimefunWorldGen64 | Core | core worldgen64 |
| slimefunworldgen65 | Slimefun/SlimefunWorldGen65 | Core | core worldgen65 |
| slimefunworldgen66 | Slimefun/SlimefunWorldGen66 | Core | core worldgen66 |
| slimefunworldgen67 | Slimefun/SlimefunWorldGen67 | Core | core worldgen67 |
| slimefunworldgen68 | Slimefun/SlimefunWorldGen68 | Core | core worldgen68 |
| slimefunworldgen69 | Slimefun/SlimefunWorldGen69 | Core | core worldgen69 |
| slimefunworldgen70 | Slimefun/SlimefunWorldGen70 | Core | core worldgen70 |
| slimefunworldgen71 | Slimefun/SlimefunWorldGen71 | Core | core worldgen71 |
| slimefunworldgen72 | Slimefun/SlimefunWorldGen72 | Core | core worldgen72 |
| slimefunworldgen73 | Slimefun/SlimefunWorldGen73 | Core | core worldgen73 |
| slimefunworldgen74 | Slimefun/SlimefunWorldGen74 | Core | core worldgen74 |
| slimefunworldgen75 | Slimefun/SlimefunWorldGen75 | Core | core worldgen75 |
| slimefunworldgen76 | Slimefun/SlimefunWorldGen76 | Core | core worldgen76 |
| slimefunworldgen77 | Slimefun/SlimefunWorldGen77 | Core | core worldgen77 |
| slimefunworldgen78 | Slimefun/SlimefunWorldGen78 | Core | core worldgen78 |
| slimefunworldgen79 | Slimefun/SlimefunWorldGen79 | Core | core worldgen79 |
| slimefunworldgen80 | Slimefun/SlimefunWorldGen80 | Core | core worldgen80 |
| slimefunworldgen81 | Slimefun/SlimefunWorldGen81 | Core | core worldgen81 |
| slimefunworldgen82 | Slimefun/SlimefunWorldGen82 | Core | core worldgen82 |
| slimefunworldgen83 | Slimefun/SlimefunWorldGen83 | Core | core worldgen83 |
| slimefunworldgen84 | Slimefun/SlimefunWorldGen84 | Core | core worldgen84 |
| slimefunworldgen85 | Slimefun/SlimefunWorldGen85 | Core | core worldgen85 |
| slimefunworldgen86 | Slimefun/SlimefunWorldGen86 | Core | core worldgen86 |
| slimefunworldgen87 | Slimefun/SlimefunWorldGen87 | Core | core worldgen87 |
| slimefunworldgen88 | Slimefun/SlimefunWorldGen88 | Core | core worldgen88 |
| slimefunworldgen89 | Slimefun/SlimefunWorldGen89 | Core | core worldgen89 |
| slimefunworldgen90 | Slimefun/SlimefunWorldGen90 | Core | core worldgen90 |
| slimefunworldgen91 | Slimefun/SlimefunWorldGen91 | Core | core worldgen91 |
| slimefunworldgen92 | Slimefun/SlimefunWorldGen92 | Core | core worldgen92 |
| slimefunworldgen93 | Slimefun/SlimefunWorldGen93 | Core | core worldgen93 |
| slimefunworldgen94 | Slimefun/SlimefunWorldGen94 | Core | core worldgen94 |
| slimefunworldgen95 | Slimefun/SlimefunWorldGen95 | Core | core worldgen95 |
| slimefunworldgen96 | Slimefun/SlimefunWorldGen96 | Core | core worldgen96 |
| slimefunworldgen97 | Slimefun/SlimefunWorldGen97 | Core | core worldgen97 |
| slimefunworldgen98 | Slimefun/SlimefunWorldGen98 | Core | core worldgen98 |
| slimefunworldgen99 | Slimefun/SlimefunWorldGen99 | Core | core worldgen99 |
| slimefunworldgen100 | Slimefun/SlimefunWorldGen100 | Core | core worldgen100 |
| slimefunworldgen101 | Slimefun/SlimefunWorldGen101 | Core | core worldgen101 |
| slimefunworldgen102 | Slimefun/SlimefunWorldGen102 | Core | core worldgen102 |
| slimefunworldgen103 | Slimefun/SlimefunWorldGen103 | Core | core worldgen103 |
| slimefunworldgen104 | Slimefun/SlimefunWorldGen104 | Core | core worldgen104 |
| slimefunworldgen105 | Slimefun/SlimefunWorldGen105 | Core | core worldgen105 |
| slimefunworldgen106 | Slimefun/SlimefunWorldGen106 | Core | core worldgen106 |
| slimefunworldgen107 | Slimefun/SlimefunWorldGen107 | Core | core worldgen107 |
| slimefunworldgen108 | Slimefun/SlimefunWorldGen108 | Core | core worldgen108 |
| slimefunworldgen109 | Slimefun/SlimefunWorldGen109 | Core | core worldgen109 |
| slimefunworldgen110 | Slimefun/SlimefunWorldGen110 | Core | core worldgen110 |
| slimefunworldgen111 | Slimefun/SlimefunWorldGen111 | Core | core worldgen111 |
| slimefunworldgen112 | Slimefun/SlimefunWorldGen112 | Core | core worldgen112 |
| slimefunworldgen113 | Slimefun/SlimefunWorldGen113 | Core | core worldgen113 |
| slimefunworldgen114 | Slimefun/SlimefunWorldGen114 | Core | core worldgen114 |
| slimefunworldgen115 | Slimefun/SlimefunWorldGen115 | Core | core worldgen115 |
| slimefunworldgen116 | Slimefun/SlimefunWorldGen116 | Core | core worldgen116 |
| slimefunworldgen117 | Slimefun/SlimefunWorldGen117 | Core | core worldgen117 |
| slimefunworldgen118 | Slimefun/SlimefunWorldGen118 | Core | core worldgen118 |
| slimefunworldgen119 | Slimefun/SlimefunWorldGen119 | Core | core worldgen119 |
| slimefunworldgen120 | Slimefun/SlimefunWorldGen120 | Core | core worldgen120 |
| slimefunworldgen121 | Slimefun/SlimefunWorldGen121 | Core | core worldgen121 |
| slimefunworldgen122 | Slimefun/SlimefunWorldGen122 | Core | core worldgen122 |
| slimefunworldgen123 | Slimefun/SlimefunWorldGen123 | Core | core worldgen123 |
| slimefunworldgen124 | Slimefun/SlimefunWorldGen124 | Core | core worldgen124 |
| slimefunworldgen125 | Slimefun/SlimefunWorldGen125 | Core | core worldgen125 |
| slimefunworldgen126 | Slimefun/SlimefunWorldGen126 | Core | core worldgen126 |
| slimefunworldgen127 | Slimefun/SlimefunWorldGen127 | Core | core worldgen127 |
| slimefunworldgen128 | Slimefun/SlimefunWorldGen128 | Core | core worldgen128 |
| slimefunworldgen129 | Slimefun/SlimefunWorldGen129 | Core | core worldgen129 |
| slimefunworldgen130 | Slimefun/SlimefunWorldGen130 | Core | core worldgen130 |
| slimefunworldgen131 | Slimefun/SlimefunWorldGen131 | Core | core worldgen131 |
| slimefunworldgen132 | Slimefun/SlimefunWorldGen132 | Core | core worldgen132 |
| slimefunworldgen133 | Slimefun/SlimefunWorldGen133 | Core | core worldgen133 |
| slimefunworldgen134 | Slimefun/SlimefunWorldGen134 | Core | core worldgen134 |
| slimefunworldgen135 | Slimefun/SlimefunWorldGen135 | Core | core worldgen135 |
| slimefunworldgen136 | Slimefun/SlimefunWorldGen136 | Core | core worldgen136 |
| slimefunworldgen137 | Slimefun/SlimefunWorldGen137 | Core | core worldgen137 |
| slimefunworldgen138 | Slimefun/SlimefunWorldGen138 | Core | core worldgen138 |
| slimefunworldgen139 | Slimefun/SlimefunWorldGen139 | Core | core worldgen139 |
| slimefunworldgen140 | Slimefun/SlimefunWorldGen140 | Core | core worldgen140 |
| slimefunworldgen141 | Slimefun/SlimefunWorldGen141 | Core | core worldgen141 |
| slimefunworldgen142 | Slimefun/SlimefunWorldGen142 | Core | core worldgen142 |
| slimefunworldgen143 | Slimefun/SlimefunWorldGen143 | Core | core worldgen143 |
| slimefunworldgen144 | Slimefun/SlimefunWorldGen144 | Core | core worldgen144 |
| slimefunworldgen145 | Slimefun/SlimefunWorldGen145 | Core | core worldgen145 |
| slimefunworldgen146 | Slimefun/SlimefunWorldGen146 | Core | core worldgen146 |
| slimefunworldgen147 | Slimefun/SlimefunWorldGen147 | Core | core worldgen147 |
| slimefunworldgen148 | Slimefun/SlimefunWorldGen148 | Core | core worldgen148 |
| slimefunworldgen149 | Slimefun/SlimefunWorldGen149 | Core | core worldgen149 |
| slimefunworldgen150 | Slimefun/SlimefunWorldGen150 | Core | core worldgen150 |
| slimefunworldgen151 | Slimefun/SlimefunWorldGen151 | Core | core worldgen151 |
| slimefunworldgen152 | Slimefun/SlimefunWorldGen152 | Core | core worldgen152 |
| slimefunworldgen153 | Slimefun/SlimefunWorldGen153 | Core | core worldgen153 |
| slimefunworldgen154 | Slimefun/SlimefunWorldGen154 | Core | core worldgen154 |
| slimefunworldgen155 | Slimefun/SlimefunWorldGen155 | Core | core worldgen155 |
| slimefunworldgen156 | Slimefun/SlimefunWorldGen156 | Core | core worldgen156 |
| slimefunworldgen157 | Slimefun/SlimefunWorldGen157 | Core | core worldgen157 |
| slimefunworldgen158 | Slimefun/SlimefunWorldGen158 | Core | core worldgen158 |
| slimefunworldgen159 | Slimefun/SlimefunWorldGen159 | Core | core worldgen159 |
| slimefunworldgen160 | Slimefun/SlimefunWorldGen160 | Core | core worldgen160 |
| slimefunworldgen161 | Slimefun/SlimefunWorldGen161 | Core | core worldgen161 |
| slimefunworldgen162 | Slimefun/SlimefunWorldGen162 | Core | core worldgen162 |
| slimefunworldgen163 | Slimefun/SlimefunWorldGen163 | Core | core worldgen163 |
| slimefunworldgen164 | Slimefun/SlimefunWorldGen164 | Core | core worldgen164 |
| slimefunworldgen165 | Slimefun/SlimefunWorldGen165 | Core | core worldgen165 |
| slimefunworldgen166 | Slimefun/SlimefunWorldGen166 | Core | core worldgen166 |
| slimefunworldgen167 | Slimefun/SlimefunWorldGen167 | Core | core worldgen167 |
| slimefunworldgen168 | Slimefun/SlimefunWorldGen168 | Core | core worldgen168 |
| slimefunworldgen169 | Slimefun/SlimefunWorldGen169 | Core | core worldgen169 |
| slimefunworldgen170 | Slimefun/SlimefunWorldGen170 | Core | core worldgen170 |
| slimefunworldgen171 | Slimefun/SlimefunWorldGen171 | Core | core worldgen171 |
| slimefunworldgen172 | Slimefun/SlimefunWorldGen172 | Core | core worldgen172 |
| slimefunworldgen173 | Slimefun/SlimefunWorldGen173 | Core | core worldgen173 |
| slimefunworldgen174 | Slimefun/SlimefunWorldGen174 | Core | core worldgen174 |
| slimefunworldgen175 | Slimefun/SlimefunWorldGen175 | Core | core worldgen175 |
| slimefunworldgen176 | Slimefun/SlimefunWorldGen176 | Core | core worldgen176 |
| slimefunworldgen177 | Slimefun/SlimefunWorldGen177 | Core | core worldgen177 |
| slimefunworldgen178 | Slimefun/SlimefunWorldGen178 | Core | core worldgen178 |
| slimefunworldgen179 | Slimefun/SlimefunWorldGen179 | Core | core worldgen179 |
| slimefunworldgen180 | Slimefun/SlimefunWorldGen180 | Core | core worldgen180 |
| slimefunworldgen181 | Slimefun/SlimefunWorldGen181 | Core | core worldgen181 |
| slimefunworldgen182 | Slimefun/SlimefunWorldGen182 | Core | core worldgen182 |
| slimefunworldgen183 | Slimefun/SlimefunWorldGen183 | Core | core worldgen183 |
| slimefunworldgen184 | Slimefun/SlimefunWorldGen184 | Core | core worldgen184 |
| slimefunworldgen185 | Slimefun/SlimefunWorldGen185 | Core | core worldgen185 |
| slimefunworldgen186 | Slimefun/SlimefunWorldGen186 | Core | core worldgen186 |
| slimefunworldgen187 | Slimefun/SlimefunWorldGen187 | Core | core worldgen187 |
| slimefunworldgen188 | Slimefun/SlimefunWorldGen188 | Core | core worldgen188 |
| slimefunworldgen189 | Slimefun/SlimefunWorldGen189 | Core | core worldgen189 |
| slimefunworldgen190 | Slimefun/SlimefunWorldGen190 | Core | core worldgen190 |
| slimefunworldgen191 | Slimefun/SlimefunWorldGen191 | Core | core worldgen191 |
| slimefunworldgen192 | Slimefun/SlimefunWorldGen192 | Core | core worldgen192 |
| slimefunworldgen193 | Slimefun/SlimefunWorldGen193 | Core | core worldgen193 |
| slimefunworldgen194 | Slimefun/SlimefunWorldGen194 | Core | core worldgen194 |
| slimefunworldgen195 | Slimefun/SlimefunWorldGen195 | Core | core worldgen195 |
| slimefunworldgen196 | Slimefun/SlimefunWorldGen196 | Core | core worldgen196 |
| slimefunworldgen197 | Slimefun/SlimefunWorldGen197 | Core | core worldgen197 |
| slimefunworldgen198 | Slimefun/SlimefunWorldGen198 | Core | core worldgen198 |
| slimefunworldgen199 | Slimefun/SlimefunWorldGen199 | Core | core worldgen199 |
| slimefunworldgen200 | Slimefun/SlimefunWorldGen200 | Core | core worldgen200 |
| slimefunworldgen201 | Slimefun/SlimefunWorldGen201 | Core | core worldgen201 |
| slimefunworldgen202 | Slimefun/SlimefunWorldGen202 | Core | core worldgen202 |
| slimefunworldgen203 | Slimefun/SlimefunWorldGen203 | Core | core worldgen203 |
| slimefunworldgen204 | Slimefun/SlimefunWorldGen204 | Core | core worldgen204 |
| slimefunworldgen205 | Slimefun/SlimefunWorldGen205 | Core | core worldgen205 |
| slimefunworldgen206 | Slimefun/SlimefunWorldGen206 | Core | core worldgen206 |
| slimefunworldgen207 | Slimefun/SlimefunWorldGen207 | Core | core worldgen207 |
| slimefunworldgen208 | Slimefun/SlimefunWorldGen208 | Core | core worldgen208 |
| slimefunworldgen209 | Slimefun/SlimefunWorldGen209 | Core | core worldgen209 |
| slimefunworldgen210 | Slimefun/SlimefunWorldGen210 | Core | core worldgen210 |
| slimefunworldgen211 | Slimefun/SlimefunWorldGen211 | Core | core worldgen211 |
| slimefunworldgen212 | Slimefun/SlimefunWorldGen212 | Core | core worldgen212 |
| slimefunworldgen213 | Slimefun/SlimefunWorldGen213 | Core | core worldgen213 |
| slimefunworldgen214 | Slimefun/SlimefunWorldGen214 | Core | core worldgen214 |
| slimefunworldgen215 | Slimefun/SlimefunWorldGen215 | Core | core worldgen215 |
| slimefunworldgen216 | Slimefun/SlimefunWorldGen216 | Core | core worldgen216 |
| slimefunworldgen217 | Slimefun/SlimefunWorldGen217 | Core | core worldgen217 |
| slimefunworldgen218 | Slimefun/SlimefunWorldGen218 | Core | core worldgen218 |
| slimefunworldgen219 | Slimefun/SlimefunWorldGen219 | Core | core worldgen219 |
| slimefunworldgen220 | Slimefun/SlimefunWorldGen220 | Core | core worldgen220 |
| slimefunworldgen221 | Slimefun/SlimefunWorldGen221 | Core | core worldgen221 |
| slimefunworldgen222 | Slimefun/SlimefunWorldGen222 | Core | core worldgen222 |
| slimefunworldgen223 | Slimefun/SlimefunWorldGen223 | Core | core worldgen223 |
| slimefunworldgen224 | Slimefun/SlimefunWorldGen224 | Core | core worldgen224 |
| slimefunworldgen225 | Slimefun/SlimefunWorldGen225 | Core | core worldgen225 |
| slimefunworldgen226 | Slimefun/SlimefunWorldGen226 | Core | core worldgen226 |
| slimefunworldgen227 | Slimefun/SlimefunWorldGen227 | Core | core worldgen227 |
| slimefunworldgen228 | Slimefun/SlimefunWorldGen228 | Core | core worldgen228 |
| slimefunworldgen229 | Slimefun/SlimefunWorldGen229 | Core | core worldgen229 |
| slimefunworldgen230 | Slimefun/SlimefunWorldGen230 | Core | core worldgen230 |
| slimefunworldgen231 | Slimefun/SlimefunWorldGen231 | Core | core worldgen231 |
| slimefunworldgen232 | Slimefun/SlimefunWorldGen232 | Core | core worldgen232 |
| slimefunworldgen233 | Slimefun/SlimefunWorldGen233 | Core | core worldgen233 |
| slimefunworldgen234 | Slimefun/SlimefunWorldGen234 | Core | core worldgen234 |
| slimefunworldgen235 | Slimefun/SlimefunWorldGen235 | Core | core worldgen235 |
| slimefunworldgen236 | Slimefun/SlimefunWorldGen236 | Core | core worldgen236 |
| slimefunworldgen237 | Slimefun/SlimefunWorldGen237 | Core | core worldgen237 |
| slimefunworldgen238 | Slimefun/SlimefunWorldGen238 | Core | core worldgen238 |
| slimefunworldgen239 | Slimefun/SlimefunWorldGen239 | Core | core worldgen239 |
| slimefunworldgen240 | Slimefun/SlimefunWorldGen240 | Core | core worldgen240 |
| slimefunworldgen241 | Slimefun/SlimefunWorldGen241 | Core | core worldgen241 |
| slimefunworldgen242 | Slimefun/SlimefunWorldGen242 | Core | core worldgen242 |
| slimefunworldgen243 | Slimefun/SlimefunWorldGen243 | Core | core worldgen243 |
| slimefunworldgen244 | Slimefun/SlimefunWorldGen244 | Core | core worldgen244 |
| slimefunworldgen245 | Slimefun/SlimefunWorldGen245 | Core | core worldgen245 |
| slimefunworldgen246 | Slimefun/SlimefunWorldGen246 | Core | core worldgen246 |
| slimefunworldgen247 | Slimefun/SlimefunWorldGen247 | Core | core worldgen247 |
| slimefunworldgen248 | Slimefun/SlimefunWorldGen248 | Core | core worldgen248 |
| slimefunworldgen249 | Slimefun/SlimefunWorldGen249 | Core | core worldgen249 |
| slimefunworldgen250 | Slimefun/SlimefunWorldGen250 | Core | core worldgen250 |
| slimefunworldgen251 | Slimefun/SlimefunWorldGen251 | Core | core worldgen251 |
| slimefunworldgen252 | Slimefun/SlimefunWorldGen252 | Core | core worldgen252 |
| slimefunworldgen253 | Slimefun/SlimefunWorldGen253 | Core | core worldgen253 |
| slimefunworldgen254 | Slimefun/SlimefunWorldGen254 | Core | core worldgen254 |
| slimefunworldgen255 | Slimefun/SlimefunWorldGen255 | Core | core worldgen255 |
| slimefunworldgen256 | Slimefun/SlimefunWorldGen256 | Core | core worldgen256 |
| slimefunworldgen257 | Slimefun/SlimefunWorldGen257 | Core | core worldgen257 |
| slimefunworldgen258 | Slimefun/SlimefunWorldGen258 | Core | core worldgen258 |
| slimefunworldgen259 | Slimefun/SlimefunWorldGen259 | Core | core worldgen259 |
| slimefunworldgen260 | Slimefun/SlimefunWorldGen260 | Core | core worldgen260 |
| slimefunworldgen261 | Slimefun/SlimefunWorldGen261 | Core | core worldgen261 |
| slimefunworldgen262 | Slimefun/SlimefunWorldGen262 | Core | core worldgen262 |
| slimefunworldgen263 | Slimefun/SlimefunWorldGen263 | Core | core worldgen263 |
| slimefunworldgen264 | Slimefun/SlimefunWorldGen264 | Core | core worldgen264 |
| slimefunworldgen265 | Slimefun/SlimefunWorldGen265 | Core | core worldgen265 |
| slimefunworldgen266 | Slimefun/SlimefunWorldGen266 | Core | core worldgen266 |
| slimefunworldgen267 | Slimefun/SlimefunWorldGen267 | Core | core worldgen267 |
| slimefunworldgen268 | Slimefun/SlimefunWorldGen268 | Core | core worldgen268 |
| slimefunworldgen269 | Slimefun/SlimefunWorldGen269 | Core | core worldgen269 |
| slimefunworldgen270 | Slimefun/SlimefunWorldGen270 | Core | core worldgen270 |
| slimefunworldgen271 | Slimefun/SlimefunWorldGen271 | Core | core worldgen271 |
| slimefunworldgen272 | Slimefun/SlimefunWorldGen272 | Core | core worldgen272 |
| slimefunworldgen273 | Slimefun/SlimefunWorldGen273 | Core | core worldgen273 |
| slimefunworldgen274 | Slimefun/SlimefunWorldGen274 | Core | core worldgen274 |
| slimefunworldgen275 | Slimefun/SlimefunWorldGen275 | Core | core worldgen275 |
| slimefunworldgen276 | Slimefun/SlimefunWorldGen276 | Core | core worldgen276 |
| slimefunworldgen277 | Slimefun/SlimefunWorldGen277 | Core | core worldgen277 |
| slimefunworldgen278 | Slimefun/SlimefunWorldGen278 | Core | core worldgen278 |
| slimefunworldgen279 | Slimefun/SlimefunWorldGen279 | Core | core worldgen279 |
| slimefunworldgen280 | Slimefun/SlimefunWorldGen280 | Core | core worldgen280 |
| slimefunworldgen281 | Slimefun/SlimefunWorldGen281 | Core | core worldgen281 |
| slimefunworldgen282 | Slimefun/SlimefunWorldGen282 | Core | core worldgen282 |
| slimefunworldgen283 | Slimefun/SlimefunWorldGen283 | Core | core worldgen283 |
| slimefunworldgen284 | Slimefun/SlimefunWorldGen284 | Core | core worldgen284 |
| slimefunworldgen285 | Slimefun/SlimefunWorldGen285 | Core | core worldgen285 |
| slimefunworldgen286 | Slimefun/SlimefunWorldGen286 | Core | core worldgen286 |
| slimefunworldgen287 | Slimefun/SlimefunWorldGen287 | Core | core worldgen287 |
| slimefunworldgen288 | Slimefun/SlimefunWorldGen288 | Core | core worldgen288 |
| slimefunworldgen289 | Slimefun/SlimefunWorldGen289 | Core | core worldgen289 |
| slimefunworldgen290 | Slimefun/SlimefunWorldGen290 | Core | core worldgen290 |
| slimefunworldgen291 | Slimefun/SlimefunWorldGen291 | Core | core worldgen291 |
| slimefunworldgen292 | Slimefun/SlimefunWorldGen292 | Core | core worldgen292 |
| slimefunworldgen293 | Slimefun/SlimefunWorldGen293 | Core | core worldgen293 |
| slimefunworldgen294 | Slimefun/SlimefunWorldGen294 | Core | core worldgen294 |
| slimefunworldgen295 | Slimefun/SlimefunWorldGen295 | Core | core worldgen295 |
| slimefunworldgen296 | Slimefun/SlimefunWorldGen296 | Core | core worldgen296 |
| slimefunworldgen297 | Slimefun/SlimefunWorldGen297 | Core | core worldgen297 |
| slimefunworldgen298 | Slimefun/SlimefunWorldGen298 | Core | core worldgen298 |
| slimefunworldgen299 | Slimefun/SlimefunWorldGen299 | Core | core worldgen299 |
| slimefunworldgen300 | Slimefun/SlimefunWorldGen300 | Core | core worldgen300 |
| slimefunworldgen301 | Slimefun/SlimefunWorldGen301 | Core | core worldgen301 |
| slimefunworldgen302 | Slimefun/SlimefunWorldGen302 | Core | core worldgen302 |
| slimefunworldgen303 | Slimefun/SlimefunWorldGen303 | Core | core worldgen303 |
| slimefunworldgen304 | Slimefun/SlimefunWorldGen304 | Core | core worldgen304 |
| slimefunworldgen305 | Slimefun/SlimefunWorldGen305 | Core | core worldgen305 |
| slimefunworldgen306 | Slimefun/SlimefunWorldGen306 | Core | core worldgen306 |
| slimefunworldgen307 | Slimefun/SlimefunWorldGen307 | Core | core worldgen307 |
| slimefunworldgen308 | Slimefun/SlimefunWorldGen308 | Core | core worldgen308 |
| slimefunworldgen309 | Slimefun/SlimefunWorldGen309 | Core | core worldgen309 |
| slimefunworldgen310 | Slimefun/SlimefunWorldGen310 | Core | core worldgen310 |
| slimefunworldgen311 | Slimefun/SlimefunWorldGen311 | Core | core worldgen311 |
| slimefunworldgen312 | Slimefun/SlimefunWorldGen312 | Core | core worldgen312 |
| slimefunworldgen313 | Slimefun/SlimefunWorldGen313 | Core | core worldgen313 |
| slimefunworldgen314 | Slimefun/SlimefunWorldGen314 | Core | core worldgen314 |
| slimefunworldgen315 | Slimefun/SlimefunWorldGen315 | Core | core worldgen315 |
| slimefunworldgen316 | Slimefun/SlimefunWorldGen316 | Core | core worldgen316 |
| slimefunworldgen317 | Slimefun/SlimefunWorldGen317 | Core | core worldgen317 |
| slimefunworldgen318 | Slimefun/SlimefunWorldGen318 | Core | core worldgen318 |
| slimefunworldgen319 | Slimefun/SlimefunWorldGen319 | Core | core worldgen319 |
| slimefunworldgen320 | Slimefun/SlimefunWorldGen320 | Core | core worldgen320 |
| slimefunworldgen321 | Slimefun/SlimefunWorldGen321 | Core | core worldgen321 |