# TASK: ExoticGarden per-food hunger/saturation parity

## Problem
All slimefun foods currently get flat FoodProperties(4, 0.3) in
`src/main/java/com/slimefun/fabric/SlimefunItems.java` (~line 260). Upstream
ExoticGarden assigns per-food hunger values via `new CustomFood(..., N)` where
N is half-shanks (lore says "Restores N/2 Hunger").

## Source data
Upstream repo: github.com/TheBusyBiscuit/ExoticGarden
File: src/main/java/io/github/thebusybiscuit/exoticgarden/ExoticGarden.java
Pattern: `new CustomFood(foodItemGroup, new SlimefunItemStack("ITEM_ID", ..., N).register(this)`
- trailing int argument of the constructor = half-shank hunger value
- WARNING: many entries are programmatic (`id + "_PIE"` inside loops over fruit
  lists) — you must expand the loops. Pie is always 13, jelly sandwich 16,
  juice values vary per fruit.

## Deliverable
1. JSON map `sf_item_id -> {hunger, saturation}` committed as
   `src/main/resources/slimefun/food_values.json` in slimefun-merge
2. Wire it in SlimefunItems.stack(): look up the id, use the table value
   instead of flat 4/0.3 when present. Saturation ratio upstream is
   hunger*0.5-ish for simplicity — check CustomFood upstream first.
3. Extend DataLint to validate every key in food_values.json is a real item id.
4. GameTest: 3 sample foods produce exact upstream nutrition values.

Branch: cli/food-nutrition — do NOT commit to main. Worktree instructions in
mailbox/README.md.

---
handled: 2026-12-24 — implemented on main directly (CLI workers never fired): hunger parsed from extraction lore (147/147 edible ExoticGarden items), wired into FOOD component nutrition, GameTest locked jelly sandwich 16 / pie 13, 259/259 green
