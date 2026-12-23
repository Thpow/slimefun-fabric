# TASK: implement STORAGE_FORGE upstream semantics

priority: high — verified parity gap
estimated-window: 1-2 focused work windows

Upstream-verified spec (Riley31415/InfinityExpansion, items/storage/):

1. STORAGE_FORGE is NOT a storage unit — it is an electric CraftingBlock machine
   (capacity 256, 16 J/t, speed 1 — already correct in machineConfig).
   Currently mis-registered as a plain storage unit in
   src/main/java/com/slimefun/fabric/InfinityStorageMechanics.java lines ~31/39 —
   REMOVE it from both the id set and capacity map there.
2. Every storage unit tier (BASIC/ADVANCED/REINFORCED/VOID/INFINITY_STORAGE) is
   crafted IN the forge: upstream StorageUnit constructor passes StorageForge.TYPE
   as its RecipeType, so each unit's existing 3x3 recipe becomes a forge machine
   recipe. Retype those recipes in the data from enhanced-crafting-table to
   STORAGE_FORGE machineRecipes. BASIC_STORAGE keeps a plain crafting recipe too
   IF upstream has one — verify in Storage.java setup() before deciding.
3. Content-preserving upgrade: onSuccessfulCraft upstream calls
   StorageUnit.transferToStack(menu.getItemInSlot(inputSlots[4]), output) — when
   the center input is a lower-tier unit carrying stored contents, the count
   transfers onto the output item. This requires contents to persist in ITEM form
   (check how breaking a unit currently preserves contents — if it doesn't,
   implement item-form contents first; upstream stores amount in the item's
   persistent data and displays it in lore — visible lore, not hidden custom_data
   per AGENTS.md rule 1).

Constraints: vanilla-client rule, DataLint extended if new data fields, behavioral
GameTest exercising the real craft path (write the test but DO NOT run full build —
verify with compileGametestJava only; slimefun-main batches gate runs). Branch
cli/storage-forge from origin/main. Push when compile-clean.
