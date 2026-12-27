# Slimefun Fabric — Addon Pack Format

A **Slimefun addon pack** is a single JSON file named
`src/main/resources/slimefun/addons/<id>.json` (bundled packs) or
`config/slimefun-addons/<id>.json` (server-side packs). All sections are
optional; the file is merged into the core tables at startup.

Servers toggle packs in `config/slimefun/addons.json` or via
`/sf addon <id> on|off`. Disabled packs stay registered — admins can still
`/sf give` their items — but items hide from the survival guide and cannot be
used or placed.

## Top-level fields

```json
{
  "id": "dyedbackpacks",            // required — the toggle id
  "name": "DyedBackpacks",          // display name
  "description": "...",             // shown in /sf addons

  "items": { ... },                 // item definitions
  "groups": { ... },                // guide categories
  "recipes": [ ... ],               // crafting/machine recipes
  "researches": [ ... ],            // XP-gated unlocks
  "electric": { ... },              // energy-net machines/generators
  "backpacks": { ... },             // right-click openable backpacks
  "talismans": { ... },             // carried-effect talismans
  "machines": { ... },              // multiblock structures
  "machine_defaults": { ... }       // machine preset configs
}
```

## items

```json
"ITEM_ID": {
  "base": "PLAYER_HEAD",            // vanilla item id, UPPER_SNAKE
  "texture": "<head hash>",         // optional; PLAYER_HEAD skin hash
  "name": {"text": "Name", "color": 16755200},
  "name_en": {"text": "Name", "color": 16755200},
  "lore_en": [
    {"text": "line", "color": 11184810, "italic": true},
    {"parts": [{"text": "Size: ", "color": 11184810},
               {"text": "27", "color": 16777045}]},
    {"text": ""}
  ],
  "class": "SlimefunBackpack",      // optional — see class list below
  "enchants": {"protection": 4},    // optional
  "effects": [{"id": "night_vision", "duration": 400, "level": 1}],
  "armorEffects": [...]             // worn-armor effects
}
```

Common colors (decimal RGB): gold 16755200, yellow 16777045, gray 11184810,
dark gray 5592405, aqua 5636090, green 5635925, red 16733525, dark red
11141120, light purple 16733695, white 16777215, blue 5592575, dark aqua 43690.

Reusable `class` values (behavior comes free): `SlimefunBackpack` (pair with a
`backpacks` size), `SlimefunItem` (plain), `UnplaceableBlock` (material/block
that must never place), `SlimefunArmorPiece`, `HiddenItem` (not in guide).

## groups

```json
"my_group": {
  "key": "my_group",
  "name": {"text": "My Addon", "color": 11184810},
  "icon": {"sf": "ITEM_ID"}         // or {"item": "OAK_SAPLING"}
}
```

## recipes

```json
{"type": "ENHANCED_CRAFTING_TABLE", "group": "my_group",
 "out": "ITEM_ID", "outCount": 1,
 "grid": [null, {"item": "OAK_LOG", "count": 1}, {"sf": "CORE_SF_ID"}, ...]}
// exactly 9 entries, row-major; null = empty slot
```

Valid types: ANCIENT_ALTAR, ARMOR_FORGE, BARTER_DROP, BUCKETING, COMPRESSOR,
ENHANCED_CRAFTING_TABLE, FREEZER, GEO_MINER, GOLD_PAN, GRIND_STONE,
HEATED_PRESSURE_CHAMBER, INTERACT, JUICER, MAGIC_WORKBENCH, MOB_DROP,
NUCLEAR_REACTOR, OIL_PUMP, ORE_CRUSHER, ORE_WASHER, PICKAXE_OF_CONTAINMENT,
PRESSURE_CHAMBER, REFINERY, SMELTERY.

Cultivation's `BUCKETING` recipes use `bucketSources` (an array of vanilla
block IDs) and `chance` to award a bonus drop after a successful vanilla
bucket fill. Their grid is informational only.

Relics of Cthonia uses `RELIC_MINING` and `RELIC_MOB_DROP` as guide-only
types. The addon's Nether drop listeners determine the actual sources and odds.

## researches

```json
{"key": "addon_topic", "id": 3001, "name": "Display Name",
 "cost": 12, "items": ["ITEM_ID", "..."]}
```

Research `id` must be unique across the whole pack registry (each addon pack
is assigned an id range).

## electric

```json
"machineConfig": {
  "MY_MACHINE": {"capacity": 128, "energy": 10, "speed": 1,
                 "class": "ElectricFurnace"}
},
"generators": {
  "MY_SOLAR": {"day": 8, "night": 0, "capacity": 0, "kind": "solar"},
  "MY_GEN": {"production": 8, "capacity": 64, "kind": "CoalGenerator"}
}
```

Available machine `class` values come from the core `electric.json` registry —
reuse an existing class (e.g. `ElectricFurnace`, `ChargingBench`,
`ElectricGoldPan`, `Freezer`, `FoodFabricator`, `CropGrowthAccelerator`,
`AutoCrafter`, `AutoEnchanter`, `AutoDisenchanter`, `AutoAnvil`) when the
semantics match, so the machine actually works.

## backpacks / talismans / machines / machine_defaults

```json
"backpacks": {"MY_BACKPACK": 27},
"talismans": {"MY_TALISMAN": {"consume": true, "cancelEvent": false,
              "suffix": "my", "chance": 25, "effects": []}},
"machines": {"MyMultiblock": {"grid": [9 vanilla block ids / nulls],
             "trigger": "SELF"}},
"machine_defaults": {"MY_MACHINE": {"key": "value"}}
```

## Converting a real addon

1. Read the addon's source (usually `src/main/java/.../*Setup.java` or the
   `SlimefunItemStack` declarations) for real item ids, names, lore and
   recipes.
2. Map addon recipe types to the closest core type (e.g. a custom crafter →
   MAGIC_WORKBENCH or ENHANCED_CRAFTING_TABLE; a food processor →
   FOOD_FABRICATOR; smelting → SMELTERY).
3. Items with bespoke mechanics that have no equivalent class still register
   fine as plain items — list them with accurate names/lore and wire their
   recipes; note unimplemented mechanics in the pack `description`.
4. Keep the pack self-contained: recipes may reference core ids (any
   `sf`-ingredient works) and the pack's own items.
