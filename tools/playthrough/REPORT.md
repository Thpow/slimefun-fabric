# Slimefun client playthrough report

- Run: 2026-12-25T01:34:48.861Z
- Fabric commit: 766d457780fb946ba470b3bdf5d990d1299395b3
- Paper baseline: Paper 1.20.6-151, Slimefun4 Dev/1160, FluffyMachines Dev/10, Networks Dev/4, SlimeTinker Dev/7, Supreme Dev/5, InfinityExpansion Dev/144, Galactifun Dev/90, DynaTech Main/50, SlimefunWarfare Dev/85, FoxyMachines Dev/73
- Flat worlds, survival players, administrative item/research provisioning; all placements, container clicks and breaks use TCP clients.
- A diff is an observation, not a parity verdict. By design, GUI chrome and item presentation count as differences. “Error” means the scenario could not complete; treat it as inconclusive unless the underlying outcome is clear from the evidence.


| Scenario | Paper | Fabric | Comparison |
| --- | --- | --- | --- |
| Onboarding & Guide | observed | observed | Diff |
| Enhanced Crafting Table — Gold Pan | observed | observed | Match |
| Grind Stone — Bone Meal | observed | observed | Match |
| Ore Crusher — Cobblestone | observed | observed | Match |
| Electric network — Furnace and break drops | observed | observed | Diff |
| Cargo — Chest-to-chest transfer | observed | observed | Diff |
| Networks — Storage Grid | observed | observed | Diff |
| Endgame core — Carbon Press III | observed | observed | Diff |
| FluffyMachines — Barrel round trip | observed | observed | Diff |
| SlimeTinker — Tinker’s Table | observed | observed | Diff |
| Supreme — Basic Ignis Generator | observed | observed | Diff |
| InfinityExpansion — Infinity Reactor | observed | observed | Diff |
| Networks — Blueprint-to-storage automation | observed | observed | Diff |
| Galactifun — Tier-One Rocket assembly | observed | not observed | Diff |
| DynaTech — End Growth Chamber MK2 | observed | observed | Diff |
| FluffyMachines — Auto Ancient Altar | observed | observed | Diff |
| SlimeTinker — Smeltery alloy & cast steel | observed | observed | Diff |
| SlimefunWarfare — Element Forge alloying | observed | observed | Match |
| Cultivation — Powered kitchen grill | not observed | observed | Diff |
| FoxyMachines — Selectable gold refinery | not observed | observed | Diff |
| Supreme — Tier III batch forge | observed | not observed | Diff |

## Observed differences

### Onboarding & Guide

<details><summary>startingInventory</summary>

~~~~text
Paper:
[
  {
    "slot": 0,
    "type": "enchanted_book",
    "name": "Slimefun Guide (Chest GUI)",
    "count": 1,
    "lore": [
      "",
      "Right Click ⇨ Browse Items",
      "Shift + Right Click ⇨ Open Settings / Credits"
    ]
  }
]

Fabric:
[
  {
    "lore": [
      "Right-click to open",
      "Every machine, item and addon"
    ],
    "count": 1,
    "type": "book",
    "slot": 0,
    "name": "Slimefun Guide"
  }
]
~~~~

</details>

<details><summary>guide</summary>

~~~~text
Paper:
{
  "before": 1,
  "after": 2,
  "items": [
    {
      "slot": 0,
      "type": "enchanted_book",
      "name": "Slimefun Guide (Chest GUI)",
      "count": 1,
      "lore": [
        "",
        "Right Click ⇨ Browse Items",
        "Shift + Right Click ⇨ Open Settings / Credits"
      ]
    },
    {
      "slot": 1,
      "type": "enchanted_book",
      "name": "Slimefun Guide (Chest GUI)",
      "count": 1,
      "lore": [
        "",
        "Right Click ⇨ Browse Items",
        "Shift + Right Click ⇨ Open Settings / Credits"
      ]
    }
  ]
}

Fabric:
{
  "before": 1,
  "after": 2,
  "items": [
    {
      "lore": [
        "Right-click to open",
        "Every machine, item and addon"
      ],
      "count": 2,
      "type": "book",
      "slot": 0,
      "name": "Slimefun Guide"
    }
  ]
}
~~~~

</details>

<details><summary>guideWindow</summary>

~~~~text
Paper:
Title: Slimefun Guide (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] comparator / Settings & Info / 1 /  / ⇨ Click to open
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] name_tag / Search... / 1 /  / ⇨ Click to search for an item
  [8] gray_stained_glass_pane /   / 1
  [9] golden_sword / Weapons / 1 /  / ⇨ Click to open
  [10] player_head / Useful Items / 1 /  / ⇨ Click to open
  [11] crafting_table / Basic Machines / 1 /  / ⇨ Click to open
  [12] diamond_pickaxe / Tools / 1 /  / ⇨ Click to open
  [13] player_head / Resources / 1 /  / ⇨ Click to open
  [14] player_head / Christmas (December) / 1 /  / ⇨ Click to open
  [15] cookie / Food / 1 /  / ⇨ Click to open
  [16] firework_star / Magical Items / 1 /  / ⇨ Click to open
  [17] leather_helmet / Magical Armor / 1 /  / ⇨ Click to open
  [18] player_head / Technical Components / 1 /  / ⇨ Click to open
  [19] player_head / Miscellaneous Items / 1 /  / ⇨ Click to open
  [20] iron_chestplate / Armor / 1 /  / ⇨ Click to open
  [21] emerald / Talismans (Tier I) / 1 /  / ⇨ Click to open
  [22] elytra / Magical Gadgets / 1 /  / ⇨ Click to open
  [23] leather_chestplate / Technical Gadgets / 1 /  / ⇨ Click to open
  [24] barrier / LOCKED - Ender Talismans (Tier II) / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Talismans (Tier I)
  [25] nether_star / Infinity Expansion / 1 /  / ⇨ Click to open
  [26] conduit / DynaTech / 1 /  / ⇨ Click to open
  [27] diamond_sword / Slimefun Warfare / 1 /  / ⇨ Click to open
  [28] black_stained_glass / Networks / 1 /  / ⇨ Click to open
  [29] beacon / Galactifun / 1 /  / ⇨ Click to open
  [30] end_stone / The Universe / 1 /  / ⇨ Click to open
  [31] smithing_table / Assembly Table Recipes / 1 /  / ⇨ Click to open
  [32] player_head / SlimeTinker / 1 /  / ⇨ Click to open
  [33] smoker / Fluffy Machines / 1 /  / ⇨ Click to open
  [34] shears / Foxy Machines / 1 /  / ⇨ Click to open
  [35] player_head / Supreme 2.0 / 1 /  / ⇨ Click to open
  [36] barrier / LOCKED - Energy and Electricity / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [37] barrier / LOCKED - GPS-based Machines / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [38] barrier / LOCKED - Programmable Androids / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [39] barrier / LOCKED - Cargo Management / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [45] gray_stained_glass_pane /   / 1
  [46] black_stained_glass_pane / ⇦ Previous page / 1 /  / (1 / 1)
  [47] gray_stained_glass_pane /   / 1
  [48] gray_stained_glass_pane /   / 1
  [49] gray_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] black_stained_glass_pane / Next page ⇨ / 1 /  / (1 / 1)
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: SLIMEFUN  /  FIELD GUIDE (54 slots)
  [4] cyan_stained_glass_pane / §b▸ §fSLIMEFUN GUIDE / 1
  [10] diamond_chestplate / ARMOR & EQUIPMENT / 1 / 130 wearable items / Browse every addon armor set / Click to browse
  [11] nether_star / SLIMEFUN CORE / 1 / 20 sections / Machines, resources and utilities / Click to browse
  [12] player_head / EXOTICGARDEN / 1 / 5 sections / Exotic Garden: berries, plants, fruit trees, juices, food and magical resource plants. / Click to browse
  [13] player_head / PRIVATESTORAGE / 1 / 1 section / Expandable chests and private safes (12 public chests, 12 private safes). / Click to browse
  [14] player_head / HOTBARPETS / 1 / 1 section / Pets live in inventory slots and provide configured food-fed use, production, and protection abilities. / Click to browse
  [15] smooth_stone / SIMPLEMATERIALGENERATORS / 1 / 1 section / Simple generators that passively produce cobblestone, stone, gravel, sand, glass, netherrack and soul sand into a chest directly above. / Click to browse
  [16] tnt / SLIMEFUNWARFARE / 1 / 7 sections / Guns, explosives, power suits and exotic materials. / Click to browse
  [19] dragon_head / FOXYMACHINES / 1 / 7 sections / Machines, tools, and weapons. / Click to browse
  [20] diamond_axe / EXTRATOOLS / 1 / 1 section / Useful tools and machines: Hammer, Gold Transmuter, Electric Composters, Cobblestone Generator, Vaporizer, Concrete Factory and Pulverizer. / Click to browse
  [21] player_head / SLIMEFUNORECHUNKS / 1 / 1 section / Adds ore chunks for every Slimefun metal, mined by the GEO Miner and crushed or smelted into dusts/ingots. / Click to browse
  [22] player_head / SOULJARS / 1 / 1 section / Capture mob souls in jars and craft typed broken spawners at the Ancient Altar. / Click to browse
  [23] chicken_spawn_egg / MOBCAPTURER / 1 / 2 sections / The Mob Capturing Cannon fires Mob Caging Pellets to capture mobs into Mob Eggs, which restore captured entity NBT when used on a block. / Click to browse
  [24] white_stained_glass / NETWORKS / 1 / 4 sections / An item-storage and logistics network for Slimefun (port of Sefiraat's Networks). / Click to browse
  [25] barrel / FLUFFYMACHINES / 1 / 9 sections / Warp pads, seven barrels with persistent 45-slot menus and cargo-accessible buffers, crank generator, foundry, ender chest nodes and watering can. / Click to browse
  [28] tipped_arrow / CRYSTAMAEHISTORIA / 1 / 10 sections / The magic of storytelling crystallized (port of Sefiraat's CrystamaeHistoria). / Click to browse
  [29] purpur_block / TRANSCENDENCE / 1 / 1 section / End-game particle physics: quirps, zots and daxis (port of Sfiguz7's TranscEndence). / Click to browse
  [30] quartz_bricks / INFINITYEXPANSION / 1 / 6 sections / InfinityExpansion: powered 6x6 Workbench (1000 J per network tick, 10 MJ per craft; chat recipe browser), four oscillator quarries and both singularity constructors at upstream defaults, and chargers for core gadgets. / Click to browse
  [31] iron_block / LITEXPANSION / 1 / 1 section / LiteXpansion: IC2-style industrial addon. / Click to browse
  [32] netherite_chestplate / SUPREME / 1 / 10 sections / Supreme: fabricators, mutation, robotics, mob collection, card production, quarries and tiered armor. / Click to browse
  [33] beacon / SOUNDMUFFLER / 1 / 1 section / Sound Muffler muffles all sound in an 8 block radius. / Click to browse
  [34] potion / POTIONEXPANSION / 1 / 1 section / PotionExpansion ore paths via server-only particles (2:00 duration, 10-block radius). / Click to browse
  [37] emerald_block / VILLAGERUTIL / 1 / 1 section / Wands and charms for transporting loaded villagers to safe spots in the same dimension, resetting trades, curing zombified villagers and de-nitwit-ifying nitwits. / Click to browse
  [38] ender_chest / COLOREDENDERCHESTS / 1 / 1 section / Colored Ender Chests: all 4096 ordered three-dye combinations in small (27-slot) and big (54-slot) variants, matching upstream registration. / Click to browse
  [39] player_head / EXTRAHEADS / 1 / 1 section / Collectible mob heads currently use unconditional player-kill drops. / Click to browse
  [40] player_head / SLIMETINKER / 1 / 11 sections / SlimeTinker item, recipe, material, and trait metadata. / Click to browse
  [41] player_head / GENETICCHICKENGINEERING / 1 / 2 sections / Capture and release vanilla chickens with preserved metadata. / Click to browse
  [42] sweet_berries / CULTIVATION / 1 / 9 sections / Sefiraat's Cultivation: breedable plants, harvestable bushes/trees, produce processing and kitchen cooking. / Click to browse
  [43] player_head / RELICS OF CTHONIA / 1 / 6 sections / FN-FAL113's Relics of Cthonia: 33 collectible relics in five rarities plus relic voiders. / Click to browse
  [48] book / Researches / 1 / 0 / 484 unlocked
  [49] compass / Search the guide / 1
  [50] clock / Page 1 / 2 / 1
  [53] paper / Next page / 1
~~~~

</details>

<details><summary>category</summary>

~~~~text
Paper:
{
  "clicked": {
    "slot": 9,
    "type": "golden_sword",
    "name": "Weapons",
    "count": 1,
    "lore": [
      "",
      "⇨ Click to open"
    ]
  },
  "window": {
    "title": "Slimefun Guide",
    "size": 54,
    "slots": [
      {
        "slot": 0,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 1,
        "type": "enchanted_book",
        "name": "⇦ Back",
        "count": 1,
        "lore": [
          "",
          "Go back to the Slimefun Guide"
        ]
      },
      {
        "slot": 2,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 3,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 4,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 5,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 6,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 7,
        "type": "name_tag",
        "name": "Search...",
        "count": 1,
        "lore": [
          "",
          "⇨ Click to search for an item"
        ]
      },
      {
        "slot": 8,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 9,
        "type": "barrier",
        "name": "Grandmas Walking Stick",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 1 Level(s)"
        ]
      },
      {
        "slot": 10,
        "type": "barrier",
        "name": "Grandpas Walking Stick",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 1 Level(s)"
        ]
      },
      {
        "slot": 11,
        "type": "barrier",
        "name": "Sword of Beheading",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 6 Level(s)"
        ]
      },
      {
        "slot": 12,
        "type": "barrier",
        "name": "Blade of Vampires",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 26 Level(s)"
        ]
      },
      {
        "slot": 13,
        "type": "barrier",
        "name": "Seismic Axe",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 29 Level(s)"
        ]
      },
      {
        "slot": 14,
        "type": "barrier",
        "name": "Soulbound Sword",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 29 Level(s)"
        ]
      },
      {
        "slot": 15,
        "type": "barrier",
        "name": "Soulbound Trident",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 29 Level(s)"
        ]
      },
      {
        "slot": 16,
        "type": "barrier",
        "name": "Soulbound Bow",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 29 Level(s)"
        ]
      },
      {
        "slot": 17,
        "type": "barrier",
        "name": "Explosive Bow",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 22 Level(s)"
        ]
      },
      {
        "slot": 18,
        "type": "barrier",
        "name": "Icy Bow",
        "count": 1,
        "lore": [
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Cost: 22 Level(s)"
        ]
      },
      {
        "slot": 45,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 46,
        "type": "black_stained_glass_pane",
        "name": "⇦ Previous page",
        "count": 1,
        "lore": [
          "",
          "(1 / 1)"
        ]
      },
      {
        "slot": 47,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 48,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 49,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 50,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 51,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 52,
        "type": "black_stained_glass_pane",
        "name": "Next page ⇨",
        "count": 1,
        "lore": [
          "",
          "(1 / 1)"
        ]
      },
      {
        "slot": 53,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      }
    ]
  }
}

Fabric:
{
  "clicked": {
    "lore": [
      "130 wearable items",
      "Browse every addon armor set",
      "Click to browse"
    ],
    "count": 1,
    "type": "diamond_chestplate",
    "slot": 10,
    "name": "ARMOR & EQUIPMENT"
  },
  "window": {
    "slots": [
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 4,
        "name": "§b▸ §fSLIMEFUN GUIDE"
      },
      {
        "lore": [
          "ADVANCED_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 10,
        "name": "Advanced Solar Helmet"
      },
      {
        "lore": [
          "ADVANCEDLX_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 11,
        "name": "Super Advanced Solar Helmet"
      },
      {
        "lore": [
          "ALUMINUM_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 12,
        "name": "Aluminum Boots"
      },
      {
        "lore": [
          "ALUMINUM_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 13,
        "name": "Aluminum Chestplate"
      },
      {
        "lore": [
          "ALUMINUM_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 14,
        "name": "Aluminum Helmet"
      },
      {
        "lore": [
          "ALUMINUM_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 15,
        "name": "Aluminum Leggings"
      },
      {
        "lore": [
          "AQUATIC_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 42 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 16,
        "name": "Aquatic Helmet"
      },
      {
        "lore": [
          "BEE_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 19,
        "name": "Bee Boots"
      },
      {
        "lore": [
          "BEE_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 20,
        "name": "Bee Helmet"
      },
      {
        "lore": [
          "BEE_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 21,
        "name": "Bee Leggings"
      },
      {
        "lore": [
          "CACTUS_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 22,
        "name": "Cactus Boots"
      },
      {
        "lore": [
          "CACTUS_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 23,
        "name": "Cactus Chestplate"
      },
      {
        "lore": [
          "CACTUS_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 24,
        "name": "Cactus Helmet"
      },
      {
        "lore": [
          "CACTUS_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 25,
        "name": "Cactus Leggings"
      },
      {
        "lore": [
          "CARBONADO_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 28,
        "name": "Carbonado Solar Helmet"
      },
      {
        "lore": [
          "COBALT_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 29,
        "name": "Cobalt Boots"
      },
      {
        "lore": [
          "COBALT_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 30,
        "name": "Cobalt Chestplate"
      },
      {
        "lore": [
          "COBALT_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 31,
        "name": "Cobalt Helmet"
      },
      {
        "lore": [
          "COBALT_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 32,
        "name": "Cobalt Leggings"
      },
      {
        "lore": [
          "COPPER_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 33,
        "name": "Copper Boots"
      },
      {
        "lore": [
          "COPPER_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 34,
        "name": "Copper Chestplate"
      },
      {
        "lore": [
          "COPPER_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 37,
        "name": "Copper Helmet"
      },
      {
        "lore": [
          "COPPER_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 38,
        "name": "Copper Leggings"
      },
      {
        "lore": [
          "CT_ANTI_SLOWNESS_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 39,
        "name": "Anti Slowness Boots"
      },
      {
        "lore": [
          "CT_CLAY_ALLOY_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 40,
        "name": "Clay Alloy Boots"
      },
      {
        "lore": [
          "CT_CLAY_ALLOY_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 41,
        "name": "Clay Alloy Chestplate"
      },
      {
        "lore": [
          "CT_CLAY_ALLOY_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 42,
        "name": "Clay Alloy Helmet"
      },
      {
        "lore": [
          "CT_CLAY_ALLOY_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier",
        "slot": 43,
        "name": "Clay Alloy Leggings"
      },
      {
        "lore": [],
        "count": 1,
        "type": "arrow",
        "slot": 45,
        "name": "Back to guide"
      },
      {
        "lore": [],
        "count": 1,
        "type": "chainmail_chestplate",
        "slot": 49,
        "name": "ARMOR  /  130 items"
      },
      {
        "lore": [],
        "count": 1,
        "type": "paper",
        "slot": 53,
        "name": "Next page"
      }
    ],
    "title": "ARMOR & EQUIPMENT",
    "size": 54
  }
}
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "playthroughbot joined the game"
]

Fabric:
(none)
~~~~

</details>

### Electric network — Furnace and break drops

<details><summary>networkBefore</summary>

~~~~text
Paper:
[
  "+ 2 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"2 \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 56 J ⚡\""
]
~~~~

</details>

<details><summary>initial</summary>

~~~~text
Paper:
Title: Electric Furnace (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Furnace (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
~~~~

</details>

<details><summary>afterInsert</summary>

~~~~text
Paper:
Title: Electric Furnace (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] raw_iron / Raw Iron / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Furnace (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [19] raw_iron / Raw Iron / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 18% §7(12 / 64 J) / 1
~~~~

</details>

<details><summary>inProgress</summary>

~~~~text
Paper:
Title: Electric Furnace (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] flint_and_steel /   / 1 / :::::::::::::::::::: - 13.0% /  / 3s
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Furnace (54 slots)
  [0] lime_stained_glass_pane / §a● RUNNING / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §a██§8██████ §f25% / 1
  [45] lime_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
~~~~

</details>

<details><summary>finished</summary>

~~~~text
Paper:
Title: Electric Furnace (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] iron_ingot / Iron Ingot / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Furnace (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §8████████ §7standby / 1
  [24] iron_ingot / Iron Ingot / 1
  [45] lime_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 21% §7(14 / 64 J) / 1
~~~~

</details>

<details><summary>networkAfter</summary>

~~~~text
Paper:
[
  "- 54 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"- \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_red\",\"bold\":true},{\"text\":\"54 \",\"italic\":false,\"color\":\"red\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 48 J ⚡\""
]
~~~~

</details>

<details><summary>break</summary>

~~~~text
Paper:
{
  "remaining": "air",
  "drops": [
    {
      "slot": 1,
      "type": "iron_ingot",
      "name": "Iron Ingot",
      "count": 1,
      "lore": []
    },
    {
      "slot": 2,
      "type": "furnace",
      "name": "Electric Furnace",
      "count": 1,
      "lore": [
        "",
        "Basic Machine",
        "⇨ ⚡ Speed: 1.0x",
        "⇨ ⚡ 4 J/s"
      ]
    }
  ]
}

Fabric:
{
  "remaining": "air",
  "drops": [
    {
      "lore": [],
      "count": 1,
      "type": "iron_ingot",
      "slot": 1,
      "name": "Iron Ingot"
    },
    {
      "lore": [
        "",
        "MachineTier.BASIC, MachineType.MACHINE",
        "⇨ ⚡ Speed: 1x",
        "⇨ ⚡ 4 J/s"
      ],
      "count": 1,
      "type": "note_block",
      "slot": 2,
      "name": "Electric Furnace"
    }
  ]
}
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "SOLAR_GENERATOR": {
    "slot": 0,
    "type": "daylight_detector",
    "name": "Solar Generator",
    "count": 1,
    "lore": [
      "",
      "Basic Generator",
      "⇨ ⚡ 0 J Buffer",
      "⇨ ⚡ 4 J/s"
    ]
  },
  "SMALL_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Small Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "Basic Capacitor",
      "⇨ ⚡ 128 J Capacity"
    ]
  },
  "ELECTRIC_FURNACE": {
    "slot": 0,
    "type": "furnace",
    "name": "Electric Furnace",
    "count": 1,
    "lore": [
      "",
      "Basic Machine",
      "⇨ ⚡ Speed: 1.0x",
      "⇨ ⚡ 4 J/s"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "SOLAR_GENERATOR": {
    "lore": [
      "",
      "MachineTier.BASIC, MachineType.GENERATOR",
      "⇨ ⚡ 0 J Buffer",
      "⇨ ⚡ 4 J/s"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Solar Generator"
  },
  "SMALL_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.BASIC, MachineType.CAPACITOR",
      "⇨ ⚡ 128 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Small Capacitor"
  },
  "ELECTRIC_FURNACE": {
    "lore": [
      "",
      "MachineTier.BASIC, MachineType.MACHINE",
      "⇨ ⚡ Speed: 1x",
      "⇨ ⚡ 4 J/s"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Electric Furnace"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      64,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Solar Generator",
    "pos": [
      62,
      -60,
      0
    ],
    "carrier": "daylight_detector"
  },
  {
    "item": "Small Energy Capacitor",
    "pos": [
      66,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Electric Furnace",
    "pos": [
      68,
      -60,
      0
    ],
    "carrier": "furnace"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      64,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Solar Generator",
    "pos": [
      62,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Small Capacitor",
    "pos": [
      66,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Electric Furnace",
    "pos": [
      68,
      -60,
      0
    ],
    "carrier": "note_block"
  }
]
~~~~

</details>

### Cargo — Chest-to-chest transfer

<details><summary>node</summary>

~~~~text
Paper:
Title: Cargo Node (Input) (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [1] cyan_stained_glass_pane /   / 1
  [2] paper / Items / 1 /  / Put in all Items you want to / blacklist/whitelist
  [3] cyan_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane /   / 1
  [5] cyan_stained_glass_pane /   / 1
  [6] cyan_stained_glass_pane /   / 1
  [7] cyan_stained_glass_pane /   / 1
  [8] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] cyan_stained_glass_pane /   / 1
  [15] white_wool / Type: Whitelist / 1 /  / > Click to change it to Blacklist
  [16] writable_book / "Smart-Filling" Mode: ✘ / 1 /  / > Click to enable "Smart-Filling" Mode /  / In this mode, the Cargo node will attempt / to keep a constant amount of items / in the inventory. This is not perfect / and will still fill in empty slots that / come before a stack of a configured item.
  [17] cyan_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] cyan_stained_glass_pane /   / 1
  [24] player_head / Round-Robin Mode: ✘ / 1 /  / > Click to enable Round Robin Mode / (Items will be equally distributed on the Channel)
  [25] map / Include Lore: ✔ / 1 /  / > Click to toggle whether the Lore has to match
  [26] cyan_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [31] cyan_stained_glass_pane /   / 1
  [32] cyan_stained_glass_pane /   / 1
  [33] cyan_stained_glass_pane /   / 1
  [34] cyan_stained_glass_pane /   / 1
  [35] cyan_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] player_head / Previous Channel / 1 /  / > Click to decrease the Channel ID by 1
  [42] white_wool / Channel ID: 1 / 1
  [43] player_head / Next Channel / 1 /  / > Click to increase the Channel ID by 1
  [44] cyan_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] cyan_stained_glass_pane /   / 1
  [51] cyan_stained_glass_pane /   / 1
  [52] cyan_stained_glass_pane /   / 1
  [53] cyan_stained_glass_pane /   / 1

Fabric:
Title: Cargo Node - Input (54 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] chest / Filter / 1 / Place up to 9 items to filter
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [10] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [11] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] white_wool / Mode: Whitelist / 1 / > Click to toggle
  [16] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_dye / Round-Robin: Off / 1 / > Click to toggle
  [24] gray_dye / Smart-Fill: Off / 1 / > Click to toggle
  [25] map / Include Lore: On / 1 / > Click to toggle
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [27] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [31] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [32] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [33] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [34] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [35] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [36] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [40] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [41] arrow / < Previous channel / 1
  [42] paper / Channel: 0 / 1
  [43] arrow / > Next channel / 1
  [44] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [45] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [46] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [47] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [48] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [49] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [50] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [51] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [52] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [53] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>nodeConfigured</summary>

~~~~text
Paper:
Title: Cargo Node (Input) (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [1] cyan_stained_glass_pane /   / 1
  [2] paper / Items / 1 /  / Put in all Items you want to / blacklist/whitelist
  [3] cyan_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane /   / 1
  [5] cyan_stained_glass_pane /   / 1
  [6] cyan_stained_glass_pane /   / 1
  [7] cyan_stained_glass_pane /   / 1
  [8] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] cyan_stained_glass_pane /   / 1
  [15] black_wool / Type: Blacklist / 1 /  / > Click to change it to Whitelist
  [16] writable_book / "Smart-Filling" Mode: ✘ / 1 /  / > Click to enable "Smart-Filling" Mode /  / In this mode, the Cargo node will attempt / to keep a constant amount of items / in the inventory. This is not perfect / and will still fill in empty slots that / come before a stack of a configured item.
  [17] cyan_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] cyan_stained_glass_pane /   / 1
  [24] player_head / Round-Robin Mode: ✘ / 1 /  / > Click to enable Round Robin Mode / (Items will be equally distributed on the Channel)
  [25] map / Include Lore: ✔ / 1 /  / > Click to toggle whether the Lore has to match
  [26] cyan_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [31] cyan_stained_glass_pane /   / 1
  [32] cyan_stained_glass_pane /   / 1
  [33] cyan_stained_glass_pane /   / 1
  [34] cyan_stained_glass_pane /   / 1
  [35] cyan_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] player_head / Previous Channel / 1 /  / > Click to decrease the Channel ID by 1
  [42] white_wool / Channel ID: 1 / 1
  [43] player_head / Next Channel / 1 /  / > Click to increase the Channel ID by 1
  [44] cyan_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] cyan_stained_glass_pane /   / 1
  [51] cyan_stained_glass_pane /   / 1
  [52] cyan_stained_glass_pane /   / 1
  [53] cyan_stained_glass_pane /   / 1

Fabric:
Title: Cargo Node - Input (54 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] chest / Filter / 1 / Place up to 9 items to filter
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [10] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [11] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] black_wool / Mode: Blacklist / 1 / > Click to toggle
  [16] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_dye / Round-Robin: Off / 1 / > Click to toggle
  [24] gray_dye / Smart-Fill: Off / 1 / > Click to toggle
  [25] map / Include Lore: On / 1 / > Click to toggle
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [27] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [31] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [32] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [33] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [34] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [35] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [36] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [40] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [41] arrow / < Previous channel / 1
  [42] paper / Channel: 0 / 1
  [43] arrow / > Next channel / 1
  [44] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [45] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [46] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [47] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [48] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [49] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [50] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [51] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [52] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [53] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Chest",
    "pos": [
      78,
      -60,
      0
    ],
    "carrier": "chest"
  },
  {
    "item": "Chest",
    "pos": [
      82,
      -60,
      0
    ],
    "carrier": "chest"
  },
  {
    "item": "Cargo Manager",
    "pos": [
      80,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Cargo Node (Input)",
    "pos": [
      79,
      -60,
      0
    ],
    "carrier": "player_wall_head"
  },
  {
    "item": "Cargo Node (Output)",
    "pos": [
      81,
      -60,
      0
    ],
    "carrier": "player_wall_head"
  }
]

Fabric:
[
  {
    "item": "Chest",
    "pos": [
      78,
      -60,
      0
    ],
    "carrier": "chest"
  },
  {
    "item": "Chest",
    "pos": [
      82,
      -60,
      0
    ],
    "carrier": "chest"
  },
  {
    "item": "Cargo Manager",
    "pos": [
      80,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Cargo Node Input",
    "pos": [
      79,
      -60,
      0
    ],
    "carrier": "player_wall_head"
  },
  {
    "item": "Cargo Node Output",
    "pos": [
      81,
      -60,
      0
    ],
    "carrier": "player_wall_head"
  }
]
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "CARGO_MANAGER": {
    "slot": 0,
    "type": "player_head",
    "name": "Cargo Manager",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Item Transport Network"
    ]
  },
  "CARGO_NODE_INPUT": {
    "slot": 0,
    "type": "player_head",
    "name": "Cargo Node (Input)",
    "count": 1,
    "lore": [
      "",
      "Cargo Input Pipe"
    ]
  },
  "CARGO_NODE_OUTPUT": {
    "slot": 0,
    "type": "player_head",
    "name": "Cargo Node (Output)",
    "count": 1,
    "lore": [
      "",
      "Cargo Output Pipe"
    ]
  }
}

Fabric:
{
  "CARGO_MANAGER": {
    "lore": [
      "",
      "Core Component of an Item Transport Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Cargo Manager"
  },
  "CARGO_NODE_INPUT": {
    "lore": [
      "",
      "Cargo Input Pipe"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Cargo Node Input"
  },
  "CARGO_NODE_OUTPUT": {
    "lore": [
      "",
      "Cargo Output Pipe"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Cargo Node Output"
  }
}
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Gave 1 [Chest] to playthroughbot",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000",
  "Gave 1 [Chest] to playthroughbot",
  "Teleported playthroughbot to 82.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Cargo Manager\"",
  "Slimefun 4> You have given playthroughbot 1 \"Cargo Manager\"",
  "Teleported playthroughbot to 80.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Cargo Node (Input)\"",
  "Slimefun 4> You have given playthroughbot 1 \"Cargo Node (Input)\"",
  "Teleported playthroughbot to 79.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Cargo Node (Output)\"",
  "Slimefun 4> You have given playthroughbot 1 \"Cargo Node (Output)\"",
  "Teleported playthroughbot to 81.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 79.500000, -60.000000, 2.500000",
  "Gave 7 [Cobblestone] to playthroughbot",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 82.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave 1 [Chest] to playthroughbot",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000",
  "Gave 1 [Chest] to playthroughbot",
  "Teleported playthroughbot to 82.500000, -60.000000, 2.500000",
  "Gave CARGO_MANAGER.",
  "Teleported playthroughbot to 80.500000, -60.000000, 2.500000",
  "Gave CARGO_NODE_INPUT.",
  "Teleported playthroughbot to 79.500000, -60.000000, 2.500000",
  "Gave CARGO_NODE_OUTPUT.",
  "Teleported playthroughbot to 81.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 79.500000, -60.000000, 2.500000",
  "Gave 7 [Cobblestone] to playthroughbot",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 82.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 78.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Networks — Storage Grid

<details><summary>grid</summary>

~~~~text
Paper:
Title: Network Grid (54 slots)
  [0] light_gray_stained_glass_pane /   / 1
  [1] light_gray_stained_glass_pane /   / 1
  [2] light_gray_stained_glass_pane /   / 1
  [3] light_gray_stained_glass_pane /   / 1
  [4] light_gray_stained_glass_pane /   / 1
  [5] light_gray_stained_glass_pane /   / 1
  [6] light_gray_stained_glass_pane /   / 1
  [7] light_gray_stained_glass_pane /   / 1
  [9] light_gray_stained_glass_pane /   / 1
  [10] light_gray_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [13] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [16] light_gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] light_gray_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1
  [27] light_gray_stained_glass_pane /   / 1
  [28] light_gray_stained_glass_pane /   / 1
  [29] light_gray_stained_glass_pane /   / 1
  [30] light_gray_stained_glass_pane /   / 1
  [31] light_gray_stained_glass_pane /   / 1
  [32] light_gray_stained_glass_pane /   / 1
  [33] light_gray_stained_glass_pane /   / 1
  [34] light_gray_stained_glass_pane /   / 1
  [35] name_tag / Set Filter (Right Click to Clear) / 1
  [36] light_gray_stained_glass_pane /   / 1
  [37] light_gray_stained_glass_pane /   / 1
  [38] light_gray_stained_glass_pane /   / 1
  [39] light_gray_stained_glass_pane /   / 1
  [40] light_gray_stained_glass_pane /   / 1
  [41] light_gray_stained_glass_pane /   / 1
  [42] light_gray_stained_glass_pane /   / 1
  [43] light_gray_stained_glass_pane /   / 1
  [44] red_stained_glass_pane / Previous Page / 1
  [45] light_gray_stained_glass_pane /   / 1
  [46] light_gray_stained_glass_pane /   / 1
  [47] light_gray_stained_glass_pane /   / 1
  [48] light_gray_stained_glass_pane /   / 1
  [49] light_gray_stained_glass_pane /   / 1
  [50] light_gray_stained_glass_pane /   / 1
  [51] light_gray_stained_glass_pane /   / 1
  [52] light_gray_stained_glass_pane /   / 1
  [53] red_stained_glass_pane / Next Page / 1

Fabric:
Title: Network Grid (54 slots)
  [17] light_gray_stained_glass_pane / Light Gray Stained Glass Pane / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1 / Sorting: A-Z
  [35] name_tag / Set Filter (Right Click to Clear) / 1 / No filter set
  [44] red_stained_glass_pane / Previous Page / 1 / Page 1
  [53] red_stained_glass_pane / Next Page / 1
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Network Controller\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Controller\"",
  "Teleported playthroughbot to 96.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Bridge\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Bridge\"",
  "Teleported playthroughbot to 97.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Grid\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Grid\"",
  "Teleported playthroughbot to 98.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 96.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 98.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave NTW_CONTROLLER.",
  "Teleported playthroughbot to 96.500000, -60.000000, 2.500000",
  "Gave NTW_BRIDGE.",
  "Teleported playthroughbot to 97.500000, -60.000000, 2.500000",
  "Gave NTW_GRID.",
  "Teleported playthroughbot to 98.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 96.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 98.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Endgame core — Carbon Press III

<details><summary>networkBefore</summary>

~~~~text
Paper:
[
  "+ 128 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"128 \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 128 J ⚡\""
]
~~~~

</details>

<details><summary>initial</summary>

~~~~text
Paper:
Title: Carbon Press - III (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Carbon Press 3 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
~~~~

</details>

<details><summary>afterInsert</summary>

~~~~text
Paper:
Title: Carbon Press - III (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] charcoal / Charcoal / 4
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Carbon Press 3 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [19] charcoal / Charcoal / 4
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(512 / 512 J) / 1
~~~~

</details>

<details><summary>inProgress</summary>

~~~~text
Paper:
Title: Carbon Press - III (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] diamond_pickaxe /   / 1 / :::::::::::::::::::: - 50.0% /  / 0s
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
(none)
~~~~

</details>

<details><summary>finished</summary>

~~~~text
Paper:
Title: Carbon Press - III (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] coal / Coal / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Carbon Press 3 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [22] clock / §8████████ §7standby / 1
  [24] coal / Coal / 1
  [45] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 82% §7(422 / 512 J) / 1
~~~~

</details>

<details><summary>networkAfter</summary>

~~~~text
Paper:
[
  "+ 166 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"166 \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"+ 256 J ⚡\""
]
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "SOLAR_GENERATOR_4": {
    "slot": 0,
    "type": "daylight_detector",
    "name": "Energized Solar Generator",
    "count": 1,
    "lore": [
      "",
      "Works at Night",
      "",
      "End-Game Generator",
      "⇨ ⚡ 0 J Buffer",
      "⇨ ⚡ 256 J/s (Day)",
      "⇨ ⚡ 128 J/s (Night)"
    ]
  },
  "SMALL_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Small Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "Basic Capacitor",
      "⇨ ⚡ 128 J Capacity"
    ]
  },
  "CARBON_PRESS_3": {
    "slot": 0,
    "type": "black_stained_glass",
    "name": "Carbon Press - III",
    "count": 1,
    "lore": [
      "",
      "End-Game Machine",
      "⇨ ⚡ Speed: 15.0x",
      "⇨ ⚡ 180 J/s"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "SOLAR_GENERATOR_4": {
    "lore": [
      "",
      "Works at Night",
      "",
      "MachineTier.END_GAME, MachineType.GENERATOR",
      "⇨ ⚡ 0 J Buffer",
      "⇨ ⚡ 256 J/s",
      "⇨ ⚡ 128 J/s"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Solar Generator 4"
  },
  "SMALL_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.BASIC, MachineType.CAPACITOR",
      "⇨ ⚡ 128 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Small Capacitor"
  },
  "CARBON_PRESS_3": {
    "lore": [
      "",
      "MachineTier.END_GAME, MachineType.MACHINE",
      "⇨ ⚡ Speed: 15x",
      "⇨ ⚡ 180 J/s"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Carbon Press 3"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      112,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Energized Solar Generator",
    "pos": [
      110,
      -60,
      0
    ],
    "carrier": "daylight_detector"
  },
  {
    "item": "Small Energy Capacitor",
    "pos": [
      114,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Carbon Press - III",
    "pos": [
      116,
      -60,
      0
    ],
    "carrier": "black_stained_glass"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      112,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Solar Generator 4",
    "pos": [
      110,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Small Capacitor",
    "pos": [
      114,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Carbon Press 3",
    "pos": [
      116,
      -60,
      0
    ],
    "carrier": "note_block"
  }
]
~~~~

</details>

### FluffyMachines — Barrel round trip

<details><summary>initial</summary>

~~~~text
Paper:
Title: Small Fluffy Barrel (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] lime_stained_glass_pane / Items Stored: 0 / 17280000 / 1 / 0 Stacks | 0%
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] barrier / Empty / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] quartz_slab / Toggle Hologram (On) / 1
  [37] player_head / Toggle Overfill Trash (Off) / 1 / Turn on to delete unstorable items
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] lime_stained_glass_pane / Insert All / 1 / > Click here to insert all / compatible items into the barrel
  [44] red_stained_glass_pane / Extract All / 1 / > Left click to extract / all items to your inventory / > Right click to extract 1 item

Fabric:
Title: Small Fluffy Barrel (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] lime_stained_glass_pane / Items Stored: 0 / 17280000 / 1 / 0.0000 Stacks | 0.0000%
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] barrier / Empty / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] quartz_slab / Toggle Hologram (On) / 1
  [37] player_head / Toggle Overfill Trash (Off) / 1 / Turn on to delete unstorable items
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] lime_stained_glass_pane / Insert All / 1 / Click to insert all compatible items
  [44] red_stained_glass_pane / Extract All / 1 / Left click to extract all / Right click to extract 1 item
~~~~

</details>

<details><summary>afterStore</summary>

~~~~text
Paper:
{
  "inventory": [],
  "window": {
    "title": "Small Fluffy Barrel",
    "size": 45,
    "slots": [
      {
        "slot": 0,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 1,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 2,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 3,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 4,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 5,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 6,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 7,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 8,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 9,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 10,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 11,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 12,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 13,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 14,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 15,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 16,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 17,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 18,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 21,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 22,
        "type": "lime_stained_glass_pane",
        "name": "Items Stored: 0 / 17280000",
        "count": 1,
        "lore": [
          "0 Stacks | 0%"
        ]
      },
      {
        "slot": 23,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 24,
        "type": "cobblestone",
        "name": "Cobblestone",
        "count": 8,
        "lore": []
      },
      {
        "slot": 26,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 27,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 28,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 29,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 30,
        "type": "cyan_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 31,
        "type": "barrier",
        "name": "Empty",
        "count": 1,
        "lore": []
      },
      {
        "slot": 32,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 33,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 34,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 35,
        "type": "orange_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 36,
        "type": "quartz_slab",
        "name": "Toggle Hologram (On)",
        "count": 1,
        "lore": []
      },
      {
        "slot": 37,
        "type": "player_head",
        "name": "Toggle Overfill Trash (Off)",
        "count": 1,
        "lore": [
          "Turn on to delete unstorable items"
        ]
      },
      {
        "slot": 38,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 39,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 40,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 41,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 42,
        "type": "gray_stained_glass_pane",
        "name": " ",
        "count": 1,
        "lore": []
      },
      {
        "slot": 43,
        "type": "lime_stained_glass_pane",
        "name": "Insert All",
        "count": 1,
        "lore": [
          "> Click here to insert all",
          "compatible items into the barrel"
        ]
      },
      {
        "slot": 44,
        "type": "red_stained_glass_pane",
        "name": "Extract All",
        "count": 1,
        "lore": [
          "> Left click to extract",
          "all items to your inventory",
          "> Right click to extract 1 item"
        ]
      }
    ]
  }
}

Fabric:
{
  "inventory": [],
  "window": {
    "slots": [
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 0,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 1,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 2,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 3,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 4,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 5,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 6,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 7,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 8,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 9,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 10,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 11,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 12,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 13,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 14,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 15,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 16,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 17,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 18,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 21,
        "name": " "
      },
      {
        "lore": [
          "0.0000 Stacks | 0.0000%"
        ],
        "count": 1,
        "type": "lime_stained_glass_pane",
        "slot": 22,
        "name": "Items Stored: 0 / 17280000"
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 23,
        "name": " "
      },
      {
        "lore": [],
        "count": 8,
        "type": "cobblestone",
        "slot": 24,
        "name": "Cobblestone"
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 26,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 27,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 28,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 29,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane",
        "slot": 30,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "barrier",
        "slot": 31,
        "name": "Empty"
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 32,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 33,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 34,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "orange_stained_glass_pane",
        "slot": 35,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "quartz_slab",
        "slot": 36,
        "name": "Toggle Hologram (On)"
      },
      {
        "lore": [
          "Turn on to delete unstorable items"
        ],
        "count": 1,
        "type": "player_head",
        "slot": 37,
        "name": "Toggle Overfill Trash (Off)"
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 38,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 39,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 40,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 41,
        "name": " "
      },
      {
        "lore": [],
        "count": 1,
        "type": "gray_stained_glass_pane",
        "slot": 42,
        "name": " "
      },
      {
        "lore": [
          "Click to insert all compatible items"
        ],
        "count": 1,
        "type": "lime_stained_glass_pane",
        "slot": 43,
        "name": "Insert All"
      },
      {
        "lore": [
          "Left click to extract all",
          "Right click to extract 1 item"
        ],
        "count": 1,
        "type": "red_stained_glass_pane",
        "slot": 44,
        "name": "Extract All"
      }
    ],
    "title": "Small Fluffy Barrel",
    "size": 45
  }
}
~~~~

</details>

<details><summary>afterRetrieveWindow</summary>

~~~~text
Paper:
Title: Small Fluffy Barrel (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] lime_stained_glass_pane / Items Stored: 0 / 17280000 / 1 / 0 Stacks | 0%
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] barrier / Empty / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] quartz_slab / Toggle Hologram (On) / 1
  [37] player_head / Toggle Overfill Trash (Off) / 1 / Turn on to delete unstorable items
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] lime_stained_glass_pane / Insert All / 1 / > Click here to insert all / compatible items into the barrel
  [44] red_stained_glass_pane / Extract All / 1 / > Left click to extract / all items to your inventory / > Right click to extract 1 item

Fabric:
Title: Small Fluffy Barrel (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] orange_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [21] cyan_stained_glass_pane /   / 1
  [22] lime_stained_glass_pane / Items Stored: 0 / 17280000 / 1 / 0.0000 Stacks | 0.0000%
  [23] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] cyan_stained_glass_pane /   / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] cyan_stained_glass_pane /   / 1
  [31] barrier / Empty / 1
  [32] orange_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane /   / 1
  [34] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] quartz_slab / Toggle Hologram (On) / 1
  [37] player_head / Toggle Overfill Trash (Off) / 1 / Turn on to delete unstorable items
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] lime_stained_glass_pane / Insert All / 1 / Click to insert all compatible items
  [44] red_stained_glass_pane / Extract All / 1 / Left click to extract all / Right click to extract 1 item
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Small Fluffy Barrel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Small Fluffy Barrel\"",
  "Teleported playthroughbot to 128.500000, -60.000000, 2.500000",
  "Gave 8 [Cobblestone] to playthroughbot",
  "Teleported playthroughbot to 128.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave SMALL_FLUFFY_BARREL.",
  "Teleported playthroughbot to 128.500000, -60.000000, 2.500000",
  "Gave 8 [Cobblestone] to playthroughbot",
  "Teleported playthroughbot to 128.500000, -60.000000, 2.500000"
]
~~~~

</details>

### SlimeTinker — Tinker’s Table

<details><summary>table</summary>

~~~~text
Paper:
Title: Tinker's Tool Table (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] red_stained_glass_pane / Rod Input / 1 /
  [3] light_blue_stained_glass_pane / Input / 1 /
  [4] red_stained_glass_pane / Binder Input / 1 /
  [5] light_blue_stained_glass_pane / Input / 1 /
  [6] red_stained_glass_pane / Head/Blade Input / 1 /
  [7] light_blue_stained_glass_pane / Input / 1 /
  [8] gray_stained_glass_pane /   / 1
  [9] gray_stained_glass_pane /   / 1
  [10] light_blue_stained_glass_pane / Input / 1 /
  [12] light_blue_stained_glass_pane / Input / 1 /
  [14] light_blue_stained_glass_pane / Input / 1 /
  [16] light_blue_stained_glass_pane / Input / 1 /
  [17] gray_stained_glass_pane /   / 1
  [18] gray_stained_glass_pane /   / 1
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] light_blue_stained_glass_pane / Input / 1 /
  [22] light_blue_stained_glass_pane / Input / 1 /
  [23] light_blue_stained_glass_pane / Input / 1 /
  [24] light_blue_stained_glass_pane / Input / 1 /
  [25] light_blue_stained_glass_pane / Input / 1 /
  [26] gray_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] lime_stained_glass_pane / Preview / 1 /
  [29] lime_stained_glass_pane / Preview / 1 /
  [30] lime_stained_glass_pane / Preview / 1 /
  [31] gray_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane / Output / 1 /
  [33] orange_stained_glass_pane / Output / 1 /
  [34] orange_stained_glass_pane / Output / 1 /
  [35] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] lime_stained_glass_pane / Preview / 1 /
  [38] lime_stained_glass_pane / Preview / 1 /
  [39] lime_stained_glass_pane / Preview / 1 /
  [40] smithing_table / Form Tool / 1 /  / Forms a tool from the three given / parts (Rod, Binding and Head/Blade)
  [41] orange_stained_glass_pane / Output / 1 /
  [43] orange_stained_glass_pane / Output / 1 /
  [44] gray_stained_glass_pane /   / 1
  [45] gray_stained_glass_pane /   / 1
  [46] lime_stained_glass_pane / Preview / 1 /
  [47] lime_stained_glass_pane / Preview / 1 /
  [48] lime_stained_glass_pane / Preview / 1 /
  [49] gray_stained_glass_pane /   / 1
  [50] orange_stained_glass_pane / Output / 1 /
  [51] orange_stained_glass_pane / Output / 1 /
  [52] orange_stained_glass_pane / Output / 1 /
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Tool Table (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] stick / Rod / 1
  [3] black_stained_glass_pane /   / 1
  [4] string / Binding / 1
  [5] black_stained_glass_pane /   / 1
  [6] stone_pickaxe / Head / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [10] black_stained_glass_pane /   / 1
  [12] black_stained_glass_pane /   / 1
  [14] black_stained_glass_pane /   / 1
  [16] black_stained_glass_pane /   / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] black_stained_glass_pane /   / 1
  [20] black_stained_glass_pane /   / 1
  [21] black_stained_glass_pane /   / 1
  [22] black_stained_glass_pane /   / 1
  [23] black_stained_glass_pane /   / 1
  [24] black_stained_glass_pane /   / 1
  [25] black_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] black_stained_glass_pane /   / 1
  [29] black_stained_glass_pane /   / 1
  [30] black_stained_glass_pane /   / 1
  [31] black_stained_glass_pane /   / 1
  [32] black_stained_glass_pane /   / 1
  [33] black_stained_glass_pane /   / 1
  [34] black_stained_glass_pane /   / 1
  [35] black_stained_glass_pane /   / 1
  [36] black_stained_glass_pane /   / 1
  [37] black_stained_glass_pane /   / 1
  [38] barrier / Preview / 1
  [39] black_stained_glass_pane /   / 1
  [40] anvil / Craft Tool / 1
  [41] black_stained_glass_pane /   / 1
  [43] black_stained_glass_pane /   / 1
  [44] black_stained_glass_pane /   / 1
  [45] black_stained_glass_pane /   / 1
  [46] black_stained_glass_pane /   / 1
  [47] black_stained_glass_pane /   / 1
  [48] black_stained_glass_pane /   / 1
  [49] black_stained_glass_pane /   / 1
  [50] black_stained_glass_pane /   / 1
  [51] black_stained_glass_pane /   / 1
  [52] black_stained_glass_pane /   / 1
  [53] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Tinker's Tool Table\"",
  "Slimefun 4> You have given playthroughbot 1 \"Tinker's Tool Table\"",
  "Teleported playthroughbot to 144.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 144.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave TINKERS_TABLE.",
  "Teleported playthroughbot to 144.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 144.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Supreme — Basic Ignis Generator

<details><summary>beforeFire</summary>

~~~~text
Paper:
[
  "+ 0 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"0 \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"+ 0 J ⚡\""
]
~~~~

</details>

<details><summary>withFire</summary>

~~~~text
Paper:
[
  "+ 7.5K J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"7.5K \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"+ 7500 J ⚡\""
]
~~~~

</details>

<details><summary>generator</summary>

~~~~text
Paper:
Title: Basic Ignis Generator (27 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gray_stained_glass_pane /   / 1
  [10] gray_stained_glass_pane /   / 1
  [11] gray_stained_glass_pane /   / 1
  [12] gray_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] gray_stained_glass_pane /   / 1
  [19] gray_stained_glass_pane /   / 1
  [20] gray_stained_glass_pane /   / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1

Fabric:
Title: Basic Ignis Generator (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fBasic Ignis Generator / 1
  [22] clock / §8████████ §7standby / 1
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "SUPREME_BASIC_IGNIS_GENERATOR": {
    "slot": 0,
    "type": "orange_concrete",
    "name": "Basic Ignis Generator",
    "count": 1,
    "lore": [
      "Basic Generator",
      "⇨ ⚡ 5,000.00 J Buffer",
      "⇨ ⚡ 2,500.00 J/tick",
      "Need fire under this block to work",
      "",
      "Supreme Machine"
    ]
  },
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  }
}

Fabric:
{
  "SUPREME_BASIC_IGNIS_GENERATOR": {
    "lore": [
      "Need fire under this block to work",
      "",
      "Supreme Machine"
    ],
    "count": 1,
    "type": "orange_concrete",
    "slot": 0,
    "name": "Basic Ignis Generator"
  },
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  }
}
~~~~

</details>

### InfinityExpansion — Infinity Reactor

<details><summary>reactor</summary>

~~~~text
Paper:
Title: Infinity Reactor (27 slots)
  [0] white_stained_glass_pane / Infinity Ingot Input / 1
  [1] white_stained_glass_pane / Infinity Ingot Input / 1
  [2] white_stained_glass_pane / Infinity Ingot Input / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] black_stained_glass_pane / Void Ingot Input / 1
  [7] black_stained_glass_pane / Void Ingot Input / 1
  [8] black_stained_glass_pane / Void Ingot Input / 1
  [9] white_stained_glass_pane / Infinity Ingot Input / 1
  [11] white_stained_glass_pane / Infinity Ingot Input / 1
  [12] gray_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] black_stained_glass_pane / Void Ingot Input / 1
  [17] black_stained_glass_pane / Void Ingot Input / 1
  [18] white_stained_glass_pane / Infinity Ingot Input / 1
  [19] white_stained_glass_pane / Infinity Ingot Input / 1
  [20] white_stained_glass_pane / Infinity Ingot Input / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] black_stained_glass_pane / Void Ingot Input / 1
  [25] black_stained_glass_pane / Void Ingot Input / 1
  [26] black_stained_glass_pane / Void Ingot Input / 1

Fabric:
Title: Infinity Reactor (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fInfinity Reactor / 1
  [22] clock / §8████████ §7standby / 1
~~~~

</details>

<details><summary>missingVoid</summary>

~~~~text
Paper:
Title: Infinity Reactor (27 slots)
  [0] white_stained_glass_pane / Infinity Ingot Input / 1
  [1] white_stained_glass_pane / Infinity Ingot Input / 1
  [2] white_stained_glass_pane / Infinity Ingot Input / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] black_stained_glass_pane / Void Ingot Input / 1
  [7] black_stained_glass_pane / Void Ingot Input / 1
  [8] black_stained_glass_pane / Void Ingot Input / 1
  [9] white_stained_glass_pane / Infinity Ingot Input / 1
  [10] iron_ingot / Infinity Ingot / 1 / The fury of the cosmos / in the palm of your hand
  [11] white_stained_glass_pane / Infinity Ingot Input / 1
  [12] gray_stained_glass_pane /   / 1
  [13] red_stained_glass_pane / Input more Void Ingots / 1
  [14] gray_stained_glass_pane /   / 1
  [15] black_stained_glass_pane / Void Ingot Input / 1
  [17] black_stained_glass_pane / Void Ingot Input / 1
  [18] white_stained_glass_pane / Infinity Ingot Input / 1
  [19] white_stained_glass_pane / Infinity Ingot Input / 1
  [20] white_stained_glass_pane / Infinity Ingot Input / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] black_stained_glass_pane / Void Ingot Input / 1
  [25] black_stained_glass_pane / Void Ingot Input / 1
  [26] black_stained_glass_pane / Void Ingot Input / 1

Fabric:
Title: Infinity Reactor (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fInfinity Reactor / 1
  [19] iron_ingot / Infinity Ingot / 1
  [22] clock / §8████████ §7standby / 1
~~~~

</details>

<details><summary>networkBeforeFuel</summary>

~~~~text
Paper:
[
  "+ 0 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"0 \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"+ 0 J ⚡\""
]
~~~~

</details>

<details><summary>fueled</summary>

~~~~text
Paper:
Title: Infinity Reactor (27 slots)
  [0] white_stained_glass_pane / Infinity Ingot Input / 1
  [1] white_stained_glass_pane / Infinity Ingot Input / 1
  [2] white_stained_glass_pane / Infinity Ingot Input / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] black_stained_glass_pane / Void Ingot Input / 1
  [7] black_stained_glass_pane / Void Ingot Input / 1
  [8] black_stained_glass_pane / Void Ingot Input / 1
  [9] white_stained_glass_pane / Infinity Ingot Input / 1
  [11] white_stained_glass_pane / Infinity Ingot Input / 1
  [12] gray_stained_glass_pane /   / 1
  [13] lime_stained_glass_pane / Starting Generation / 1 / Time until infinity ingot needed: 196000 / Time until void ingot needed: 32000
  [14] gray_stained_glass_pane /   / 1
  [15] black_stained_glass_pane / Void Ingot Input / 1
  [17] black_stained_glass_pane / Void Ingot Input / 1
  [18] white_stained_glass_pane / Infinity Ingot Input / 1
  [19] white_stained_glass_pane / Infinity Ingot Input / 1
  [20] white_stained_glass_pane / Infinity Ingot Input / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] black_stained_glass_pane / Void Ingot Input / 1
  [25] black_stained_glass_pane / Void Ingot Input / 1
  [26] black_stained_glass_pane / Void Ingot Input / 1

Fabric:
Title: Infinity Reactor (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fInfinity Reactor / 1
  [22] clock / §8████████ §7standby / 1
~~~~

</details>

<details><summary>networkWithFuel</summary>

~~~~text
Paper:
[
  "+ 240K J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"+ \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_green\",\"bold\":true},{\"text\":\"240K \",\"italic\":false,\"color\":\"green\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"+ 360000 J ⚡\""
]
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "INFINITY_REACTOR": {
    "slot": 0,
    "type": "beacon",
    "name": "Infinity Reactor",
    "count": 1,
    "lore": [
      "Generates power through the compression",
      "of Void and Infinity Ingots",
      "",
      "⇨ ⚡ 120,000,000 J Buffer",
      "⇨ ⚡ 240,000 J/s"
    ]
  },
  "INFINITE_INGOT": {
    "slot": 0,
    "type": "iron_ingot",
    "name": "Infinity Ingot",
    "count": 1,
    "lore": [
      "The fury of the cosmos",
      "in the palm of your hand"
    ]
  },
  "VOID_INGOT": {
    "slot": 1,
    "type": "netherite_ingot",
    "name": "Void Ingot",
    "count": 1,
    "lore": [
      "The emptiness of the cosmos",
      "in the palm of your hand"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "INFINITY_REACTOR": {
    "lore": [],
    "count": 1,
    "type": "beacon",
    "slot": 0,
    "name": "Infinity Reactor"
  },
  "INFINITE_INGOT": {
    "lore": [],
    "count": 1,
    "type": "iron_ingot",
    "slot": 0,
    "name": "Infinity Ingot"
  },
  "VOID_INGOT": {
    "lore": [],
    "count": 1,
    "type": "netherite_ingot",
    "slot": 1,
    "name": "Void Ingot"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      174,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      175,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Infinity Reactor",
    "pos": [
      176,
      -60,
      0
    ],
    "carrier": "beacon"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      174,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      175,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Infinity Reactor",
    "pos": [
      176,
      -60,
      0
    ],
    "carrier": "beacon"
  }
]
~~~~

</details>

### Networks — Blueprint-to-storage automation

<details><summary>encoder</summary>

~~~~text
Paper:
Title: Network Recipe Encoder (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gray_stained_glass_pane /   / 1
  [10] blue_stained_glass_pane / Blank Blueprint / 1
  [11] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] blue_stained_glass_pane / Click to encode when valid / 1
  [17] gray_stained_glass_pane /   / 1
  [18] gray_stained_glass_pane /   / 1
  [20] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] blue_stained_glass_pane / Blank Blueprint / 1
  [29] gray_stained_glass_pane /   / 1
  [33] gray_stained_glass_pane /   / 1
  [35] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Network Recipe Encoder (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] paper / Blueprint → / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] crafting_table / Encode (20,000 J) / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>encoderLoaded</summary>

~~~~text
Paper:
Title: Network Recipe Encoder (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gray_stained_glass_pane /   / 1
  [10] blue_stained_glass_pane / Blank Blueprint / 1
  [11] gray_stained_glass_pane /   / 1
  [12] oak_log / Oak Log / 1
  [15] gray_stained_glass_pane /   / 1
  [16] blue_stained_glass_pane / Click to encode when valid / 1
  [17] gray_stained_glass_pane /   / 1
  [18] gray_stained_glass_pane /   / 1
  [19] blue_dye / Crafting Blueprint / 1 /  / A blank blueprint that can / be used to store a crafting / recipe. /  / Tool
  [20] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] blue_stained_glass_pane / Blank Blueprint / 1
  [29] gray_stained_glass_pane /   / 1
  [33] gray_stained_glass_pane /   / 1
  [35] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Network Recipe Encoder (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] oak_log / Oak Log / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] paper / Blueprint → / 1
  [10] blue_dye / Crafting Blueprint / 1 /  / A blank blueprint that can / be used to store a crafting / recipe. /  / Tool
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] crafting_table / Encode (20,000 J) / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>encoded</summary>

~~~~text
Paper:
Title: Network Recipe Encoder (45 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gray_stained_glass_pane /   / 1
  [10] blue_stained_glass_pane / Blank Blueprint / 1
  [11] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] blue_stained_glass_pane / Click to encode when valid / 1
  [17] gray_stained_glass_pane /   / 1
  [18] gray_stained_glass_pane /   / 1
  [20] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] blue_stained_glass_pane / Blank Blueprint / 1
  [29] gray_stained_glass_pane /   / 1
  [33] gray_stained_glass_pane /   / 1
  [34] blue_dye / Crafting Blueprint / 1 / Assigned Recipe / Oak Log / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing /  / Outputting / Oak Planks
  [35] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] gray_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [39] gray_stained_glass_pane /   / 1
  [40] gray_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] gray_stained_glass_pane /   / 1
  [43] gray_stained_glass_pane /   / 1
  [44] gray_stained_glass_pane /   / 1

Fabric:
Title: Network Recipe Encoder (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] paper / Blueprint → / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] crafting_table / Encode (20,000 J) / 1
  [16] blue_dye / Crafting Blueprint / 1 / Makes 4 × Oak Planks / 1: Oak Log
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>cell</summary>

~~~~text
Paper:
Title: Network Cell (54 slots)

Fabric:
Title: Network Cell (54 slots)
~~~~

</details>

<details><summary>cellLoaded</summary>

~~~~text
Paper:
Title: Network Cell (54 slots)
  [0] oak_log / Oak Log / 2

Fabric:
Title: Network Cell (54 slots)
  [0] oak_log / Oak Log / 2
~~~~

</details>

<details><summary>autoCrafter</summary>

~~~~text
Paper:
Title: Network Auto Crafter (27 slots)
  [0] blue_stained_glass_pane / Crafting Blueprint / 1
  [1] blue_stained_glass_pane / Crafting Blueprint / 1
  [2] blue_stained_glass_pane / Crafting Blueprint / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] green_stained_glass_pane / Output / 1
  [7] green_stained_glass_pane / Output / 1
  [8] green_stained_glass_pane / Output / 1
  [9] blue_stained_glass_pane / Crafting Blueprint / 1
  [11] blue_stained_glass_pane / Crafting Blueprint / 1
  [12] gray_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] green_stained_glass_pane / Output / 1
  [17] green_stained_glass_pane / Output / 1
  [18] blue_stained_glass_pane / Crafting Blueprint / 1
  [19] blue_stained_glass_pane / Crafting Blueprint / 1
  [20] blue_stained_glass_pane / Crafting Blueprint / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] green_stained_glass_pane / Output / 1
  [25] green_stained_glass_pane / Output / 1
  [26] green_stained_glass_pane / Output / 1

Fabric:
Title: Network Auto Crafter (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] paper / Blueprint → / 1
  [11] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [20] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [21] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>autoCrafterAfter</summary>

~~~~text
Paper:
Title: Network Auto Crafter (27 slots)
  [0] blue_stained_glass_pane / Crafting Blueprint / 1
  [1] blue_stained_glass_pane / Crafting Blueprint / 1
  [2] blue_stained_glass_pane / Crafting Blueprint / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] green_stained_glass_pane / Output / 1
  [7] green_stained_glass_pane / Output / 1
  [8] green_stained_glass_pane / Output / 1
  [9] blue_stained_glass_pane / Crafting Blueprint / 1
  [10] blue_dye / Crafting Blueprint / 1 / Assigned Recipe / Oak Log / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing / Nothing /  / Outputting / Oak Planks
  [11] blue_stained_glass_pane / Crafting Blueprint / 1
  [12] gray_stained_glass_pane /   / 1
  [13] gray_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] green_stained_glass_pane / Output / 1
  [17] green_stained_glass_pane / Output / 1
  [18] blue_stained_glass_pane / Crafting Blueprint / 1
  [19] blue_stained_glass_pane / Crafting Blueprint / 1
  [20] blue_stained_glass_pane / Crafting Blueprint / 1
  [21] gray_stained_glass_pane /   / 1
  [22] gray_stained_glass_pane /   / 1
  [23] gray_stained_glass_pane /   / 1
  [24] green_stained_glass_pane / Output / 1
  [25] green_stained_glass_pane / Output / 1
  [26] green_stained_glass_pane / Output / 1

Fabric:
Title: Network Auto Crafter (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] paper / Blueprint → / 1
  [10] blue_dye / Crafting Blueprint / 1 / Makes 4 × Oak Planks / 1: Oak Log
  [11] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [20] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [21] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>grid</summary>

~~~~text
Paper:
Title: Network Grid (54 slots)
  [17] gray_stained_glass_pane /   / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1
  [35] name_tag / Set Filter (Right Click to Clear) / 1
  [44] red_stained_glass_pane / Previous Page / 1
  [53] red_stained_glass_pane / Next Page / 1

Fabric:
Title: Network Grid (54 slots)
  [0] oak_planks / Oak Planks / 8 /  / Amount: 8 / Left: take 1  Right: take a stack / Shift+Right: stack to inventory
  [17] light_gray_stained_glass_pane / Light Gray Stained Glass Pane / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1 / Sorting: A-Z
  [35] name_tag / Set Filter (Right Click to Clear) / 1 / No filter set
  [44] red_stained_glass_pane / Previous Page / 1 / Page 1
  [53] red_stained_glass_pane / Next Page / 1
~~~~

</details>

<details><summary>gridAfter</summary>

~~~~text
Paper:
Title: Network Grid (54 slots)
  [0] oak_planks / Oak Planks / 1 /  / Amount: 8
  [1] light_gray_stained_glass_pane /   / 1
  [2] light_gray_stained_glass_pane /   / 1
  [3] light_gray_stained_glass_pane /   / 1
  [4] light_gray_stained_glass_pane /   / 1
  [5] light_gray_stained_glass_pane /   / 1
  [6] light_gray_stained_glass_pane /   / 1
  [7] light_gray_stained_glass_pane /   / 1
  [9] light_gray_stained_glass_pane /   / 1
  [10] light_gray_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [13] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [16] light_gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] light_gray_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1
  [27] light_gray_stained_glass_pane /   / 1
  [28] light_gray_stained_glass_pane /   / 1
  [29] light_gray_stained_glass_pane /   / 1
  [30] light_gray_stained_glass_pane /   / 1
  [31] light_gray_stained_glass_pane /   / 1
  [32] light_gray_stained_glass_pane /   / 1
  [33] light_gray_stained_glass_pane /   / 1
  [34] light_gray_stained_glass_pane /   / 1
  [35] name_tag / Set Filter (Right Click to Clear) / 1
  [36] light_gray_stained_glass_pane /   / 1
  [37] light_gray_stained_glass_pane /   / 1
  [38] light_gray_stained_glass_pane /   / 1
  [39] light_gray_stained_glass_pane /   / 1
  [40] light_gray_stained_glass_pane /   / 1
  [41] light_gray_stained_glass_pane /   / 1
  [42] light_gray_stained_glass_pane /   / 1
  [43] light_gray_stained_glass_pane /   / 1
  [44] red_stained_glass_pane / Previous Page / 1
  [45] light_gray_stained_glass_pane /   / 1
  [46] light_gray_stained_glass_pane /   / 1
  [47] light_gray_stained_glass_pane /   / 1
  [48] light_gray_stained_glass_pane /   / 1
  [49] light_gray_stained_glass_pane /   / 1
  [50] light_gray_stained_glass_pane /   / 1
  [51] light_gray_stained_glass_pane /   / 1
  [52] light_gray_stained_glass_pane /   / 1
  [53] red_stained_glass_pane / Next Page / 1

Fabric:
Title: Network Grid (54 slots)
  [0] oak_planks / Oak Planks / 8 /  / Amount: 8 / Left: take 1  Right: take a stack / Shift+Right: stack to inventory
  [17] light_gray_stained_glass_pane / Light Gray Stained Glass Pane / 1
  [26] blue_stained_glass_pane / Change Sort Order / 1 / Sorting: A-Z
  [35] name_tag / Set Filter (Right Click to Clear) / 1 / No filter set
  [44] red_stained_glass_pane / Previous Page / 1 / Page 1
  [53] red_stained_glass_pane / Next Page / 1
~~~~

</details>

<details><summary>cellAfter</summary>

~~~~text
Paper:
Title: Network Cell (54 slots)
  [1] oak_planks / Oak Planks / 8

Fabric:
Title: Network Cell (54 slots)
  [1] oak_planks / Oak Planks / 8
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "INFINITE_PANEL": {
    "slot": 0,
    "type": "light_blue_glazed_terracotta",
    "name": "Infinity Panel",
    "count": 1,
    "lore": [
      "Generates energy from the cosmos",
      "",
      "⇨ ⚡ 6,000,000 J Buffer",
      "⇨ ⚡ 120,000 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "NTW_CONTROLLER": {
    "slot": 0,
    "type": "black_stained_glass",
    "name": "Network Controller",
    "count": 1,
    "lore": [
      "",
      "The Network controller is the brain",
      "for the whole network. Max 1 per network.",
      "",
      "Machine"
    ]
  },
  "NTW_CELL": {
    "slot": 0,
    "type": "honeycomb_block",
    "name": "Network Cell",
    "count": 1,
    "lore": [
      "",
      "The Network Cell is a large",
      "(double chest) inventory that can",
      "be accessed both from the network",
      "and in the world.",
      "",
      "Machine"
    ]
  },
  "NTW_GRID": {
    "slot": 0,
    "type": "note_block",
    "name": "Network Grid",
    "count": 1,
    "lore": [
      "",
      "The Network Grid shows you all",
      "the items you have in the network",
      "and lets you insert or withdraw",
      "directly.",
      "",
      "Machine"
    ]
  },
  "NTW_CAPACITOR_3": {
    "slot": 0,
    "type": "black_glazed_terracotta",
    "name": "Network Capacitor (3)",
    "count": 1,
    "lore": [
      "",
      "The Network Capacitor can take",
      "power in and store it for use",
      "within the network.",
      "",
      "Capacity: 100,000",
      "",
      "Machine"
    ]
  },
  "NTW_RECIPE_ENCODER": {
    "slot": 0,
    "type": "target",
    "name": "Network Recipe Encoder",
    "count": 1,
    "lore": [
      "",
      "Used to form a Crafting Blueprint",
      "from input items.",
      "",
      "Network Drain: 20,000/encode",
      "",
      "Machine"
    ]
  },
  "NTW_AUTO_CRAFTER": {
    "slot": 0,
    "type": "black_glazed_terracotta",
    "name": "Network Auto Crafter",
    "count": 1,
    "lore": [
      "",
      "The Network Auto Crafter accepts",
      "a crafting blueprint. When the",
      "blueprint output item is requested",
      "while there is none in the network",
      "it will be crafted if you have",
      "materials.",
      "",
      "Network Drain: 64/craft",
      "",
      "Machine"
    ]
  },
  "NTW_CRAFTING_BLUEPRINT": {
    "slot": 0,
    "type": "blue_dye",
    "name": "Crafting Blueprint",
    "count": 1,
    "lore": [
      "",
      "A blank blueprint that can",
      "be used to store a crafting",
      "recipe.",
      "",
      "Tool"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "INFINITE_PANEL": {
    "lore": [],
    "count": 1,
    "type": "light_blue_glazed_terracotta",
    "slot": 0,
    "name": "Infinity Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "NTW_CONTROLLER": {
    "lore": [
      "",
      "The Network controller is the brain",
      "for the whole network. Max 1 per network.",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "black_stained_glass",
    "slot": 0,
    "name": "Network Controller"
  },
  "NTW_CELL": {
    "lore": [
      "",
      "The Network Cell is a large",
      "(double chest) inventory that can",
      "be accessed both from the network",
      "and in the world.",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "honeycomb_block",
    "slot": 0,
    "name": "Network Cell"
  },
  "NTW_GRID": {
    "lore": [
      "",
      "The Network Grid shows you all",
      "the items you have in the network",
      "and lets you insert or withdraw",
      "directly.",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Network Grid"
  },
  "NTW_CAPACITOR_3": {
    "lore": [
      "",
      "The Network Capacitor can take",
      "power in and store it for use",
      "within the network.",
      "",
      "Capacity: 100000",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "black_glazed_terracotta",
    "slot": 0,
    "name": "Network Capacitor (3)"
  },
  "NTW_RECIPE_ENCODER": {
    "lore": [
      "",
      "Used to form a Crafting Blueprint",
      "from input items.",
      "",
      "Network Drain: 20000/encode",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "target",
    "slot": 0,
    "name": "Network Recipe Encoder"
  },
  "NTW_AUTO_CRAFTER": {
    "lore": [
      "",
      "The Network Auto Crafter accepts",
      "a crafting blueprint. When the",
      "blueprint output item is requested",
      "while there is none in the network",
      "it will be crafted if you have",
      "materials.",
      "",
      "Network Drain: 64/craft",
      "",
      "Machine"
    ],
    "count": 1,
    "type": "black_glazed_terracotta",
    "slot": 0,
    "name": "Network Auto Crafter"
  },
  "NTW_CRAFTING_BLUEPRINT": {
    "lore": [
      "",
      "A blank blueprint that can",
      "be used to store a crafting",
      "recipe.",
      "",
      "Tool"
    ],
    "count": 1,
    "type": "blue_dye",
    "slot": 0,
    "name": "Crafting Blueprint"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      190,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Infinity Panel",
    "pos": [
      189,
      -60,
      0
    ],
    "carrier": "light_blue_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      190,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "Network Controller",
    "pos": [
      192,
      -60,
      0
    ],
    "carrier": "black_stained_glass"
  },
  {
    "item": "Network Cell",
    "pos": [
      193,
      -60,
      0
    ],
    "carrier": "honeycomb_block"
  },
  {
    "item": "Network Grid",
    "pos": [
      194,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Network Capacitor (3)",
    "pos": [
      191,
      -60,
      0
    ],
    "carrier": "black_glazed_terracotta"
  },
  {
    "item": "Network Recipe Encoder",
    "pos": [
      192,
      -60,
      1
    ],
    "carrier": "target"
  },
  {
    "item": "Network Auto Crafter",
    "pos": [
      193,
      -60,
      1
    ],
    "carrier": "black_glazed_terracotta"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      190,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Infinity Panel",
    "pos": [
      189,
      -60,
      0
    ],
    "carrier": "light_blue_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      190,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Network Controller",
    "pos": [
      192,
      -60,
      0
    ],
    "carrier": "black_stained_glass"
  },
  {
    "item": "Network Cell",
    "pos": [
      193,
      -60,
      0
    ],
    "carrier": "honeycomb_block"
  },
  {
    "item": "Network Grid",
    "pos": [
      194,
      -60,
      0
    ],
    "carrier": "note_block"
  },
  {
    "item": "Network Capacitor (3)",
    "pos": [
      191,
      -60,
      0
    ],
    "carrier": "black_glazed_terracotta"
  },
  {
    "item": "Network Recipe Encoder",
    "pos": [
      192,
      -60,
      1
    ],
    "carrier": "target"
  },
  {
    "item": "Network Auto Crafter",
    "pos": [
      193,
      -60,
      1
    ],
    "carrier": "black_glazed_terracotta"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 190.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Infinity Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Infinity Panel\"",
  "Teleported playthroughbot to 189.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 190.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Network Controller\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Controller\"",
  "Teleported playthroughbot to 192.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Cell\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Cell\"",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Grid\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Grid\"",
  "Teleported playthroughbot to 194.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Capacitor (3)\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Capacitor (3)\"",
  "Teleported playthroughbot to 191.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Network Recipe Encoder\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Recipe Encoder\"",
  "Teleported playthroughbot to 192.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Network Auto Crafter\"",
  "Slimefun 4> You have given playthroughbot 1 \"Network Auto Crafter\"",
  "Teleported playthroughbot to 193.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Crafting Blueprint\"",
  "Slimefun 4> You have given playthroughbot 1 \"Crafting Blueprint\"",
  "Gave 3 [Oak Log] to playthroughbot",
  "Teleported playthroughbot to 192.500000, -60.000000, 3.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 3.500000",
  "Teleported playthroughbot to 194.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 190.500000, -60.000000, 2.500000",
  "Gave INFINITE_PANEL.",
  "Teleported playthroughbot to 189.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 190.500000, -60.000000, 3.500000",
  "Gave NTW_CONTROLLER.",
  "Teleported playthroughbot to 192.500000, -60.000000, 2.500000",
  "Gave NTW_CELL.",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000",
  "Gave NTW_GRID.",
  "Teleported playthroughbot to 194.500000, -60.000000, 2.500000",
  "Gave NTW_CAPACITOR_3.",
  "Teleported playthroughbot to 191.500000, -60.000000, 2.500000",
  "Gave NTW_RECIPE_ENCODER.",
  "Teleported playthroughbot to 192.500000, -60.000000, 3.500000",
  "Gave NTW_AUTO_CRAFTER.",
  "Teleported playthroughbot to 193.500000, -60.000000, 3.500000",
  "Gave NTW_CRAFTING_BLUEPRINT.",
  "Gave 3 [Oak Log] to playthroughbot",
  "Teleported playthroughbot to 192.500000, -60.000000, 3.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 3.500000",
  "Teleported playthroughbot to 194.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 193.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Galactifun — Tier-One Rocket assembly

<details><summary>idDiff</summary>

~~~~text
Paper:
{
  "GF_ASSEMBLY_TABLE": "ASSEMBLY_TABLE",
  "GF_ROCKET_ENGINE": "ROCKET_ENGINE",
  "GF_NOSE_CONE": "NOSE_CONE",
  "GF_HEAVY_DUTY_SHEET": "HEAVY_DUTY_SHEET",
  "GF_ADVANCED_PROCESSING_UNIT": "ADVANCED_PROCESSING_UNIT",
  "GF_FUEL_TANK": "FUEL_TANK",
  "GF_LIFE_SUPPORT_MODULE": "LIFE_SUPPORT_MODULE",
  "GF_ROCKET_TIER_ONE": "ROCKET_TIER_ONE"
}

Fabric:
{
  "GF_ASSEMBLY_TABLE": "GF_ASSEMBLY_TABLE",
  "GF_ROCKET_ENGINE": "GF_ROCKET_ENGINE",
  "GF_NOSE_CONE": "GF_NOSE_CONE",
  "GF_HEAVY_DUTY_SHEET": "GF_HEAVY_DUTY_SHEET",
  "GF_ADVANCED_PROCESSING_UNIT": "GF_ADVANCED_PROCESSING_UNIT",
  "GF_FUEL_TANK": "GF_FUEL_TANK",
  "GF_LIFE_SUPPORT_MODULE": "GF_LIFE_SUPPORT_MODULE",
  "GF_ROCKET_TIER_ONE": "GF_ROCKET_TIER_ONE"
}
~~~~

</details>

<details><summary>assemblyTable</summary>

~~~~text
Paper:
Title: Assembly Table (54 slots)
  [6] gray_stained_glass_pane /   / 1
  [7] book / Recipes / 1
  [8] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] lime_stained_glass_pane / Click To Craft! / 1
  [17] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane / Output / 1
  [34] orange_stained_glass_pane / Output / 1
  [35] orange_stained_glass_pane / Output / 1
  [42] orange_stained_glass_pane / Output / 1
  [44] orange_stained_glass_pane / Output / 1
  [51] orange_stained_glass_pane / Output / 1
  [52] orange_stained_glass_pane / Output / 1
  [53] orange_stained_glass_pane / Output / 1

Fabric:
Title: Assembly Table (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAssembly Table / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
~~~~

</details>

<details><summary>assemblyLoaded</summary>

~~~~text
Paper:
Title: Assembly Table (54 slots)
  [2] redstone_torch / Nose Cone / 1
  [3] redstone_torch / Nose Cone / 1
  [6] gray_stained_glass_pane /   / 1
  [7] book / Recipes / 1
  [8] gray_stained_glass_pane /   / 1
  [11] paper / Heavy Duty Sheet / 1
  [12] paper / Heavy Duty Sheet / 1
  [15] gray_stained_glass_pane /   / 1
  [16] lime_stained_glass_pane / Click To Craft! / 1
  [17] gray_stained_glass_pane /   / 1
  [19] paper / Heavy Duty Sheet / 1
  [20] player_head / Advanced Processing Unit / 1
  [21] player_head / Advanced Processing Unit / 1
  [22] paper / Heavy Duty Sheet / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [27] paper / Heavy Duty Sheet / 1
  [28] player_head / Fuel Tank / 1
  [29] player_head / Life Support Module / 1
  [30] player_head / Life Support Module / 1
  [31] player_head / Fuel Tank / 1
  [32] paper / Heavy Duty Sheet / 1
  [33] orange_stained_glass_pane / Output / 1
  [34] orange_stained_glass_pane / Output / 1
  [35] orange_stained_glass_pane / Output / 1
  [36] paper / Heavy Duty Sheet / 1
  [37] player_head / Fuel Tank / 1
  [38] player_head / Fuel Tank / 1
  [39] player_head / Fuel Tank / 1
  [40] player_head / Fuel Tank / 1
  [41] paper / Heavy Duty Sheet / 1
  [42] orange_stained_glass_pane / Output / 1
  [44] orange_stained_glass_pane / Output / 1
  [45] paper / Heavy Duty Sheet / 1
  [47] flint_and_steel / Rocket Engine / 1
  [48] flint_and_steel / Rocket Engine / 1
  [50] paper / Heavy Duty Sheet / 1
  [51] orange_stained_glass_pane / Output / 1
  [52] orange_stained_glass_pane / Output / 1
  [53] orange_stained_glass_pane / Output / 1

Fabric:
Title: Assembly Table (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAssembly Table / 1
  [11] paper / Heavy Duty Sheet / 1
  [12] paper / Heavy Duty Sheet / 1
  [19] paper / Heavy Duty Sheet / 1
  [20] player_head / Advanced Processing Unit / 1
  [21] player_head / Advanced Processing Unit / 1
  [22] clock / §8████████ §7standby / 1
  [28] player_head / Fuel Tank / 1
  [29] player_head / Life Support Module / 1
  [30] player_head / Life Support Module / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
~~~~

</details>

<details><summary>assemblyResult</summary>

~~~~text
Paper:
Title: Assembly Table (54 slots)
  [6] gray_stained_glass_pane /   / 1
  [7] book / Recipes / 1
  [8] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] lime_stained_glass_pane / Click To Craft! / 1
  [17] gray_stained_glass_pane /   / 1
  [24] gray_stained_glass_pane /   / 1
  [25] gray_stained_glass_pane /   / 1
  [26] gray_stained_glass_pane /   / 1
  [33] orange_stained_glass_pane / Output / 1
  [34] orange_stained_glass_pane / Output / 1
  [35] orange_stained_glass_pane / Output / 1
  [42] orange_stained_glass_pane / Output / 1
  [43] player_head / Chemical Rocket Tier 1 / 1 /  / Fuel Capacity: 10 / Cargo Capacity: 9
  [44] orange_stained_glass_pane / Output / 1
  [51] orange_stained_glass_pane / Output / 1
  [52] orange_stained_glass_pane / Output / 1
  [53] orange_stained_glass_pane / Output / 1

Fabric:
Title: Assembly Table (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAssembly Table / 1
  [11] paper / Heavy Duty Sheet / 1
  [12] paper / Heavy Duty Sheet / 1
  [19] paper / Heavy Duty Sheet / 1
  [20] player_head / Advanced Processing Unit / 1
  [21] player_head / Advanced Processing Unit / 1
  [22] clock / §8████████ §7standby / 1
  [28] player_head / Fuel Tank / 1
  [29] player_head / Life Support Module / 1
  [30] player_head / Life Support Module / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(2048 / 2048 J) / 1
~~~~

</details>

<details><summary>retrieved</summary>

~~~~text
Paper:
{
  "slot": 0,
  "type": "player_head",
  "name": "Chemical Rocket Tier 1",
  "count": 1,
  "lore": [
    "",
    "Fuel Capacity: 10",
    "Cargo Capacity: 9"
  ]
}

Fabric:
(none)
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "CELESTIAL_PANEL": {
    "slot": 0,
    "type": "yellow_glazed_terracotta",
    "name": "Celestial Panel",
    "count": 1,
    "lore": [
      "Generates energy from the sun",
      "",
      "⇨ ⚡ 75,000 J Buffer",
      "⇨ ⚡ 1,500 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "ASSEMBLY_TABLE": {
    "slot": 0,
    "type": "smithing_table",
    "name": "Assembly Table",
    "count": 1,
    "lore": [
      "",
      "Used to construct many things",
      "",
      "End-Game Machine",
      "⇨ ⚡ 2048 J/Craft"
    ]
  },
  "ROCKET_ENGINE": {
    "slot": 0,
    "type": "flint_and_steel",
    "name": "Rocket Engine",
    "count": 2,
    "lore": []
  },
  "NOSE_CONE": {
    "slot": 1,
    "type": "redstone_torch",
    "name": "Nose Cone",
    "count": 2,
    "lore": []
  },
  "HEAVY_DUTY_SHEET": {
    "slot": 2,
    "type": "paper",
    "name": "Heavy Duty Sheet",
    "count": 10,
    "lore": []
  },
  "ADVANCED_PROCESSING_UNIT": {
    "slot": 3,
    "type": "player_head",
    "name": "Advanced Processing Unit",
    "count": 2,
    "lore": []
  },
  "FUEL_TANK": {
    "slot": 4,
    "type": "player_head",
    "name": "Fuel Tank",
    "count": 6,
    "lore": []
  },
  "LIFE_SUPPORT_MODULE": {
    "slot": 5,
    "type": "player_head",
    "name": "Life Support Module",
    "count": 2,
    "lore": []
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "GF_ASSEMBLY_TABLE": {
    "lore": [
      "Used to construct many things",
      "",
      "End Game Machine",
      "⇨ ⚡ 2048 J Buffer",
      "⇨ ⚡ 2048 J/Craft"
    ],
    "count": 1,
    "type": "smithing_table",
    "slot": 0,
    "name": "Assembly Table"
  },
  "GF_ROCKET_ENGINE": {
    "lore": [],
    "count": 1,
    "type": "flint_and_steel",
    "slot": 0,
    "name": "Rocket Engine"
  },
  "GF_NOSE_CONE": {
    "lore": [],
    "count": 2,
    "type": "redstone_torch",
    "slot": 2,
    "name": "Nose Cone"
  },
  "GF_HEAVY_DUTY_SHEET": {
    "lore": [],
    "count": 10,
    "type": "paper",
    "slot": 3,
    "name": "Heavy Duty Sheet"
  },
  "GF_ADVANCED_PROCESSING_UNIT": {
    "lore": [],
    "count": 2,
    "type": "player_head",
    "slot": 4,
    "name": "Advanced Processing Unit"
  },
  "GF_FUEL_TANK": {
    "lore": [],
    "count": 6,
    "type": "player_head",
    "slot": 5,
    "name": "Fuel Tank"
  },
  "GF_LIFE_SUPPORT_MODULE": {
    "lore": [],
    "count": 2,
    "type": "player_head",
    "slot": 6,
    "name": "Life Support Module"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      206,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      205,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      206,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "Assembly Table",
    "pos": [
      208,
      -60,
      0
    ],
    "carrier": "smithing_table"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      206,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      205,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      206,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Assembly Table",
    "pos": [
      208,
      -60,
      0
    ],
    "carrier": "smithing_table"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 206.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Celestial Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Celestial Panel\"",
  "Teleported playthroughbot to 205.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 206.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Assembly Table\"",
  "Slimefun 4> You have given playthroughbot 1 \"Assembly Table\"",
  "Teleported playthroughbot to 208.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 2 \"Rocket Engine\"",
  "Slimefun 4> You have given playthroughbot 2 \"Rocket Engine\"",
  "Slimefun 4> You have been given 2 \"Nose Cone\"",
  "Slimefun 4> You have given playthroughbot 2 \"Nose Cone\"",
  "Slimefun 4> You have been given 10 \"Heavy Duty Sheet\"",
  "Slimefun 4> You have given playthroughbot 10 \"Heavy Duty Sheet\"",
  "Slimefun 4> You have been given 2 \"Advanced Processing Unit\"",
  "Slimefun 4> You have given playthroughbot 2 \"Advanced Processing Unit\"",
  "Slimefun 4> You have been given 6 \"Fuel Tank\"",
  "Slimefun 4> You have given playthroughbot 6 \"Fuel Tank\"",
  "Slimefun 4> You have been given 2 \"Life Support Module\"",
  "Slimefun 4> You have given playthroughbot 2 \"Life Support Module\"",
  "Teleported playthroughbot to 208.500000, -60.000000, 2.500000",
  "Successfully Crafted: Chemical Rocket Tier 1"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 206.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 205.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 206.500000, -60.000000, 3.500000",
  "Gave GF_ASSEMBLY_TABLE.",
  "Teleported playthroughbot to 208.500000, -60.000000, 2.500000",
  "Gave GF_ROCKET_ENGINE.",
  "Gave GF_ROCKET_ENGINE.",
  "Gave GF_NOSE_CONE.",
  "Gave GF_NOSE_CONE.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_HEAVY_DUTY_SHEET.",
  "Gave GF_ADVANCED_PROCESSING_UNIT.",
  "Gave GF_ADVANCED_PROCESSING_UNIT.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_FUEL_TANK.",
  "Gave GF_LIFE_SUPPORT_MODULE.",
  "Gave GF_LIFE_SUPPORT_MODULE.",
  "Teleported playthroughbot to 208.500000, -60.000000, 2.500000"
]
~~~~

</details>

### DynaTech — End Growth Chamber MK2

<details><summary>idDiff</summary>

~~~~text
Paper:
{
  "DYNATECH_GROWTH_CHAMBER_MK2_END": "DYNATECH_END_GROWTH_CHAMBER_MARK_2"
}

Fabric:
{
  "DYNATECH_GROWTH_CHAMBER_MK2_END": "DYNATECH_GROWTH_CHAMBER_MK2_END"
}
~~~~

</details>

<details><summary>chamber</summary>

~~~~text
Paper:
Title: End Growth Chamber MK2 (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [8] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] black_stained_glass_pane /   / 1
  [14] cyan_stained_glass_pane /   / 1
  [15] cyan_stained_glass_pane /   / 1
  [16] cyan_stained_glass_pane /   / 1
  [17] cyan_stained_glass_pane /   / 1
  [18] orange_stained_glass_pane /   / 1
  [19] orange_stained_glass_pane /   / 1
  [20] orange_stained_glass_pane /   / 1
  [21] orange_stained_glass_pane /   / 1
  [22] orange_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] orange_stained_glass_pane /   / 1
  [53] orange_stained_glass_pane /   / 1

Fabric:
Title: End Growth Chamber MK2 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fEnd Growth Chamber MK2 / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
~~~~

</details>

<details><summary>loaded</summary>

~~~~text
Paper:
Title: End Growth Chamber MK2 (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [8] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] chorus_flower /   / 1 / :::::::::::::::::::: - 0.0% /  / 3s
  [14] cyan_stained_glass_pane /   / 1
  [15] cyan_stained_glass_pane /   / 1
  [16] cyan_stained_glass_pane /   / 1
  [17] cyan_stained_glass_pane /   / 1
  [18] orange_stained_glass_pane /   / 1
  [19] orange_stained_glass_pane /   / 1
  [20] orange_stained_glass_pane /   / 1
  [21] orange_stained_glass_pane /   / 1
  [22] orange_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] orange_stained_glass_pane /   / 1
  [53] orange_stained_glass_pane /   / 1

Fabric:
Title: End Growth Chamber MK2 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fEnd Growth Chamber MK2 / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(1024 / 1024 J) / 1
~~~~

</details>

<details><summary>finished</summary>

~~~~text
Paper:
Title: End Growth Chamber MK2 (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [8] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] black_stained_glass_pane /   / 1
  [14] cyan_stained_glass_pane /   / 1
  [15] cyan_stained_glass_pane /   / 1
  [16] cyan_stained_glass_pane /   / 1
  [17] cyan_stained_glass_pane /   / 1
  [18] orange_stained_glass_pane /   / 1
  [19] orange_stained_glass_pane /   / 1
  [20] orange_stained_glass_pane /   / 1
  [21] orange_stained_glass_pane /   / 1
  [22] orange_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] orange_stained_glass_pane /   / 1
  [28] chorus_flower / Chorus Flower / 6
  [29] chorus_fruit / Chorus Fruit / 24
  [35] orange_stained_glass_pane /   / 1
  [36] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] orange_stained_glass_pane /   / 1
  [53] orange_stained_glass_pane /   / 1

Fabric:
Title: End Growth Chamber MK2 (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fEnd Growth Chamber MK2 / 1
  [22] clock / §8████████ §7standby / 1
  [24] chorus_flower / Chorus Flower / 6
  [25] chorus_fruit / Chorus Fruit / 24
  [45] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 87% §7(896 / 1024 J) / 1
~~~~

</details>

<details><summary>products</summary>

~~~~text
Paper:
[
  {
    "slot": 28,
    "type": "chorus_flower",
    "name": "Chorus Flower",
    "count": 6,
    "lore": []
  },
  {
    "slot": 29,
    "type": "chorus_fruit",
    "name": "Chorus Fruit",
    "count": 24,
    "lore": []
  }
]

Fabric:
[
  {
    "lore": [],
    "count": 6,
    "type": "chorus_flower",
    "slot": 24,
    "name": "Chorus Flower"
  },
  {
    "lore": [],
    "count": 24,
    "type": "chorus_fruit",
    "slot": 25,
    "name": "Chorus Fruit"
  }
]
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "CELESTIAL_PANEL": {
    "slot": 0,
    "type": "yellow_glazed_terracotta",
    "name": "Celestial Panel",
    "count": 1,
    "lore": [
      "Generates energy from the sun",
      "",
      "⇨ ⚡ 75,000 J Buffer",
      "⇨ ⚡ 1,500 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "DYNATECH_END_GROWTH_CHAMBER_MARK_2": {
    "slot": 0,
    "type": "purple_stained_glass",
    "name": "End Growth Chamber MK2",
    "count": 1,
    "lore": [
      "",
      "Automatically grows chorus flowers.",
      "",
      "3x production.",
      "Medium Machine",
      "⇨ ⚡ Speed: 3.0x",
      "⇨ ⚡ 256 J/s"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "DYNATECH_GROWTH_CHAMBER_MK2_END": {
    "lore": [
      "Automatically grows chorus flowers.",
      "3x production.",
      "",
      "Medium Machine",
      "⇨ ⚡ Speed x3",
      "⇨ ⚡ 1024 J Buffer",
      "⇨ ⚡ 128 J/s"
    ],
    "count": 1,
    "type": "purple_stained_glass",
    "slot": 0,
    "name": "End Growth Chamber MK2"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      222,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      221,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      222,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "End Growth Chamber MK2",
    "pos": [
      224,
      -60,
      0
    ],
    "carrier": "purple_stained_glass"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      222,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      221,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      222,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "End Growth Chamber MK2",
    "pos": [
      224,
      -60,
      0
    ],
    "carrier": "purple_stained_glass"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 222.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Celestial Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Celestial Panel\"",
  "Teleported playthroughbot to 221.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 222.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"End Growth Chamber MK2\"",
  "Slimefun 4> You have given playthroughbot 1 \"End Growth Chamber MK2\"",
  "Teleported playthroughbot to 224.500000, -60.000000, 2.500000",
  "Gave 1 [Chorus Flower] to playthroughbot",
  "Teleported playthroughbot to 224.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 222.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 221.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 222.500000, -60.000000, 3.500000",
  "Gave DYNATECH_GROWTH_CHAMBER_MK2_END.",
  "Teleported playthroughbot to 224.500000, -60.000000, 2.500000",
  "Gave 1 [Chorus Flower] to playthroughbot",
  "Teleported playthroughbot to 224.500000, -60.000000, 2.500000"
]
~~~~

</details>

### FluffyMachines — Auto Ancient Altar

<details><summary>altar</summary>

~~~~text
Paper:
Title: Auto Ancient Altar (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] enchanting_table / Recipe / 1 /  / Put in the Recipe you want to craft / Ancient Altar Recipes ONLY
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gunpowder / Enabled: ✘ / 1 /  / > Click to enable this Machine
  [7] enchanting_table / Craft Once / 1 /  / > Click to craft recipe once
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [31] cyan_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] orange_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Auto Ancient Altar (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAuto Ancient Altar / 1
  [6] gunpowder / Enabled: no / 1 / Click to enable this machine
  [7] enchanting_table / Craft Once / 1 / Click to craft recipe once
  [45] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
~~~~

</details>

<details><summary>disabled</summary>

~~~~text
Paper:
Title: Auto Ancient Altar (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] enchanting_table / Recipe / 1 /  / Put in the Recipe you want to craft / Ancient Altar Recipes ONLY
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gunpowder / Enabled: ✘ / 1 /  / > Click to enable this Machine
  [7] enchanting_table / Craft Once / 1 /  / > Click to craft recipe once
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] stone / Stone / 2
  [20] gold_nugget / Magical Lump - I / 2 /  / Tier: I
  [21] stone / Stone / 2
  [22] cyan_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] gold_nugget / Magical Lump - I / 2 /  / Tier: I
  [29] obsidian / Obsidian / 2
  [30] gold_nugget / Magical Lump - I / 2 /  / Tier: I
  [31] cyan_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [37] stone / Stone / 2
  [38] gold_nugget / Magical Lump - I / 2 /  / Tier: I
  [39] stone / Stone / 2
  [40] cyan_stained_glass_pane /   / 1
  [41] orange_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Auto Ancient Altar (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAuto Ancient Altar / 1
  [6] gunpowder / Enabled: no / 1 / Click to enable this machine
  [7] enchanting_table / Craft Once / 1 / Click to craft recipe once
  [19] stone / Stone / 2
  [20] gold_nugget / Magic Lump 1 / 2 /  / Tier: I
  [21] stone / Stone / 2
  [28] gold_nugget / Magic Lump 1 / 2 /  / Tier: I
  [29] obsidian / Obsidian / 2
  [30] gold_nugget / Magic Lump 1 / 2 /  / Tier: I
  [37] stone / Stone / 2
  [38] gold_nugget / Magic Lump 1 / 2 /  / Tier: I
  [39] stone / Stone / 2
  [45] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
~~~~

</details>

<details><summary>firstCraft</summary>

~~~~text
Paper:
Title: Auto Ancient Altar (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] enchanting_table / Recipe / 1 /  / Put in the Recipe you want to craft / Ancient Altar Recipes ONLY
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] redstone / Enabled: ✔ / 1 /  / > Click to disable this Machine
  [7] enchanting_table / Craft Once / 1 /  / > Click to craft recipe once
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] stone / Stone / 1
  [20] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [21] stone / Stone / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [29] obsidian / Obsidian / 1
  [30] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [31] cyan_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] firework_star / Blank Rune / 1
  [35] orange_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [37] stone / Stone / 1
  [38] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [39] stone / Stone / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] orange_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Auto Ancient Altar (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAuto Ancient Altar / 1
  [6] redstone / Enabled: yes / 1 / Click to disable this machine
  [7] enchanting_table / Craft Once / 1 / Click to craft recipe once
  [19] stone / Stone / 1
  [20] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [21] stone / Stone / 1
  [28] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [29] obsidian / Obsidian / 1
  [30] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [33] firework_star / Blank Rune / 1
  [37] stone / Stone / 1
  [38] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [39] stone / Stone / 1
  [45] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 66% §7(256 / 384 J) / 1
~~~~

</details>

<details><summary>after</summary>

~~~~text
Paper:
Title: Auto Ancient Altar (54 slots)
  [0] gray_stained_glass_pane /   / 1
  [1] gray_stained_glass_pane /   / 1
  [2] enchanting_table / Recipe / 1 /  / Put in the Recipe you want to craft / Ancient Altar Recipes ONLY
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] redstone / Enabled: ✔ / 1 /  / > Click to disable this Machine
  [7] enchanting_table / Craft Once / 1 /  / > Click to craft recipe once
  [8] gray_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [10] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] gray_stained_glass_pane /   / 1
  [16] gray_stained_glass_pane /   / 1
  [17] gray_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] stone / Stone / 1
  [20] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [21] stone / Stone / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] orange_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] cyan_stained_glass_pane /   / 1
  [28] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [29] obsidian / Obsidian / 1
  [30] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [31] cyan_stained_glass_pane /   / 1
  [32] orange_stained_glass_pane /   / 1
  [33] firework_star / Blank Rune / 1
  [35] orange_stained_glass_pane /   / 1
  [36] cyan_stained_glass_pane /   / 1
  [37] stone / Stone / 1
  [38] gold_nugget / Magical Lump - I / 1 /  / Tier: I
  [39] stone / Stone / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] orange_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] cyan_stained_glass_pane /   / 1
  [46] cyan_stained_glass_pane /   / 1
  [47] cyan_stained_glass_pane /   / 1
  [48] cyan_stained_glass_pane /   / 1
  [49] cyan_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Auto Ancient Altar (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fAuto Ancient Altar / 1
  [6] redstone / Enabled: yes / 1 / Click to disable this machine
  [7] enchanting_table / Craft Once / 1 / Click to craft recipe once
  [19] stone / Stone / 1
  [20] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [21] stone / Stone / 1
  [28] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [29] obsidian / Obsidian / 1
  [30] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [33] firework_star / Blank Rune / 1
  [37] stone / Stone / 1
  [38] gold_nugget / Magic Lump 1 / 1 /  / Tier: I
  [39] stone / Stone / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(384 / 384 J) / 1
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "CELESTIAL_PANEL": {
    "slot": 0,
    "type": "yellow_glazed_terracotta",
    "name": "Celestial Panel",
    "count": 1,
    "lore": [
      "Generates energy from the sun",
      "",
      "⇨ ⚡ 75,000 J Buffer",
      "⇨ ⚡ 1,500 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "AUTO_ANCIENT_ALTAR": {
    "slot": 0,
    "type": "enchanting_table",
    "name": "Auto Ancient Altar",
    "count": 1,
    "lore": [
      "",
      "Automatically crafts Ancient Altar recipes",
      "",
      "⇨ ⚡ 384 J Buffer",
      "⇨ ⚡ 128 J/t"
    ]
  },
  "MAGIC_LUMP_1": {
    "slot": 0,
    "type": "gold_nugget",
    "name": "Magical Lump - I",
    "count": 8,
    "lore": [
      "",
      "Tier: I"
    ]
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "AUTO_ANCIENT_ALTAR": {
    "lore": [
      "",
      "Automatically crafts Ancient Altar recipes",
      "",
      "⇨ ⚡ 384 J Capacity",
      "⇨ ⚡ 128 J/t"
    ],
    "count": 1,
    "type": "enchanting_table",
    "slot": 0,
    "name": "Auto Ancient Altar"
  },
  "MAGIC_LUMP_1": {
    "lore": [
      "",
      "Tier: I"
    ],
    "count": 8,
    "type": "gold_nugget",
    "slot": 0,
    "name": "Magic Lump 1"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      238,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      237,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      238,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "Auto Ancient Altar",
    "pos": [
      240,
      -60,
      0
    ],
    "carrier": "enchanting_table"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      238,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      237,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      238,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Auto Ancient Altar",
    "pos": [
      240,
      -60,
      0
    ],
    "carrier": "enchanting_table"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 238.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Celestial Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Celestial Panel\"",
  "Teleported playthroughbot to 237.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 238.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Auto Ancient Altar\"",
  "Slimefun 4> You have given playthroughbot 1 \"Auto Ancient Altar\"",
  "Teleported playthroughbot to 240.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 8 \"Magical Lump - I\"",
  "Slimefun 4> You have given playthroughbot 8 \"Magical Lump - I\"",
  "Gave 8 [Stone] to playthroughbot",
  "playthroughbot has made the advancement [Ice Bucket Challenge]",
  "Gave 2 [Obsidian] to playthroughbot",
  "Teleported playthroughbot to 240.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 238.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 237.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 238.500000, -60.000000, 3.500000",
  "Gave AUTO_ANCIENT_ALTAR.",
  "Teleported playthroughbot to 240.500000, -60.000000, 2.500000",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave MAGIC_LUMP_1.",
  "Gave 8 [Stone] to playthroughbot",
  "playthroughbot has made the advancement [Ice Bucket Challenge]",
  "Gave 2 [Obsidian] to playthroughbot",
  "Teleported playthroughbot to 240.500000, -60.000000, 2.500000"
]
~~~~

</details>

### SlimeTinker — Smeltery alloy & cast steel

<details><summary>smeltery</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 0 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 0 / 1000 /  /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 0% / 1 / 0 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 0% / 1 / 0 / 1000 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>fueled</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [16] bucket / Bucket / 1
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 250 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 0 / 1000 /  /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [16] bucket / Bucket / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 25% / 1 / 250 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 0% / 1 / 0 / 1000 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>melted_iron_ingot</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 232 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 18 / 1000 /  / Iron: 18 units. /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 24% / 1 / 232 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 2% / 1 / 18 / 1000 mB / Iron: 18 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>melted_coal</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 196 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 54 / 1000 /  / Iron: 18 units. / Coal: 36 units. /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 20% / 1 / 196 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 6% / 1 / 54 / 1000 mB / Iron: 18 mB / Coal: 36 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>alloyed</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 196 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 54 / 1000 /  / Iron: 18 units. / Coal: 36 units. /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 20% / 1 / 196 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 1% / 1 / 9 / 1000 mB / Steel: 9 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>poured</summary>

~~~~text
Paper:
Title: Smeltery Controller (54 slots)
  [0] light_blue_stained_glass_pane / Input / 1 /
  [1] light_blue_stained_glass_pane / Input / 1 /
  [2] light_blue_stained_glass_pane / Input / 1 /
  [3] lime_stained_glass_pane / Cast/Die / 1 /
  [4] lime_stained_glass_pane / Cast/Die / 1 /
  [5] lime_stained_glass_pane / Cast/Die / 1 /
  [6] orange_stained_glass_pane / Output / 1 /
  [7] orange_stained_glass_pane / Output / 1 /
  [8] orange_stained_glass_pane / Output / 1 /
  [9] light_blue_stained_glass_pane / Input / 1 /
  [11] light_blue_stained_glass_pane / Input / 1 /
  [12] lime_stained_glass_pane / Cast/Die / 1 /
  [13] yellow_carpet / Cast: Metal Ingot / 1 /  / A cast for metals. /  / Input : 9 Units / Output : 1 Ingot /  / Cast
  [14] lime_stained_glass_pane / Cast/Die / 1 /
  [15] orange_stained_glass_pane / Output / 1 /
  [16] iron_ingot / Steel Ingot / 1
  [17] orange_stained_glass_pane / Output / 1 /
  [18] light_blue_stained_glass_pane / Input / 1 /
  [19] light_blue_stained_glass_pane / Input / 1 /
  [20] light_blue_stained_glass_pane / Input / 1 /
  [21] lime_stained_glass_pane / Cast/Die / 1 /
  [22] lime_stained_glass_pane / Cast/Die / 1 /
  [23] lime_stained_glass_pane / Cast/Die / 1 /
  [24] orange_stained_glass_pane / Output / 1 /
  [25] orange_stained_glass_pane / Output / 1 /
  [26] orange_stained_glass_pane / Output / 1 /
  [27] gray_stained_glass_pane /   / 1
  [28] player_head / Lava Tank / 1 /  / Lava: 196 / 1000
  [29] gray_stained_glass_pane /   / 1
  [30] player_head / Metals Tank / 1 /  / Total Metal: 0 / 1000 /  /  / Metals pour out from the top first /  / Click to cycle metal order.
  [31] gray_stained_glass_pane /   / 1
  [32] player_head / Purge Metals / 1 /  / Purge unwanted metals from the tank. /  / Left Click: Remove the TOP MOST metal / Right Click: Remove ALL metals
  [33] player_head / Alloy Metals / 1 /  / Mixes up the metals in the tank to / try to create an alloy.
  [34] player_head / Pour content / 1 /  / Pours the first metal into the / cast. After cooling, outputs the / final product.
  [35] gray_stained_glass_pane /   / 1

Fabric:
Title: Tinker's Smeltery (54 slots)
  [0] black_stained_glass_pane /   / 1
  [1] black_stained_glass_pane /   / 1
  [2] black_stained_glass_pane /   / 1
  [3] black_stained_glass_pane /   / 1
  [4] cyan_stained_glass_pane / §b▸ §fTinker Smeltery / 1
  [5] black_stained_glass_pane /   / 1
  [6] black_stained_glass_pane /   / 1
  [7] black_stained_glass_pane /   / 1
  [8] black_stained_glass_pane /   / 1
  [9] black_stained_glass_pane /   / 1
  [11] light_gray_stained_glass_pane /   / 1
  [12] light_gray_stained_glass_pane /   / 1
  [13] yellow_carpet / Cast: Metal Ingot / 1 /  / A cast for metals. /  / Input : 9 Units / Output : 1 Ingot /  / Cast
  [14] light_gray_stained_glass_pane /   / 1
  [15] light_gray_stained_glass_pane /   / 1
  [16] iron_ingot / Steel Ingot / 1
  [17] black_stained_glass_pane /   / 1
  [18] black_stained_glass_pane /   / 1
  [19] light_gray_stained_glass_pane /   / 1
  [20] light_gray_stained_glass_pane /   / 1
  [21] light_gray_stained_glass_pane /   / 1
  [22] light_gray_stained_glass_pane /   / 1
  [23] light_gray_stained_glass_pane /   / 1
  [24] light_gray_stained_glass_pane /   / 1
  [25] light_gray_stained_glass_pane /   / 1
  [26] black_stained_glass_pane /   / 1
  [27] black_stained_glass_pane /   / 1
  [28] lava_bucket / Lava Tank: 20% / 1 / 196 / 1000 mB
  [29] light_gray_stained_glass_pane /   / 1
  [30] iron_ingot / Molten Metals: 0% / 1 / 0 / 1000 mB
  [31] light_gray_stained_glass_pane /   / 1
  [32] lava_bucket / Purge Tank / 1 / Left click: remove the first metal / Right click: clear all metals
  [33] blast_furnace / Mix Alloys / 1
  [34] bucket / Pour Metal / 1
  [35] black_stained_glass_pane /   / 1
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 6 \"Seared Brick Block\"",
  "Slimefun 4> You have given playthroughbot 6 \"Seared Brick Block\"",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Seared Tank\"",
  "Slimefun 4> You have given playthroughbot 1 \"Seared Tank\"",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Smeltery Controller\"",
  "Slimefun 4> You have given playthroughbot 1 \"Smeltery Controller\"",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Seared Spout\"",
  "Slimefun 4> You have given playthroughbot 1 \"Seared Spout\"",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "playthroughbot has made the advancement [Hot Stuff]",
  "Gave 1 [Lava Bucket] to playthroughbot",
  "Gave 2 [Iron Ingot] to playthroughbot",
  "Gave 4 [Coal] to playthroughbot",
  "Slimefun 4> You have been given 1 \"Cast: Metal Ingot\"",
  "Slimefun 4> You have given playthroughbot 1 \"Cast: Metal Ingot\"",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave SEARED_BRICK_BLOCK.",
  "Gave SEARED_BRICK_BLOCK.",
  "Gave SEARED_BRICK_BLOCK.",
  "Gave SEARED_BRICK_BLOCK.",
  "Gave SEARED_BRICK_BLOCK.",
  "Gave SEARED_BRICK_BLOCK.",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "Gave SEARED_TANK.",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Gave SMELTERY_CONTROLLER.",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Gave SPOUT.",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 255.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 257.500000, -60.000000, 2.500000",
  "playthroughbot has made the advancement [Hot Stuff]",
  "Gave 1 [Lava Bucket] to playthroughbot",
  "Gave 2 [Iron Ingot] to playthroughbot",
  "Gave 4 [Coal] to playthroughbot",
  "Gave CAST_INGOT.",
  "Teleported playthroughbot to 256.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Cultivation — Powered kitchen grill

<details><summary>baselineUnavailable</summary>

~~~~text
Paper:
Cultivation failed to enable on Paper 1.20.6

Fabric:
(none)
~~~~

</details>

<details><summary>recipe</summary>

~~~~text
Paper:
(none)

Fabric:
{
  "machine": "CLT_COUNTER_GRILL",
  "input": "CLT_BANANA",
  "output": "CLT_GRILLED_BANANA"
}
~~~~

</details>

<details><summary>grill</summary>

~~~~text
Paper:
(none)

Fabric:
Title: Clt Counter Grill (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [10] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] campfire / Cook / 1
  [15] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [20] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [21] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>loaded</summary>

~~~~text
Paper:
(none)

Fabric:
Title: Clt Counter Grill (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [10] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [11] player_head / Banana / 1 / I like the look and peel of this!
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] campfire / Cook / 1
  [15] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [20] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [21] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>cooked</summary>

~~~~text
Paper:
(none)

Fabric:
Title: Clt Counter Grill (27 slots)
  [0] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [1] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [10] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [12] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [13] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [14] campfire / Cook / 1
  [15] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [16] cooked_porkchop / Grilled Banana / 1 / Processed from Banana
  [17] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [18] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [19] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [20] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [21] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [22] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [23] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [24] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [25] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [26] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>retrieved</summary>

~~~~text
Paper:
(none)

Fabric:
{
  "lore": [
    "Processed from Banana"
  ],
  "count": 1,
  "type": "cooked_porkchop",
  "slot": 0,
  "name": "Grilled Banana"
}
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
(none)

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "CLT_COUNTER_GRILL": {
    "lore": [
      "Can grill certain produce items.",
      ""
    ],
    "count": 1,
    "type": "campfire",
    "slot": 0,
    "name": "Kitchen Counter: Grill"
  },
  "CLT_BANANA": {
    "lore": [
      "I like the look and peel of this!"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Banana"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
(none)

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      286,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      285,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      286,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Kitchen Counter: Grill",
    "pos": [
      288,
      -60,
      0
    ],
    "carrier": "campfire"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
(none)

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 286.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 285.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 286.500000, -60.000000, 3.500000",
  "Gave CLT_COUNTER_GRILL.",
  "Teleported playthroughbot to 288.500000, -60.000000, 2.500000",
  "Gave CLT_BANANA.",
  "Teleported playthroughbot to 288.500000, -60.000000, 2.500000"
]
~~~~

</details>

### FoxyMachines — Selectable gold refinery

<details><summary>refinery</summary>

~~~~text
Paper:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold Ingot (4-Carat) / 1
  [1] gold_ingot / Gold Ingot (16-Carat) / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gold_ingot / Gold Ingot (6-Carat) / 1
  [10] gold_ingot / Gold Ingot (18-Carat) / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] gold_ingot / Gold Ingot (8-Carat) / 1
  [19] gold_ingot / Gold Ingot (20-Carat) / 1
  [20] cyan_stained_glass_pane /   / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] black_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] gold_ingot / Gold Ingot (10-Carat) / 1
  [28] gold_ingot / Gold Ingot (22-Carat) / 1
  [29] cyan_stained_glass_pane /   / 1
  [31] cyan_stained_glass_pane /   / 1
  [32] red_stained_glass_pane / Current Recipe: NONE / 1 /  / > Choose on the left to change it
  [33] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gold_ingot / Gold Ingot (12-Carat) / 1
  [37] gold_ingot / Gold Ingot (24-Carat) / 1
  [38] cyan_stained_glass_pane /   / 1
  [39] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] gold_ingot / Gold Ingot (14-Carat) / 1
  [46] red_stained_glass_pane / NONE / 1
  [47] gray_stained_glass_pane /   / 1
  [48] gray_stained_glass_pane /   / 1
  [49] gray_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold 4k / 1
  [1] gold_ingot / Gold 16k / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gold_ingot / Gold 6k / 1
  [10] gold_ingot / Gold 18k / 1
  [11] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [12] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [13] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [16] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [17] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [18] gold_ingot / Gold 8k / 1
  [19] gold_ingot / Gold 20k / 1
  [20] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [22] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [23] clock / §8████████ §7standby / 1
  [24] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [26] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [27] gold_ingot / Gold 10k / 1
  [28] gold_ingot / Gold 22k / 1
  [29] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [31] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [32] red_stained_glass_pane / Current Recipe: None / 1
  [33] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [35] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [36] gold_ingot / Gold 12k / 1
  [37] gold_ingot / Gold 24k / 1
  [38] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [39] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [40] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [41] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [42] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [43] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [44] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [45] gold_ingot / Gold 14k / 1
  [46] red_stained_glass_pane / None / 1
  [47] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [48] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [49] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [50] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [51] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [52] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [53] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>noSelection</summary>

~~~~text
Paper:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold Ingot (4-Carat) / 1
  [1] gold_ingot / Gold Ingot (16-Carat) / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gold_ingot / Gold Ingot (6-Carat) / 1
  [10] gold_ingot / Gold Ingot (18-Carat) / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] gold_ingot / Gold Ingot (8-Carat) / 1
  [19] gold_ingot / Gold Ingot (20-Carat) / 1
  [20] cyan_stained_glass_pane /   / 1
  [21] glowstone_dust / Gold Dust / 2
  [22] cyan_stained_glass_pane /   / 1
  [23] black_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [26] orange_stained_glass_pane /   / 1
  [27] gold_ingot / Gold Ingot (10-Carat) / 1
  [28] gold_ingot / Gold Ingot (22-Carat) / 1
  [29] cyan_stained_glass_pane /   / 1
  [30] glowstone_dust / Gold Dust / 3
  [31] cyan_stained_glass_pane /   / 1
  [32] red_stained_glass_pane / Current Recipe: NONE / 1 /  / > Choose on the left to change it
  [33] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gold_ingot / Gold Ingot (12-Carat) / 1
  [37] gold_ingot / Gold Ingot (24-Carat) / 1
  [38] cyan_stained_glass_pane /   / 1
  [39] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] gold_ingot / Gold Ingot (14-Carat) / 1
  [46] red_stained_glass_pane / NONE / 1
  [47] gray_stained_glass_pane /   / 1
  [48] gray_stained_glass_pane /   / 1
  [49] gray_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold 4k / 1
  [1] gold_ingot / Gold 16k / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gold_ingot / Gold 6k / 1
  [10] gold_ingot / Gold 18k / 1
  [11] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [12] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [13] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [16] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [17] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [18] gold_ingot / Gold 8k / 1
  [19] gold_ingot / Gold 20k / 1
  [20] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [21] glowstone_dust / Gold Dust / 2
  [22] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [23] clock / §8████████ §7standby / 1
  [24] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [26] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [27] gold_ingot / Gold 10k / 1
  [28] gold_ingot / Gold 22k / 1
  [29] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [30] glowstone_dust / Gold Dust / 3
  [31] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [32] red_stained_glass_pane / Current Recipe: None / 1
  [33] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [35] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [36] gold_ingot / Gold 12k / 1
  [37] gold_ingot / Gold 24k / 1
  [38] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [39] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [40] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [41] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [42] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [43] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [44] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [45] gold_ingot / Gold 14k / 1
  [46] red_stained_glass_pane / None / 1
  [47] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [48] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [49] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [50] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [51] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [52] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [53] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>refined</summary>

~~~~text
Paper:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold Ingot (4-Carat) / 1
  [1] gold_ingot / Gold Ingot (16-Carat) / 1
  [2] gray_stained_glass_pane /   / 1
  [3] gray_stained_glass_pane /   / 1
  [4] gray_stained_glass_pane /   / 1
  [5] gray_stained_glass_pane /   / 1
  [6] gray_stained_glass_pane /   / 1
  [7] gray_stained_glass_pane /   / 1
  [8] gray_stained_glass_pane /   / 1
  [9] gold_ingot / Gold Ingot (6-Carat) / 1
  [10] gold_ingot / Gold Ingot (18-Carat) / 1
  [11] cyan_stained_glass_pane /   / 1
  [12] cyan_stained_glass_pane /   / 1
  [13] cyan_stained_glass_pane /   / 1
  [14] gray_stained_glass_pane /   / 1
  [15] orange_stained_glass_pane /   / 1
  [16] orange_stained_glass_pane /   / 1
  [17] orange_stained_glass_pane /   / 1
  [18] gold_ingot / Gold Ingot (8-Carat) / 1
  [19] gold_ingot / Gold Ingot (20-Carat) / 1
  [20] cyan_stained_glass_pane /   / 1
  [22] cyan_stained_glass_pane /   / 1
  [23] black_stained_glass_pane /   / 1
  [24] orange_stained_glass_pane /   / 1
  [25] gold_ingot / Gold Ingot (8-Carat) / 1
  [26] orange_stained_glass_pane /   / 1
  [27] gold_ingot / Gold Ingot (10-Carat) / 1
  [28] gold_ingot / Gold Ingot (22-Carat) / 1
  [29] cyan_stained_glass_pane /   / 1
  [31] cyan_stained_glass_pane /   / 1
  [32] gold_ingot / Current Recipe: Gold Ingot (8 Carat) / 1 /  / > Choose on the left to change it
  [33] orange_stained_glass_pane /   / 1
  [35] orange_stained_glass_pane /   / 1
  [36] gold_ingot / Gold Ingot (12-Carat) / 1
  [37] gold_ingot / Gold Ingot (24-Carat) / 1
  [38] cyan_stained_glass_pane /   / 1
  [39] cyan_stained_glass_pane /   / 1
  [40] cyan_stained_glass_pane /   / 1
  [41] gray_stained_glass_pane /   / 1
  [42] orange_stained_glass_pane /   / 1
  [43] orange_stained_glass_pane /   / 1
  [44] orange_stained_glass_pane /   / 1
  [45] gold_ingot / Gold Ingot (14-Carat) / 1
  [46] red_stained_glass_pane / NONE / 1
  [47] gray_stained_glass_pane /   / 1
  [48] gray_stained_glass_pane /   / 1
  [49] gray_stained_glass_pane /   / 1
  [50] gray_stained_glass_pane /   / 1
  [51] gray_stained_glass_pane /   / 1
  [52] gray_stained_glass_pane /   / 1
  [53] gray_stained_glass_pane /   / 1

Fabric:
Title: Electric Gold Refinery (54 slots)
  [0] gold_ingot / Gold 4k / 1
  [1] gold_ingot / Gold 16k / 1
  [2] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [3] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [4] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [5] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [6] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [7] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [8] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [9] gold_ingot / Gold 6k / 1
  [10] gold_ingot / Gold 18k / 1
  [11] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [12] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [13] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [14] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [15] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [16] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [17] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [18] gold_ingot / Gold 8k / 1
  [19] gold_ingot / Gold 20k / 1
  [20] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [22] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [23] clock / §8████████ §7standby / 1
  [24] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [25] gold_ingot / Gold 8k / 1
  [26] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [27] gold_ingot / Gold 10k / 1
  [28] gold_ingot / Gold 22k / 1
  [29] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [30] glowstone_dust / Gold Dust / 2
  [31] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [32] gold_ingot / Current Recipe: Gold 8k / 1
  [33] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [35] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [36] gold_ingot / Gold 12k / 1
  [37] gold_ingot / Gold 24k / 1
  [38] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [39] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [40] cyan_stained_glass_pane / Cyan Stained Glass Pane / 1
  [41] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [42] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [43] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [44] orange_stained_glass_pane / Orange Stained Glass Pane / 1
  [45] gold_ingot / Gold 14k / 1
  [46] red_stained_glass_pane / None / 1
  [47] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [48] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [49] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [50] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [51] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [52] gray_stained_glass_pane / Gray Stained Glass Pane / 1
  [53] gray_stained_glass_pane / Gray Stained Glass Pane / 1
~~~~

</details>

<details><summary>products</summary>

~~~~text
Paper:
[
  {
    "slot": 25,
    "type": "gold_ingot",
    "name": "Gold Ingot (8-Carat)",
    "count": 1,
    "lore": []
  }
]

Fabric:
[
  {
    "lore": [],
    "count": 1,
    "type": "gold_ingot",
    "slot": 25,
    "name": "Gold 8k"
  }
]
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "CELESTIAL_PANEL": {
    "slot": 0,
    "type": "yellow_glazed_terracotta",
    "name": "Celestial Panel",
    "count": 1,
    "lore": [
      "Generates energy from the sun",
      "",
      "⇨ ⚡ 75,000 J Buffer",
      "⇨ ⚡ 1,500 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "ELECTRIC_GOLD_REFINERY": {
    "slot": 0,
    "type": "gold_block",
    "name": "Electric Gold Refinery",
    "count": 1,
    "lore": [
      "",
      "Refines gold dust to gold ingots.",
      "",
      "End-Game Machine",
      "⇨ ⚡ 36 J/s"
    ]
  },
  "GOLD_DUST": {
    "slot": 0,
    "type": "glowstone_dust",
    "name": "Gold Dust",
    "count": 5,
    "lore": []
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "ELECTRIC_GOLD_REFINERY": {
    "lore": [
      "",
      "Refines gold dust to gold ingots.",
      "",
      "â‡¨ End-Game Machine",
      "â‡¨ âš¡ 36 J/s"
    ],
    "count": 1,
    "type": "gold_block",
    "slot": 0,
    "name": "Electric Gold Refinery"
  },
  "GOLD_DUST": {
    "lore": [],
    "count": 5,
    "type": "glowstone_dust",
    "slot": 0,
    "name": "Gold Dust"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      302,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      301,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      302,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "Electric Gold Refinery",
    "pos": [
      304,
      -60,
      0
    ],
    "carrier": "gold_block"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      302,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      301,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      302,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Electric Gold Refinery",
    "pos": [
      304,
      -60,
      0
    ],
    "carrier": "gold_block"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 302.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Celestial Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Celestial Panel\"",
  "Teleported playthroughbot to 301.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 302.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Electric Gold Refinery\"",
  "Slimefun 4> You have given playthroughbot 1 \"Electric Gold Refinery\"",
  "Teleported playthroughbot to 304.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 5 \"Gold Dust\"",
  "Slimefun 4> You have given playthroughbot 5 \"Gold Dust\"",
  "Teleported playthroughbot to 304.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 302.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 301.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 302.500000, -60.000000, 3.500000",
  "Gave ELECTRIC_GOLD_REFINERY.",
  "Teleported playthroughbot to 304.500000, -60.000000, 2.500000",
  "Gave GOLD_DUST.",
  "Gave GOLD_DUST.",
  "Gave GOLD_DUST.",
  "Gave GOLD_DUST.",
  "Gave GOLD_DUST.",
  "Teleported playthroughbot to 304.500000, -60.000000, 2.500000"
]
~~~~

</details>

### Supreme — Tier III batch forge

<details><summary>forge</summary>

~~~~text
Paper:
Title: Forge Ingot III (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [1] cyan_stained_glass_pane /   / 1
  [2] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] cyan_stained_glass_pane /   / 1
  [20] cyan_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] gray_stained_glass_pane /   / 1
  [29] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] black_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [45] gray_stained_glass_pane /   / 1
  [46] gray_stained_glass_pane /   / 1
  [47] gray_stained_glass_pane /   / 1

Fabric:
Title: Forge Ingot III (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fForge Ingot III / 1
  [22] clock / §8████████ §7standby / 1
  [45] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 100% §7(15000 / 15000 J) / 1
~~~~

</details>

<details><summary>partialBatch</summary>

~~~~text
Paper:
Title: Forge Ingot III (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [1] cyan_stained_glass_pane /   / 1
  [2] cyan_stained_glass_pane /   / 1
  [9] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] cyan_stained_glass_pane /   / 1
  [20] cyan_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] gray_stained_glass_pane /   / 1
  [29] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] iron_ingot / Load more material to start / 32 /  / Attempts: 14 / 30 / Progress: 31 / 32 /
  [38] gray_stained_glass_pane /   / 1
  [45] gray_stained_glass_pane /   / 1
  [46] gray_stained_glass_pane /   / 1
  [47] gray_stained_glass_pane /   / 1

Fabric:
Title: Forge Ingot III (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fForge Ingot III / 1
  [19] gunpowder / Lead Dust / 25
  [22] clock / §8████████ §7standby / 1
  [24] iron_ingot / Lead Ingot / 6
  [45] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
~~~~

</details>

<details><summary>completedBatch</summary>

~~~~text
Paper:
Title: Forge Ingot III (54 slots)
  [0] cyan_stained_glass_pane /   / 1
  [1] cyan_stained_glass_pane /   / 1
  [2] cyan_stained_glass_pane /   / 1
  [3] iron_ingot / Lead Ingot / 32
  [9] cyan_stained_glass_pane /   / 1
  [11] cyan_stained_glass_pane /   / 1
  [18] cyan_stained_glass_pane /   / 1
  [19] cyan_stained_glass_pane /   / 1
  [20] cyan_stained_glass_pane /   / 1
  [27] gray_stained_glass_pane /   / 1
  [28] gray_stained_glass_pane /   / 1
  [29] gray_stained_glass_pane /   / 1
  [36] gray_stained_glass_pane /   / 1
  [37] black_stained_glass_pane /   / 1
  [38] gray_stained_glass_pane /   / 1
  [45] gray_stained_glass_pane /   / 1
  [46] gray_stained_glass_pane /   / 1
  [47] gray_stained_glass_pane /   / 1

Fabric:
Title: Forge Ingot III (54 slots)
  [0] orange_stained_glass_pane / §6● IDLE / 1
  [4] cyan_stained_glass_pane / §b▸ §fForge Ingot III / 1
  [19] gunpowder / Lead Dust / 11
  [22] clock / §8████████ §7standby / 1
  [24] iron_ingot / Lead Ingot / 20
  [45] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [46] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [47] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [48] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [49] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [50] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [51] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [52] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
  [53] lime_stained_glass_pane / §e⚡ 98% §7(14700 / 15000 J) / 1
~~~~

</details>

<details><summary>retrieved</summary>

~~~~text
Paper:
{
  "slot": 0,
  "type": "iron_ingot",
  "name": "Lead Ingot",
  "count": 32,
  "lore": []
}

Fabric:
{
  "lore": [],
  "count": 20,
  "type": "iron_ingot",
  "slot": 0,
  "name": "Lead Ingot"
}
~~~~

</details>

<details><summary>provisioned</summary>

~~~~text
Paper:
{
  "ENERGY_REGULATOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energy Regulator",
    "count": 1,
    "lore": [
      "",
      "Core Component of an Energy Network"
    ]
  },
  "CELESTIAL_PANEL": {
    "slot": 0,
    "type": "yellow_glazed_terracotta",
    "name": "Celestial Panel",
    "count": 1,
    "lore": [
      "Generates energy from the sun",
      "",
      "⇨ ⚡ 75,000 J Buffer",
      "⇨ ⚡ 1,500 J/s"
    ]
  },
  "ENERGIZED_CAPACITOR": {
    "slot": 0,
    "type": "player_head",
    "name": "Energized Energy Capacitor",
    "count": 1,
    "lore": [
      "Range: 6 blocks",
      "",
      "End-Game Capacitor",
      "⇨ ⚡ 524288 J Capacity"
    ]
  },
  "SUPREME_FORGE_INGOT_III": {
    "slot": 0,
    "type": "blast_furnace",
    "name": "Forge Ingot III",
    "count": 1,
    "lore": [
      "",
      "This machine allows you to",
      "forge ingot resources.",
      "",
      "End-Game Machine",
      "⇨ ⚡ Speed: 15.0x",
      "⇨ ⚡ 15000 J Buffer",
      "⇨ ⚡ 300 J/s",
      "",
      "Supreme Machine"
    ]
  },
  "LEAD_DUST": {
    "slot": 0,
    "type": "gunpowder",
    "name": "Lead Dust",
    "count": 32,
    "lore": []
  }
}

Fabric:
{
  "ENERGY_REGULATOR": {
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head",
    "slot": 0,
    "name": "Energy Regulator"
  },
  "CELESTIAL_PANEL": {
    "lore": [],
    "count": 1,
    "type": "yellow_glazed_terracotta",
    "slot": 0,
    "name": "Celestial Panel"
  },
  "ENERGIZED_CAPACITOR": {
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.END_GAME, MachineType.CAPACITOR",
      "⇨ ⚡ 524288 J Capacity"
    ],
    "count": 1,
    "type": "note_block",
    "slot": 0,
    "name": "Energized Capacitor"
  },
  "SUPREME_FORGE_INGOT_III": {
    "lore": [],
    "count": 1,
    "type": "blast_furnace",
    "slot": 0,
    "name": "Forge Ingot III"
  },
  "LEAD_DUST": {
    "lore": [],
    "count": 32,
    "type": "gunpowder",
    "slot": 0,
    "name": "Lead Dust"
  }
}
~~~~

</details>

<details><summary>placed</summary>

~~~~text
Paper:
[
  {
    "item": "Energy Regulator",
    "pos": [
      318,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      317,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Energy Capacitor",
    "pos": [
      318,
      -60,
      1
    ],
    "carrier": "player_head"
  },
  {
    "item": "Forge Ingot III",
    "pos": [
      320,
      -60,
      0
    ],
    "carrier": "blast_furnace"
  }
]

Fabric:
[
  {
    "item": "Energy Regulator",
    "pos": [
      318,
      -60,
      0
    ],
    "carrier": "player_head"
  },
  {
    "item": "Celestial Panel",
    "pos": [
      317,
      -60,
      0
    ],
    "carrier": "yellow_glazed_terracotta"
  },
  {
    "item": "Energized Capacitor",
    "pos": [
      318,
      -60,
      1
    ],
    "carrier": "note_block"
  },
  {
    "item": "Forge Ingot III",
    "pos": [
      320,
      -60,
      0
    ],
    "carrier": "blast_furnace"
  }
]
~~~~

</details>

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Slimefun 4> You have been given 1 \"Energy Regulator\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energy Regulator\"",
  "Teleported playthroughbot to 318.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Celestial Panel\"",
  "Slimefun 4> You have given playthroughbot 1 \"Celestial Panel\"",
  "Teleported playthroughbot to 317.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 1 \"Energized Energy Capacitor\"",
  "Slimefun 4> You have given playthroughbot 1 \"Energized Energy Capacitor\"",
  "Teleported playthroughbot to 318.500000, -60.000000, 3.500000",
  "Slimefun 4> You have been given 1 \"Forge Ingot III\"",
  "Slimefun 4> You have given playthroughbot 1 \"Forge Ingot III\"",
  "Teleported playthroughbot to 320.500000, -60.000000, 2.500000",
  "Slimefun 4> You have been given 32 \"Lead Dust\"",
  "Slimefun 4> You have given playthroughbot 32 \"Lead Dust\"",
  "Teleported playthroughbot to 320.500000, -60.000000, 2.500000"
]

Fabric:
[
  "Gave ENERGY_REGULATOR.",
  "Teleported playthroughbot to 318.500000, -60.000000, 2.500000",
  "Gave CELESTIAL_PANEL.",
  "Teleported playthroughbot to 317.500000, -60.000000, 2.500000",
  "Gave ENERGIZED_CAPACITOR.",
  "Teleported playthroughbot to 318.500000, -60.000000, 3.500000",
  "Gave SUPREME_FORGE_INGOT_III.",
  "Teleported playthroughbot to 320.500000, -60.000000, 2.500000",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Gave LEAD_DUST.",
  "Teleported playthroughbot to 320.500000, -60.000000, 2.500000"
]
~~~~

</details>
