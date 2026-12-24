# Slimefun client playthrough report

- Run: 2026-12-24T22:56:58.366Z
- Fabric commit: cb9476e135e99fde47de4d9d189269aea84c1011
- Paper baseline: Paper 1.20.6-151, Slimefun4 Dev/1160, FluffyMachines Dev/10, Networks Dev/4, SlimeTinker Dev/7, Supreme Dev/5
- Flat worlds, survival players, administrative item/research provisioning; all placements, container clicks and breaks use TCP clients.
- A diff is an observation, not a parity verdict. By design, GUI chrome and item presentation count as differences. “Error” means the scenario could not complete; treat it as inconclusive unless the underlying outcome is clear from the evidence.


| Scenario | Paper | Fabric | Comparison |
| --- | --- | --- | --- |
| Onboarding & Guide | observed | observed | Diff |
| Enhanced Crafting Table — Gold Pan | observed | observed | Diff |
| Grind Stone — Bone Meal | observed | observed | Diff |
| Ore Crusher — Cobblestone | observed | observed | Diff |
| Electric network — Furnace and break drops | observed | not observed | Diff |
| Cargo — Chest-to-chest transfer | observed | observed | Diff |
| Networks — Storage Grid | observed | observed | Diff |
| Endgame core — Carbon Press III | observed | not observed | Diff |
| FluffyMachines — Barrel round trip | observed | observed | Diff |
| SlimeTinker — Tinker’s Table | observed | observed | Diff |
| Supreme — Basic Ignis Generator | observed | observed | Diff |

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
    "slot": 0,
    "name": "Slimefun Guide",
    "lore": [
      "Right-click to open",
      "Every machine, item and addon"
    ],
    "count": 1,
    "type": "book"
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
      "slot": 0,
      "name": "Slimefun Guide",
      "lore": [
        "Right-click to open",
        "Every machine, item and addon"
      ],
      "count": 2,
      "type": "book"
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
  [25] black_stained_glass / Networks / 1 /  / ⇨ Click to open
  [26] player_head / SlimeTinker / 1 /  / ⇨ Click to open
  [27] smoker / Fluffy Machines / 1 /  / ⇨ Click to open
  [28] player_head / Supreme 2.0 / 1 /  / ⇨ Click to open
  [29] barrier / LOCKED - Energy and Electricity / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [30] barrier / LOCKED - GPS-based Machines / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [31] barrier / LOCKED - Programmable Androids / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
  [32] barrier / LOCKED - Cargo Management / 1 /  / To unlock this category you will / need to unlock all items from the / following categories /  / Basic Machines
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
Title: SLIMEFUN  /  FIELD GUIDE (54 slots)
  [4] cyan_stained_glass_pane / §b▸ §fSLIMEFUN GUIDE / 1
  [10] diamond_chestplate / ARMOR & EQUIPMENT / 1 / 130 wearable items / Browse every addon armor set / Click to browse
  [11] nether_star / SLIMEFUN CORE / 1 / 20 sections / Machines, resources and utilities / Click to browse
  [12] player_head / EXOTICGARDEN / 1 / 5 sections / Exotic Garden: berries, plants, fruit trees, juices, food and magical resource plants. / Click to browse
  [13] player_head / PRIVATESTORAGE / 1 / 1 section / Expandable chests and private safes (12 public chests, 12 private safes). / Click to browse
  [14] player_head / HOTBARPETS / 1 / 1 section / Pets live in inventory slots and provide configured food-fed use, production, and protection abilities. / Click to browse
  [15] smooth_stone / SIMPLEMATERIALGENERATORS / 1 / 1 section / Simple generators that passively produce cobblestone, stone, gravel, sand, glass, netherrack and soul sand into a chest directly above. / Click to browse
  [16] tnt / SLIMEFUNWARFARE / 1 / 7 sections / Guns, explosives, power suits and exotic materials. / Click to browse
  [19] dragon_head / FOXYMACHINES / 1 / 6 sections / Machines, tools, and weapons. / Click to browse
  [20] diamond_axe / EXTRATOOLS / 1 / 1 section / Useful tools and machines: Hammer, Gold Transmuter, Electric Composters, Cobblestone Generator, Vaporizer, Concrete Factory and Pulverizer. / Click to browse
  [21] player_head / SLIMEFUNORECHUNKS / 1 / 1 section / Adds ore chunks for every Slimefun metal, mined by the GEO Miner and crushed or smelted into dusts/ingots. / Click to browse
  [22] player_head / SOULJARS / 1 / 1 section / Capture mob souls in jars and craft typed broken spawners at the Ancient Altar. / Click to browse
  [23] chicken_spawn_egg / MOBCAPTURER / 1 / 2 sections / The Mob Capturing Cannon fires Mob Caging Pellets to capture mobs into Mob Eggs, which restore captured entity NBT when used on a block. / Click to browse
  [24] white_stained_glass / NETWORKS / 1 / 4 sections / An item-storage and logistics network for Slimefun (port of Sefiraat's Networks). / Click to browse
  [25] barrel / FLUFFYMACHINES / 1 / 9 sections / Warp pads, seven barrels, crank generator, foundry, ender chest nodes and watering can. / Click to browse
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
    "slot": 10,
    "name": "ARMOR & EQUIPMENT",
    "lore": [
      "130 wearable items",
      "Browse every addon armor set",
      "Click to browse"
    ],
    "count": 1,
    "type": "diamond_chestplate"
  },
  "window": {
    "size": 54,
    "slots": [
      {
        "slot": 4,
        "name": "§b▸ §fSLIMEFUN GUIDE",
        "lore": [],
        "count": 1,
        "type": "cyan_stained_glass_pane"
      },
      {
        "slot": 10,
        "name": "Advanced Solar Helmet",
        "lore": [
          "ADVANCED_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 11,
        "name": "Super Advanced Solar Helmet",
        "lore": [
          "ADVANCEDLX_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 12,
        "name": "Aluminum Boots",
        "lore": [
          "ALUMINUM_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 13,
        "name": "Aluminum Chestplate",
        "lore": [
          "ALUMINUM_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 14,
        "name": "Aluminum Helmet",
        "lore": [
          "ALUMINUM_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 15,
        "name": "Aluminum Leggings",
        "lore": [
          "ALUMINUM_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 16,
        "name": "Aquatic Helmet",
        "lore": [
          "AQUATIC_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 42 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 19,
        "name": "Bee Boots",
        "lore": [
          "BEE_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 20,
        "name": "Bee Helmet",
        "lore": [
          "BEE_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 21,
        "name": "Bee Leggings",
        "lore": [
          "BEE_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 24 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 22,
        "name": "Cactus Boots",
        "lore": [
          "CACTUS_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 23,
        "name": "Cactus Chestplate",
        "lore": [
          "CACTUS_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 24,
        "name": "Cactus Helmet",
        "lore": [
          "CACTUS_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 25,
        "name": "Cactus Leggings",
        "lore": [
          "CACTUS_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 5 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 28,
        "name": "Carbonado Solar Helmet",
        "lore": [
          "CARBONADO_SOLAR_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 30 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 29,
        "name": "Cobalt Boots",
        "lore": [
          "COBALT_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 30,
        "name": "Cobalt Chestplate",
        "lore": [
          "COBALT_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 31,
        "name": "Cobalt Helmet",
        "lore": [
          "COBALT_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 32,
        "name": "Cobalt Leggings",
        "lore": [
          "COBALT_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 33,
        "name": "Copper Boots",
        "lore": [
          "COPPER_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 34,
        "name": "Copper Chestplate",
        "lore": [
          "COPPER_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 37,
        "name": "Copper Helmet",
        "lore": [
          "COPPER_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 38,
        "name": "Copper Leggings",
        "lore": [
          "COPPER_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 8 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 39,
        "name": "Anti Slowness Boots",
        "lore": [
          "CT_ANTI_SLOWNESS_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 40,
        "name": "Clay Alloy Boots",
        "lore": [
          "CT_CLAY_ALLOY_BOOTS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 41,
        "name": "Clay Alloy Chestplate",
        "lore": [
          "CT_CLAY_ALLOY_CHESTPLATE",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 42,
        "name": "Clay Alloy Helmet",
        "lore": [
          "CT_CLAY_ALLOY_HELMET",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 43,
        "name": "Clay Alloy Leggings",
        "lore": [
          "CT_CLAY_ALLOY_LEGGINGS",
          "LOCKED",
          "",
          "> Click to unlock",
          "",
          "Requires 60 XP levels"
        ],
        "count": 1,
        "type": "barrier"
      },
      {
        "slot": 45,
        "name": "Back to guide",
        "lore": [],
        "count": 1,
        "type": "arrow"
      },
      {
        "slot": 49,
        "name": "ARMOR  /  130 items",
        "lore": [],
        "count": 1,
        "type": "chainmail_chestplate"
      },
      {
        "slot": 53,
        "name": "Next page",
        "lore": [],
        "count": 1,
        "type": "paper"
      }
    ],
    "title": "ARMOR & EQUIPMENT"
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

### Enhanced Crafting Table — Gold Pan

<details><summary>inputMenu</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)

Fabric:
Title: Dispenser (9 slots)
~~~~

</details>

<details><summary>loaded</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [3] stone / Stone / 1
  [4] bowl / Bowl / 1
  [5] stone / Stone / 1
  [6] stone / Stone / 1
  [7] stone / Stone / 1
  [8] stone / Stone / 1

Fabric:
Title: Dispenser (9 slots)
  [3] stone / Stone / 1
  [4] bowl / Bowl / 1
  [5] stone / Stone / 1
  [6] stone / Stone / 1
  [7] stone / Stone / 1
  [8] stone / Stone / 1
~~~~

</details>

<details><summary>afterCraft</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [0] bowl / Gold Pan / 1 /  / Right Click to collect resources / from Gravel

Fabric:
Title: Dispenser (9 slots)
  [0] bowl / Gold Pan / 1 /  / Right Click to collect resources / from Gravel
~~~~

</details>

### Grind Stone — Bone Meal

<details><summary>inputMenu</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)

Fabric:
Title: Dispenser (9 slots)
~~~~

</details>

<details><summary>loaded</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [0] bone / Bone / 1

Fabric:
Title: Dispenser (9 slots)
  [0] bone / Bone / 1
~~~~

</details>

<details><summary>afterCraft</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [0] bone_meal / Bone Meal / 4

Fabric:
Title: Dispenser (9 slots)
  [0] bone_meal / Bone Meal / 4
~~~~

</details>

### Ore Crusher — Cobblestone

<details><summary>inputMenu</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)

Fabric:
Title: Dispenser (9 slots)
~~~~

</details>

<details><summary>loaded</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [0] cobblestone / Cobblestone / 8

Fabric:
Title: Dispenser (9 slots)
  [0] cobblestone / Cobblestone / 8
~~~~

</details>

<details><summary>afterCraft</summary>

~~~~text
Paper:
Title: container.dispenser (9 slots)
  [0] sand / Sand / 1

Fabric:
Title: Dispenser (9 slots)
  [0] cobblestone / Cobblestone / 7
  [1] sand / Sand / 1
~~~~

</details>

### Electric network — Furnace and break drops

<details><summary>networkBefore</summary>

~~~~text
Paper:
[
  "- 60 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"- \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_red\",\"bold\":true},{\"text\":\"60 \",\"italic\":false,\"color\":\"red\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 64 J ⚡\""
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
Title: Electric Furnace (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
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
Title: Electric Furnace (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [19] raw_iron / Raw Iron / 1
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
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
Title: Electric Furnace (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
~~~~

</details>

<details><summary>output</summary>

~~~~text
Paper:
{
  "slot": 24,
  "type": "iron_ingot",
  "name": "Iron Ingot",
  "count": 1,
  "lore": []
}

Fabric:
(none)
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
Title: Electric Furnace (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fElectric Furnace / 1
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 64 J) / 1
~~~~

</details>

<details><summary>networkAfter</summary>

~~~~text
Paper:
[
  "- 52 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"- \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_red\",\"bold\":true},{\"text\":\"52 \",\"italic\":false,\"color\":\"red\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 64 J ⚡\""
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
      "slot": 1,
      "name": "Electric Furnace",
      "lore": [
        "",
        "MachineTier.BASIC, MachineType.MACHINE",
        "⇨ ⚡ Speed: 1x",
        "⇨ ⚡ 4 J/s"
      ],
      "count": 1,
      "type": "note_block"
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
    "slot": 0,
    "name": "Energy Regulator",
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head"
  },
  "SOLAR_GENERATOR": {
    "slot": 0,
    "name": "Solar Generator",
    "lore": [
      "",
      "MachineTier.BASIC, MachineType.GENERATOR",
      "⇨ ⚡ 0 J Buffer",
      "⇨ ⚡ 4 J/s"
    ],
    "count": 1,
    "type": "note_block"
  },
  "SMALL_CAPACITOR": {
    "slot": 0,
    "name": "Small Capacitor",
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.BASIC, MachineType.CAPACITOR",
      "⇨ ⚡ 128 J Capacity"
    ],
    "count": 1,
    "type": "note_block"
  },
  "ELECTRIC_FURNACE": {
    "slot": 0,
    "name": "Electric Furnace",
    "lore": [
      "",
      "MachineTier.BASIC, MachineType.MACHINE",
      "⇨ ⚡ Speed: 1x",
      "⇨ ⚡ 4 J/s"
    ],
    "count": 1,
    "type": "note_block"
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

<details><summary>chat</summary>

~~~~text
Paper:
[
  "Gave 1 [Diamond Pickaxe] to playthroughbot",
  "Teleported playthroughbot to 68.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 68.500000, -60.000000, 0.500000",
  "playthroughbot has made the advancement [Acquire Hardware]"
]

Fabric:
[
  "Gave 1 [Diamond Pickaxe] to playthroughbot",
  "Teleported playthroughbot to 68.500000, -60.000000, 2.500000",
  "Teleported playthroughbot to 68.500000, -60.000000, 0.500000"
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
Title: Cargo Node - Input (54 slots)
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
Title: Cargo Node - Input (54 slots)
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

<details><summary>source</summary>

~~~~text
Paper:
Title: container.chest (27 slots)

Fabric:
Title: Chest (27 slots)
~~~~

</details>

<details><summary>loadedSource</summary>

~~~~text
Paper:
Title: container.chest (27 slots)

Fabric:
Title: Chest (27 slots)
  [0] cobblestone / Cobblestone / 7
~~~~

</details>

<details><summary>destination</summary>

~~~~text
Paper:
Title: container.chest (27 slots)
  [0] cobblestone / Cobblestone / 7

Fabric:
Title: Chest (27 slots)
  [0] cobblestone / Cobblestone / 7
~~~~

</details>

<details><summary>sourceAfter</summary>

~~~~text
Paper:
Title: container.chest (27 slots)

Fabric:
Title: Chest (27 slots)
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
    "slot": 0,
    "name": "Cargo Manager",
    "lore": [
      "",
      "Core Component of an Item Transport Network"
    ],
    "count": 1,
    "type": "player_head"
  },
  "CARGO_NODE_INPUT": {
    "slot": 0,
    "name": "Cargo Node Input",
    "lore": [
      "",
      "Cargo Input Pipe"
    ],
    "count": 1,
    "type": "player_head"
  },
  "CARGO_NODE_OUTPUT": {
    "slot": 0,
    "name": "Cargo Node Output",
    "lore": [
      "",
      "Cargo Output Pipe"
    ],
    "count": 1,
    "type": "player_head"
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

<details><summary>controller</summary>

~~~~text
Paper:
(none)

Fabric:
(none)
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
  "- 256 J ⚡ has the following entity data: '{\"text\":\"\",\"extra\":[{\"text\":\"- \",\"obfuscated\":false,\"italic\":false,\"underlined\":false,\"strikethrough\":false,\"color\":\"dark_red\",\"bold\":true},{\"text\":\"256 \",\"italic\":false,\"color\":\"red\",\"bold\":false},{\"text\":\"J \",\"italic\":false,\"color\":\"gray\"},{\"text\":\"⚡\",\"italic\":false,\"color\":\"yellow\"}]}'",
  "No entity was found"
]

Fabric:
[
  "No entity was found",
  "Text Display has the following entity data: \"- 512 J ⚡\""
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
Title: Carbon Press 3 (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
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
Title: Carbon Press 3 (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [19] charcoal / Charcoal / 4
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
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
Title: Carbon Press 3 (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [19] charcoal / Charcoal / 4
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
~~~~

</details>

<details><summary>output</summary>

~~~~text
Paper:
{
  "slot": 24,
  "type": "coal",
  "name": "Coal",
  "count": 1,
  "lore": []
}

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
Title: Carbon Press 3 (54 slots)
  [0] red_stained_glass_pane / §c● OFFLINE / 1
  [4] cyan_stained_glass_pane / §b▸ §fCarbon Press 3 / 1
  [19] charcoal / Charcoal / 4
  [22] clock / §8████████ §7standby / 1
  [45] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [46] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [47] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [48] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [49] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [50] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [51] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [52] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
  [53] gray_stained_glass_pane / §e⚡ 0% §7(0 / 512 J) / 1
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
  "Text Display has the following entity data: \"- 512 J ⚡\""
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
    "slot": 0,
    "name": "Energy Regulator",
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head"
  },
  "SOLAR_GENERATOR_4": {
    "slot": 0,
    "name": "Solar Generator 4",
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
    "type": "note_block"
  },
  "SMALL_CAPACITOR": {
    "slot": 0,
    "name": "Small Capacitor",
    "lore": [
      "Range: 6 blocks",
      "",
      "MachineTier.BASIC, MachineType.CAPACITOR",
      "⇨ ⚡ 128 J Capacity"
    ],
    "count": 1,
    "type": "note_block"
  },
  "CARBON_PRESS_3": {
    "slot": 0,
    "name": "Carbon Press 3",
    "lore": [
      "",
      "MachineTier.END_GAME, MachineType.MACHINE",
      "⇨ ⚡ Speed: 15x",
      "⇨ ⚡ 180 J/s"
    ],
    "count": 1,
    "type": "note_block"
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
(none)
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
  "window": null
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
(none)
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
  "Teleported playthroughbot to 128.500000, -60.000000, 2.500000",
  "This barrel is empty.",
  "+8 -> Cobblestone (8/17280000)",
  "-8 Cobblestone (0/17280000)"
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
Title: Tinker's Tool Table (54 slots)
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
  [13] green_stained_glass_pane / Generation / 1 / Type: FIRE / Generating: 2,500.00 J/tick  / Stored: 5,000.00 J / Capacity: 5,000.00 J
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
Title: Basic Ignis Generator (54 slots)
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
    "slot": 0,
    "name": "Basic Ignis Generator",
    "lore": [
      "Need fire under this block to work",
      "",
      "Supreme Machine"
    ],
    "count": 1,
    "type": "orange_concrete"
  },
  "ENERGY_REGULATOR": {
    "slot": 0,
    "name": "Energy Regulator",
    "lore": [
      "",
      "Core Component of an Energy Network"
    ],
    "count": 1,
    "type": "player_head"
  }
}
~~~~

</details>
