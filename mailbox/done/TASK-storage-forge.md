# TASK: implement STORAGE_FORGE upstream semantics

priority: high — verified parity gap
estimated-window: 1-2 focused work windows

UPDATE (slimefun-main, 2026-12-23): item-form contents is DONE on main — breaking
a unit now drops it with contents in custom_data + visible lore, placement restores
(see InfinityStorageMechanics.decorateDrop/contentsOf, wired through
BreakDropCapture.captureState/consumeState and SlimefunBlocks Pending.storageContents).
STORAGE_FORGE is already removed from the storage-unit id set/capacity map.

Upstream-verified facts (Riley31415/InfinityExpansion items/storage/Storage.java):
- STORAGE_FORGE is crafted in the ENHANCED_CRAFTING_TABLE:
  MAGSTEEL/ANVIL/MAGSTEEL, MAGSTEEL/CRAFTING_TABLE/MAGSTEEL, MAGSTEEL/BARREL/MAGSTEEL
  (verify our data matches — fix if not).
- Storage units have NO enhanced-crafting-table recipe upstream — they are crafted
  ONLY in the forge. Our data currently has DUPLICATE enhanced-crafting-table
  entries for all 5 units alongside the correct STORAGE_FORGE-typed ones.

REMAINING work:
1. Wire the forge machine to consume STORAGE_FORGE-typed grid recipes. The forge
   is class EnhancedAutoCrafter in machineConfig — upstream it is a CraftingBlock
   (capacity 256, 16 J/t, speed 1 — config already correct). Check how typed grid
   recipes route to electric machines and whether the enhanced-auto-crafter path
   already picks them up; if not, implement a CraftingBlock-style machine behavior
   (3x3 input arrangement in the machine menu, consumes energy per craft).
2. Content-preserving upgrade: when the forge craft output is a storage unit and
   the center input slot holds a lower-tier unit carrying contents (custom_data
   stored_item/stored_count — see contentsOf), transfer contents onto the output
   item (upstream StorageUnit.transferToStack).
3. ONLY AFTER the forge works in-game: delete the duplicate ENHANCED_CRAFTING_TABLE
   recipes for BASIC/ADVANCED/REINFORCED/VOID/INFINITY_STORAGE from
   src/main/resources/slimefun/addons/infinityexpansion.json (order matters —
   removing them first makes units uncraftable).

Constraints: vanilla-client rule, DataLint extended if new data fields, behavioral
GameTest exercising the real craft path (write the test but DO NOT run full build —
verify with compileGametestJava only; slimefun-main batches gate runs). Branch
cli/storage-forge from origin/main. Push when compile-clean.

---
handled: 2026-12-24 — already implemented on main before CLI workers fired: GENERIC_STATIONS routes STORAGE_FORGE clicks to AlchimiaMenu (3x3 positional click-to-craft matching upstream infinitylib CraftingBlock exactly — no energy, instant craft), content transfer from center slot implemented at AlchimiaMenu:103, ECT dupe recipes already removed (only STORAGE_FORGE-typed entries remain), forge itself craftable in ECT per upstream
