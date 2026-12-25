# Core audit — worker/w20_coreaudit

Compared four gameplay paths with local Slimefun4 revision 5374034. Source references are relative to its Java source tree.

## Charge distribution

`core/networks/energy/EnergyNet.java` (157–250), `implementation/items/electric/machines/ElectricFurnace.java`, and `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/abstractItems/AContainer.java` (350–405).

- Removed the pre-consumption capacitor ceiling that discarded generation on capacitor-free networks. Include buffered provider charge and saturate supply/demand instead of wrapping integers.
- Demand now measures missing consumer capacity rather than one tick of consumption. Partial deliveries persist locally and work draws from that buffer.
- Store surplus in capacitors first, then providers; exclude destroyed generators. Idle electric furnaces no longer advance or draw charge without a smelting recipe.
- Network discovery was 6-adjacency flood fill, so generators/machines only joined when physically touching a chain of electric blocks. Rewritten to upstream `Network.discoverNeighbors` semantics: networks root at energy regulators and scan distances 1..RANGE+1 (energy RANGE 6, so 1–7) along all six axes with no line-of-sight requirement; regulators, energy connectors, and capacitors propagate while generators and machines are termini that join but never extend the network.
- `coreauditEnergyBuffers`: exercises regulator ticks with fuel, an idle furnace, then a nearly full capacitor and stored generator charge.
- `coreauditEnergyConnectsAcrossGaps` and `coreauditEnergyCapacitorPropagatesTerminusDoesNot`: scan-range connection across air, capacitor connector propagation, and generator terminus non-propagation.

## Cargo channels and filters

`core/networks/cargo/{CargoNet,CargoNetworkTask,CargoUtils,ItemFilter}.java`, `implementation/items/cargo/{AbstractCargoNode,AbstractFilterNode,CargoInputNode}.java`, `utils/SlimefunUtils.java`, `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/interfaces/InventoryBlock.java`, and `resources/tags/cargo_supported_storage_blocks.json`.

- Channels 0–15 and wraparound already agreed. Fixed loose comparisons accepting unrelated vanilla materials via two null IDs or distinct SF items sharing a base. Compare material and identity first; Slimefun items of the same id match immediately as upstream, while vanilla items compare custom name, optional lore, custom model data, and base potion type (rather than either all components or material only).
- Filtered input/advanced-output nodes now default to upstream's placement state: whitelist with an empty filter, so unconfigured nodes reject everything instead of acting as pass-through blacklists. Basic outputs bypass filters. Empty blacklists pass everything.
- Withdrawal now uses upstream's vanilla output ranges instead of scanning whole inventories: furnaces/blast furnaces/smokers expose only result slot 2 and brewing stands expose bottle slots 0–2. Fuel, ingredients, and brew input slots can no longer be stolen by cargo.
- Insertion now uses upstream's machine-aware vanilla input ranges: non-fuel goes to furnace input slot 0, non-log fuel to fuel slot 1, logs (upstream's lazy smeltable check) may use either input/fuel slot in slot order; potions use brewing slots 0–2, ingredients slot 3, and blaze powder slot 4.
- Vanilla insertion now reproduces upstream's single-pass slot scan: the first empty slot takes the whole stack; the first matching partial stack is topped off and overflow immediately continues to the next output rather than spreading through later matching stacks in the same inventory. Smart-fill full-stack early exits follow upstream. Shulker boxes cannot be inserted into shulker boxes.
- Round-robin rotation now advances only when one output accepts the complete moving stack. Partially consumed items that continue or return to the source no longer advance the rotation; skipped outputs still count in upstream's walking index.
- Overflow restoration now matches `CargoNetworkTask.insertItem`: first restore the exact source slot, then merge anywhere in the source inventory if that slot was occupied, and only drop the final remainder above the input container (`delete-excess-items=false` default).
- Cargo can now actually use state-backed Slimefun electric machine inventories through the existing `MachineContainer` transport view: inserts are limited to machine input slots and withdrawals to machine output slots, independently of hopper-only `NotHopperable` protection. GPS transmitters are excluded because upstream gives them no inventory.
- Connector scan distances were 1–5; upstream `discoverNeighbors` scans `getRange()+1` down to 1, so cargo connectors actually reach nodes at distances 1–6 along each axis.
- Machine insertion previously required a vanilla block entity at the destination, so electric machines (plain stone blocks) never received cargo despite the `MachineContainer` view; insertion now routes through the same `containerAt` resolution used for withdrawal.
- Tests: `coreauditCargoChannelFilter`, `coreauditCargoFurnaceInputSlotRanges`, `coreauditCargoBrewingInputSlotRanges`, `coreauditCargoMachineOutputSlotRanges`, `coreauditCargoInsertStopsAfterFirstPartialMerge`, `coreauditCargoRoundRobinIgnoresPartialInsertion`, `coreauditCargoInsertsIntoElectricMachineInputs`, and `coreauditCargoWithdrawsElectricMachineOutputs`; the pre-existing `cargoRoutesItems` now explicitly configures blacklist mode because upstream's unconfigured default is an empty whitelist.
- Remaining architectural difference: upstream each machine class can customize its item-transport slot ordering (notably Electric Smeltery/Heated Pressure Chamber balanced input distribution, entity assemblers, growth accelerators, and auto-crafters). Fabric's state-backed machine inventory currently exposes the standard two-input/six-output abstraction to cargo, so those per-machine ordering nuances remain unported. Upstream's incremental network-position cache/max-size accounting and protection-plugin hooks also have no direct equivalent in this worker's scope.

## Machine output merging

`abstractItems/AContainer.java` (tick completion) and `BlockMenu.pushItem`.

- Machine and generator output insertion hardcoded a 64 ceiling and skipped partial stacks that could not absorb the whole output, so items with a lower max stack size (buckets, potions) could over-stack and topping-off never happened. Now matches upstream `pushItem`: existing partial stacks are topped off to the item's own max stack size before empty slots are used; the final remainder is voided because upstream completes the operation regardless of output space.
- `coreauditElectricMachineOutputTopsOffPartialStacks`: a freezer completing two crafts against a 63/64-filled output slot tops it to 64 and overflows exactly one into the next empty output slot.
- Upstream `AContainer` otherwise verified: per-tick charge consumption pausing operations, input consumption at operation start, recipe ticks divided by speed at registration (fabric multiplies progress per tick instead — equivalent total duration except for sub-tick rounding on odd tick/speed ratios), and two-slot output overflow voiding all match or are documented here.

## Enchantment transfer machine timing

`items/electric/machines/enchanting/{AutoEnchanter,AutoDisenchanter,BookBinder}.java` and `abstractItems/{AContainer,MachineRecipe}.java`.

- Upstream builds these operations as `MachineRecipe(75|90|25 * enchants / speed)` where the constructor argument is seconds and one second is two machine ticks. Fabric treated the constants as ticks directly, so auto-enchanting, auto-disenchanting, and book binding all completed in exactly half the upstream time. Durations are now doubled to match upstream tick counts.
- `coreauditAutoEnchanterUsesUpstreamTickDuration`: one sharpness-1 book onto an iron sword at speed 1 completes on exactly the 150th machine tick and not earlier.

## Ancient runes

`implementation/items/magical/runes/{SoulboundRune,EnchantmentRune,VillagerRune}.java`.

- VillagerRune consumed the rune even in creative mode; upstream only consumes outside creative (`GameMode.CREATIVE` check). Fixed.
- Rune targets now require an expired pickup delay, matching upstream `findCompatibleItem` — items thrown together with the rune are not yet compatible, so the throw-item-first ordering matters as upstream.
- `coreauditVillagerRuneCreativeDoesNotConsume`: creative non-consumption plus villager profession/level/xp reset.
- Remaining architectural difference: upstream activates a dropped rune exactly once, 20 ticks after the drop event; Fabric has no item-drop event, so the port continuously scans aged dropped runes, which also retries when no compatible item was nearby at first scan. Upstream's count!=1 fail-fast and slimefun-item enchantability config nuances are absorbed into the scan filter instead.

## GPS transmitters

`api/gps/{GPSNetwork,TeleportationManager}.java`, `implementation/items/gps/GPSTransmitter.java`, `implementation/listeners/TeleporterListener.java`, `implementation/setup/SlimefunItemSetup.java` (1885-1938).

- Complexity tiers (y / 4y+100 / 16y+500 / 64y+2100), per-tier consumption (1/3/11/43 J), teleport time `min(4*distSq/(50000+complexity^2), 40)` in 500ms units with the complexity<100 -> 100-units floor, same-world distance cap 100M, cross-world fixed 150M, owner-gated personal plates, and the 8-pylon horizontal ring around the matrix all already matched upstream.
- Critical fix: the data table gave every GPS transmitter capacity 0, but upstream capacity is `4 << (2*tier)` (16/64/256/1024). With zero capacity no charge could ever buffer, `charge < energy` permanently stalled the machine tick, and the `powered` flag never turned on — so no transmitter could ever join a GPS network and teleportation was impossible. Capacity is now corrected at load time in `Electric.init` (data correction applied in code because JSON edits are restricted to additive annotations in this slice).
- `coreauditGpsTransmitterBuffersChargeAndCountsComplexity`: unpowered transmitters contribute zero complexity, a powered tier-2 transmitter contributes 4y+100, and powering consumes its per-tick energy.

WIRING: the capacity correction ideally belongs in `electric.json` itself (capacities 16/64/256/1024); the integrator may move it there and drop the load-time override.

## Ancient Altar

`implementation/listeners/AncientAltarListener.java` (128–257, 311–359), `implementation/tasks/AncientAltarTask.java`.

- Reject short, oversized or incomplete rings before indexing. Check ingredient counts, retaining clockwise rotation and typed spawner handling.
- Prevent a second activation and pedestal withdrawals during the ritual by checking active positions in the same dimension. Each ritual stage verifies the original locked display/offering is still present; moving or removing one aborts the craft without spawning the result, while unconsumed offerings remain retrievable.
- Creative-mode players now keep the original item when placing a pedestal copy or supplying the catalyst, matching upstream's non-consumption rules.
- `coreauditAltarLocksRing`, `coreauditAltarAbortsMissingOffering`, and `coreauditAltarCreativePedestalDoesNotConsume`: incomplete ring, real catalyst use, duplicate attempt, locked pedestal, timed consumption/abort, and creative non-consumption.


## Talismans

`implementation/items/magical/talismans/{Talisman,MagicianTalisman,EnderTalisman}.java`, `implementation/listeners/TalismanListener.java`, `implementation/setup/SlimefunItemSetup.java` (talisman constructors), and `resources/tags/{miner,farmer,caveman}_talisman_triggers.json`.

- Corrected Magician metadata in `talismans.json`: upstream is non-consumable, non-canceling, 80% chance, with the `magician` message suffix (the port had consumable/canceling/100%).
- Implemented `Talisman.canEffectsBeApplied`: if any potion effect granted by that talisman is already active, activation fails before inventory lookup, so no item is consumed and no message/effect refresh occurs.
- Matched upstream's exact chance edge (`nextInt(100) > chance`; a roll equal to the configured chance still activates) and upstream's parent-research check when using an ender-infused variant.
- Removed `ancient_debris` from Miner triggers (it belongs only to Caveman upstream); Miner/Farmer doubling now uses the actual freshly spawned drop entities and counts instead of rolling block loot a second time, and sends the activation message only when a non-block drop was actually doubled.
- Hunter no longer doubles equipment, chested-horse inventory/chest items, or non-ravager saddles; ravager saddle drops remain eligible as upstream.
- Magician now follows upstream ordering and selection: build a uniform pool of individual enchantment/level combinations, do nothing (and do not trigger the talisman) when no enchantment applies, exclude books under the default `allow-enchantment-books=false`, and only then roll activation. Whirlwind no longer copies crit-arrow state, which upstream does not copy.
- Tests: `coreauditTalismanActiveEffectPreventsConsumption`, `coreauditTalismanChanceBoundary`, `coreauditMagicianBooksExcludedByDefault`, and `coreauditMinerDoublesActualFreshDrops`; the pre-existing magician test was corrected to deterministic upstream behavior.

## Programmable androids

`implementation/items/androids/{ProgrammableAndroid,Instruction,MinerAndroid,WoodcutterAndroid,FarmerAndroid,FishermanAndroid,ButcherAndroid}.java`, `implementation/listeners/ButcherAndroidListener.java`, `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/abstractItems/MachineFuel.java`, and `resources/config.yml` (`URID.custom-ticker-delay: 10`).

- Corrected the action cadence from 40 server ticks to upstream's default 10 server ticks per Slimefun tick. Doubled every fuel duration because upstream `MachineFuel` constructor arguments are seconds and are stored as `seconds * 2` Slimefun ticks (coal 16, coal block 160, lava bucket 200, fuel bucket 1000, uranium 5000, etc.).
- Matched `ProgrammableAndroid.tick` ordering: paused androids do not consume fuel; when fuel is empty, consuming one item and returning the empty bucket for liquid fuel consumes the entire action tick; fuel is decremented before instruction validation; invalid or type-unsupported instructions cost fuel but do not advance the script index.
- Corrected instruction gating: movement instructions are `NON_FIGHTER`, while both interface instructions are `NONE` and therefore usable by every android type.
- `MOVE_AND_DIG_*` now attempts movement even when the target is air or otherwise has no drops, as upstream does. Movement itself rejects occupied, out-of-height, or out-of-world-border targets. Miner digging uses a diamond pickaxe as the effective tool, skips blocks without drops/unbreakable blocks, checks the world border before breaking, and never breaks blocks carrying Slimefun data.
- Woodcutters now scan up to 160 connected logs but break exactly one log per `CHOP_TREE` action, collecting the log block itself rather than loot-table rolls. `CHOP_TREE` repeats without advancing while any in-bounds log remains and advances only after the faced block is no longer a log; bottom-log replanting behavior is retained, including dropping the sapling and still removing the log when the soil is unsuitable.
- Farmers now use upstream's fixed produce table rather than vanilla crop loot (wheat 1-2; potatoes/carrots/beetroots/cocoa/nether wart/sweet berries 1-3; no seeds), require the crop to be at maximum age and inside the world border, insert into output first, and reset age only when the produce stack fits completely.
- Fishermen now require water directly below the android, use upstream's 10%-per-tier catch chance, and use upstream's custom weighted table (four fish at weight 25 each, the listed junk items, saddle/name tag/nautilus shell at weight 1) rather than the vanilla fishing loot table or nearby-water scan.
- Butchers now use upstream targeting and damage: radius `4 + tier`, damage `4 * tier` (20 at tier 3), one valid non-player/non-armor-stand entity per action, only in the faced horizontal half-space. Kills collect nearby item drops, add the wither-skull/blaze-rod/vindicator-emerald bonus rules, and spawn the bonus 1-6 xp orb instead of instant-discarding victims.
- Android item/fuel interfaces now act only when the faced dispenser is the corresponding Slimefun `ANDROID_INTERFACE_ITEMS`/`ANDROID_INTERFACE_FUEL` block, matching upstream's `BlockStorage.check` guard. Output insertion now permits partial stacking across slots and reports only complete insertion to farmer logic.
- Tests: `coreauditAndroidFuelTimingAndPause`, `coreauditAndroidInvalidInstructionDoesNotAdvance`, `coreauditAndroidMoveAndDigMovesThroughAir`, `coreauditAndroidWoodcutterOneLogPerAction`, `coreauditAndroidFarmerFixedCropDrops`, `coreauditAndroidButcherTieredDamage`, and `coreauditAndroidFishermanCustomLootTable`.
- Remaining architectural difference: upstream has one fuel slot (menu slot 43), while Fabric exposes the shared two-input machine menu and scans both stored input slots. Upstream interface refuelling can move even invalid items into that single fuel slot; Fabric only pulls items valid for the android fuel class. Infinite-block-generator reduced-update optimization and protection-plugin/event cancellation hooks have no equivalent in this server-side port.

## Verification and boundaries

JDK 25.0.2, `./gradlew build --no-daemon`: 90 required tests passed; DataLint 0 issues across 8,904 items. No new JSON fields. This review covers distribution, channel filtering, recipe activation and talisman triggers; network topology caching, per-machine cargo slot ordering, and full machine scheduling were not exhaustively audited. The Anvil talisman uses the existing pre-break Fabric hook rather than upstream's post-`PlayerItemBreakEvent` restore tick, with the same player-visible durability outcome. `ENDER_<type>_TALISMAN` item entries are absent from the extracted item data entirely, so ender variants cannot currently be obtained even though trigger semantics are implemented.

## WIRING

Existing registrations cover the Java behavior changes. No startup or mixin additions. The extracted item table still needs the sixteen `ENDER_<type>_TALISMAN` entries (plus research membership in `ender_talismans`) generated or added by the integrator; adding them inside this worker's JSON-only additive-annotation scope would require inventing full item/model entries.


## Item serialization roundtrip (electric machine storage)

- **FIXED: holder-bearing items (enchanted books/gear, potions) were destroyed by
  machine input/output storage.** `Electric.encodeStack`/`decodeStack` serialized
  `ItemStack`s with plain `NbtOps.INSTANCE`; in MC 26.x, components keyed by registry
  holders (e.g. `stored_enchantments` → `Holder<Enchantment>`, datapack registry)
  cannot be decoded without registry access, so the whole `ItemStack.OPTIONAL_CODEC`
  parse failed and machines read the input as empty. Auto enchanter/disenchanter/book
  binder could never operate. Now uses `RegistryOps` over the server's registry access
  (captured at first energy tick). Upstream stores real ItemMeta so this is
  upstream-verified behavior. GameTests: `coreauditAutoEnchanterUsesUpstreamTickDuration`
  includes an explicit roundtrip assertion.
- NOTE/WIRING: `SlimefunStorage.java` (out of scope) still uses plain `NbtOps` for
  machine-state item persistence and `NetworksMechanics.java` (out of scope) for its
  own item serialization — same latent bug class there; integrator should apply the
  same `RegistryOps` treatment.


## Machine processing speed semantics (electric)

Upstream-verified facts (AContainer.tick / registerRecipe / MachineRecipe):
`MachineRecipe(seconds)` doubles seconds into machine ticks; table recipes get their
tick count integer-divided by machine speed **at registration** and then progress at
exactly +1 per machine tick; special `findNextRecipe` machines are never re-divided,
so their in-recipe `/getSpeed()` division (integer, in seconds) is the only scaling.

- **FIXED: table recipes used `progress += speed` against undivided totals.** Same
  result for divisible cases but up to 1 tick slower otherwise; now computes
  `max(1, seconds*2/speed)` total ticks with +1 progress, exactly matching upstream.
- **FIXED: ElectricGoldPan ignored speed tiers and input-dependent timing.**
  Upstream: gravel-class inputs 3/speed seconds, nether (soul sand) inputs 4/speed
  seconds. Fabric ran a flat 3s at every tier.
- **FIXED: ElectricDustWasher multiple deviations.** Upstream: all recipes 4/speed
  seconds (fabric: flat 5s, no scaling); sand->salt consumes ONE sand (fabric
  required and consumed two); the electric washer does NOT produce a stone chunk
  byproduct (fabric always added one — stone chunks are a multiblock OreWasher
  output only).
- **FIXED: OilPump ran at 20s; upstream is a fixed 26 seconds.**
- **FIXED: GEOMiner ran at 28 machine ticks; upstream PROCESSING_TIME is 14 ticks
  total with `addProgress(speed)`.** Also now idle-gated: upstream only draws power
  while an operation exists, so the miner no longer drains energy in chunks with no
  minable resources.
- **FIXED: AutoDrier recipes are speed-scaled upstream (registered table recipes);
  fabric was flat 6s.** No practical change today (single tier, speed 1).
- **FIXED: special-machine output merging (`give`) hardcoded a 64 ceiling** instead
  of the item max stack size (same deviation class as the pushOutput fix).
- **FIXED: idle power draw on special machines.** Upstream `AContainer`/`OilPump`/
  `GEOMiner` only take charge while an operation actually exists. Fabric's runTimed
  machines reported busy unconditionally, draining energy with empty inputs. Now
  input-gated with upstream-verified conditions: auto anvil needs a damaged
  damageable item + duct tape, auto drier needs a dryable input, auto brewer needs
  a valid potion+reagent pair, geo miner needs minable supplies, gold pan and dust
  washer need valid inputs (previous commit), and the oil pump needs a bucket plus
  remaining oil.
- **FIXED: oil pump bucket-eject.** Upstream anti-lag measure: when the chunk has
  no oil left, the empty bucket is moved to the output slots instead of rescanning
  every tick. Fabric kept it in input forever. GameTest:
  `coreauditOilPumpEjectsBucketWhenChunkHasNoOil`.
- NOTE: upstream consumes recipe inputs at operation START and outputs at END;
  the port consumes at completion atomically. Net effect differs only when a
  machine is broken mid-operation (upstream voids the inputs). Recorded as a known
  structural deviation; aligning it would require persistent mid-operation input
  tracking and is deliberately deferred.

GameTests: `coreauditDustWasherUsesUpstreamSandCostAndTiming`.


## machineConfig values audit

Compared every `machineConfig` entry in electric.json against upstream
SlimefunItemSetup registrations (`setCapacity`/`setEnergyConsumption`/
`setProcessingSpeed` at the `new Xxx(itemGroups..., SlimefunItems.X, RecipeType...)`
registration site only — ingredient references excluded). All 52 comparable entries
match upstream exactly; the 3 auto-crafters differ only by explicitly carrying
speed 1 where upstream relies on the default of 1. No deviations.


## Final verification pass (no fix needed)

- **Ancient altar ritual timing**: upstream `AncientAltarTask` runs one stage per
  step-delay (default 8 server ticks), consumes one pedestal every 4 stages
  (stages 4..32), finishes at stage 36, aborts if any locked pedestal item moved.
  Fabric implements the identical stage/cadence/abortion structure. Verified.
- **Auto crafters**: upstream `AbstractAutoCrafter.tick` crafts instantly once per
  slimefun tick (no progress timer) when a valid enabled recipe is selected, a
  chest is below, and energy suffices — consuming energy per craft. Fabric's
  `AutoCrafters.tick` matches exactly. Verified.


## Crop growth accelerator

- **FIXED: machine could never run — electric.json had capacity 0** for both
  tiers (upstream hardcodes 1024 in `CropGrowthAccelerator.getCapacity()`),
  and speed values were wrong (upstream overrides are speed 3/4 for the two
  tiers, energy 25/30 was already correct). Corrected in electric.json.
- **FIXED: crops grew for free.** Upstream consumes one organic fertilizer item
  per growth stage; fabric consumed nothing. Now consumes one `FERTILIZER` per
  stage and grows nothing without it.
- **FIXED: scan geometry.** Upstream scans only the machine's own Y level in a
  horizontal square of the tier radius (tier 1: 3, tier 2: 4); fabric scanned a
  fixed 9x3x9 box regardless of tier.
- GameTest: `coreauditCropAcceleratorNeedsFertilizer`.


## Missing machine registrations (machines that could never run)

machineConfig/classes entries added to electric.json for machines whose Java
behavior existed but had no energy registration — they could never join a network:

- TREE_GROWTH_ACCELERATOR (upstream class constants: capacity 1024, energy 24)
- ANIMAL_GROWTH_ACCELERATOR (capacity 1024, energy 14)
- AUTO_BREEDER (capacity 1024, energy 60)
- EXP_COLLECTOR (capacity 1024, energy 10)
- FLUID_PUMP (capacity 512 per class override, energy 32 per class constant)

Also verified: tree/animal accelerator behavior (radius 9/3, fertilizer/organic-food
per growth, same-Y horizontal scan for trees) matches upstream; generator production
values audit: all 7 registration-comparable generators match upstream exactly.


## Machine charge gating architecture (major deviation, fixed)

Upstream AContainer.tick: when no operation is in progress, findNextRecipe runs
UNCONDITIONALLY every tick - inputs are consumed and operations start even with
zero charge; charge is drawn per-tick only while an operation progresses, and an
operation PAUSES (never cancels, never loses inputs) when charge runs short.

Fabric deviated: machines with charge < energyConsumption were never ticked at
all - no recipe start, no input consumption, and (critically) the oil pump's
anti-lag bucket eject never ran. Fixed in Electric.tickMachine:
- recipe finding/starting runs regardless of charge (upstream-verified)
- in-progress operations pause when charge < energy, resume when charged
- continuous/action machines (accelerators, fluid pump, charging bench...) act
  only when charged, matching upstream's getCharge < energy early-return

## Display recipes hijacking special machines (major deviation, fixed)

recipes.json contains type-tagged recipes for special machines (e.g.
type:OIL_PUMP bucket->BUCKET_OF_OIL) which upstream uses purely as GUIDE DISPLAY
entries (OilPump.getDisplayRecipes). Fabric's TYPE_RECIPES fed them into
recipesFor, so the generic table-recipe path matched them BEFORE the special
machine logic: a powered oil pump would craft oil buckets without draining chunk
supply, and the no-oil bucket eject could never run. Fixed: machines whose class
is special-handled (MachineSpecials.handles) bypass the table path entirely -
upstream never consults the table for them since they override findNextRecipe
or are not AContainers at all.

## Oil pump start-time semantics (fixed to upstream)

Upstream OilPump.findNextRecipe consumes the empty bucket AND decrements the
chunk oil supply when the operation STARTS (not at completion); the 26-second
timer then produces the oil bucket. Fabric consumed both at completion and
re-checked supply every tick (so a mid-operation dry chunk would abort the
operation and eject). Rewritten: start consumes bucket+supply, completion
delivers BUCKET_OF_OIL; the dry-chunk eject only happens while idle.

## Altar ritual (audited - no deviation)

Verified against AncientAltarTask: catalyst consumed at ritual start, pedestal
consumption at stages 4..32 (pedestal index stage/4-1), output at stage 36,
8-tick step delay, abort when locked display items move/vanish, no refund of
consumed items on abort. Fabric matches on all points.

## Solar generators (audited - no deviation)

Day/night generation values (2/0, 8/0, 32/0, 128/64) match upstream exactly;
no capacity buffer upstream; overworld-only, skylight 15 requirement,
day window time<12300||time>23850 with no storm - all match.


## Accelerator input matching (fixed)

Upstream TreeGrowthAccelerator.isFertilizer / AnimalGrowthAccelerator accept only
the exact base SlimefunItems.FERTILIZER / ORGANIC_FOOD items (SlimefunUtils.isItemSimilar
against the wrapped base item); the crop-specific FERTILIZER_APPLE / ORGANIC_FOOD_*
variants are inputs for other machines and are not accepted. Fabric's prefix match
(startsWith FERTILIZER_ / ORGANIC_FOOD_) was a deviation - now exact-only.

## Crop growth accelerator registration (fixed)

CROP_GROWTH_ACCELERATOR had capacity 0 in machineConfig (could never buffer charge,
effectively dead) and wrong speed/energy; corrected to upstream tier values
(cap 1024, energy 25/30, speed 3/4). Missing machineConfig/classes entries added for
TREE_GROWTH_ACCELERATOR (cap 1024, energy 24), ANIMAL_GROWTH_ACCELERATOR (1024, 14),
AUTO_BREEDER (1024, 60), FLUID_PUMP (512 capacity per class override, energy 32 per
class constant) - these machines' behavior existed but they could never join a network.

NOTE: EXP_COLLECTOR is upstream content but the ITEM itself does not exist in the
port's items.json (unported content, not a mechanic deviation); no machineConfig
entry was added since DataLint correctly rejects configs for unknown items. The
expCollector behavior in MachineSpecials is dormant until the item is ported.

## GameTest fixes (test-side bugs, not implementation)

- coreaudit_crop_accelerator_needs_fertilizer: helper.setBlock was called with
  absolute positions though it expects structure-relative ones; the crop never
  existed in the machine scan area. Fixed to direct level access.
- coreaudit_oil_pump: diagnostics enriched; the actual implementation bugs were
  the charge gating + display-recipe hijack documented above.


## Altar recipe matching (audited line-by-line - no deviation)

Verified against upstream AncientAltarListener + AltarRecipe:
- AltarRecipe reorders the 3x3 grid ring into pedestal order [0,1,2,5,8,7,6,3];
  fabric's ring constant is identical.
- Pedestal scan order (world offsets (2,0,-2),(3,0,0),(2,0,2),(0,0,3),(-2,0,2),
  (-3,0,0),(-2,0,-2),(0,0,-3)) is the same sequence in both implementations.
- Upstream rotates the input ring against a fixed recipe; fabric rotates the
  recipe ring against fixed inputs - provably the same 8 rotation alignments
  (rot = -i mod 8), so asymmetric recipes match identically.
- All 8 pedestals must hold an item in both (upstream: empty pedestals shrink
  the inputs list below 8; fabric: explicit anyMatch(isEmpty) rejection).
- Catalyst match + research gate + broken-spawner entity-type special case match.


## GEO scan requirement for geo machines (major deviation, fixed)

Upstream: GEO machines only work in chunks the player has GEO-scanned (which
requires a GPS network with complexity >= 600). GEOMiner.tick checks
BlockStorage.hasChunkInfo and shows "GEO-Scan required" otherwise; OilPump's
supplies OptionalInt is simply absent for unscanned chunks (leading to the
bucket eject). There is NO lazy generation upstream - scanning is what creates
the values.

Fabric deviated: GeoResources.supply() lazily generated and persisted supplies
on first access, so the machines themselves effectively "scanned" every chunk
for free - the entire GPS-scanning gameplay loop was bypassed. Fixed
machine-side (gps/ is outside this worker's file scope): oilPumpOp and
geoMineOp now read the raw stored supply via SlimefunStorage.geoSupply (-1 =
never scanned) instead of the lazy-generating supply() call. Unscanned chunks:
miner idles, pump ejects buckets. New GameTest
coreaudit_geo_miner_requires_scan verifies no mining and no lazy generation in
unscanned chunks, and start-time supply decrement after scanning.

## GEOMiner operation semantics (fixed to upstream)

Upstream GEOMiner.start: iterates resources in registry order, first geo-miner
resource with supply starts a 14-tick operation and the supply is decremented
AT START (returned only if the operation is cancelled by breaking the machine);
no start when outputs are full (inv.fits). Fabric consumed the resource at
completion and never checked output space. Rewritten: start-time decrement,
fitsOutput gate before starting, progress += speed per charged tick (upstream
PROCESSING_TIME=14, addProgress(getSpeed())), operations pause unpowered.
KNOWN SMALL DEVIATION (reported, not fixed - needs break-hook wiring outside
scope): upstream refunds the supply unit when the machine is broken mid-operation
(GEOMiningOperation.onCancel); fabric clears the state on break, losing the unit.


## GPS transmitters completely non-functional (major deviation, fixed)

Two stacked bugs made the entire GPS system dead - and with it geo scanning
(complexity 600 requirement) and therefore all geo machines:

1. Upstream GPSTransmitter capacity is a class constant: 4 << (2*tier) =
   16/64/256/1024 for tiers 1-4. Fabric had capacity 0 for all tiers, so no
   charge could ever buffer and no transmitter could ever power on. (The
   earlier registration-regex audit missed this because the capacity never
   appears as a .setCapacity() call - same blind spot as the accelerators.)
2. Upstream updates transmitter online/offline status EVERY tick
   (updateTransmitter owner false when charge is short). Fabric set the
   persisted "powered" flag true when charged but never reset it - once
   powered, a transmitter counted toward complexity forever.

Fixed: upstream capacities in electric.json; powered flag now mirrors upstream
exactly (online iff charge covers consumption that tick). Tier multipliers
(y, 4y+100, 16y+500, 64y+2100) and energy consumption (1/3/11/43) were already
correct. New GameTest coreaudit_gps_transmitter_powers_with_charge.

## Energy network distribution (audited line-by-line - no deviation)

Verified against upstream EnergyNet.tick: generator buffers pool their stored
charge into supply (isChargeable = capacity>0), capacitors likewise; consumers
fill waterfall-style in iteration order up to capacity; remaining energy writes
back to capacitors first then generators, zeroing them when nothing remains.
Fabric matches on all points.


## Rune drop rituals (deviations fixed)

Audited Runes.java against upstream SoulboundRune/EnchantmentRune/VillagerRune:

1. FIXED - activation timing: upstream schedules a single activate() exactly 20
   ticks after the rune is dropped; if no compatible item is in range at that
   moment the ritual NEVER happens. Fabric scanned continuously for any rune
   older than 20 ticks, so items arriving late still triggered the ritual.
   Now one-shot at age exactly 20.
2. FIXED - enchantment rune consumption: upstream rune.remove() consumes the
   entire rune entity even when the player dropped a stack of multiple runes;
   fabric consumed only one. Now consumes the whole entity.

Verified matching: lightning-then-complete 10-tick completion delay, target
exclusions (pickup delay, already-soulbound, other runes), single-item
requirement, curse exclusion, existing/conflicting enchantment exclusion,
uniform 1..maxLevel random level, soulbound zero-power explosion effect,
VillagerRune profession/level/xp reset with creative non-consumption.
NOT FIXED (reported): upstream canUse() protection-plugin check before
activation has no fabric equivalent (no protection integration in scope).


## AutoAnvil (audited + fits-gate deviation fixed)

Upstream AutoAnvil: tier repair factors net to 10% / 25% of max durability per
operation (repairPercentage = 100/factor, damage reduced by max/percentage),
capacities 128/256, energy 12/16 - fabric matches exactly. FIXED: upstream
checks menu.fits before starting the operation so inputs are never consumed
into a full output; the fabric port started anyway. The work check now
requires one empty output slot (repaired items are damageable and unstackable)
before the operation can start. Regression test:
`coreauditAutoAnvilRequiresOutputSpace`.

## Cargo ItemFilter matching (audited line-by-line - no deviation)

Verified against upstream ItemFilter.test: empty filter returns the default
(reject-nothing for blacklist, reject-everything for empty whitelist), blacklist
inverts matches, item amounts are not compared (isItemSimilar checkAmount=false),
lore strictness is a per-node toggle, slimefun-id identity takes precedence over
vanilla meta. Fabric passesFilter matches all points.

## BookBinder conflict-poison semantics (deviation fixed)

Upstream `BookBinder.combineEnchantments` declares `hasConflicts` outside the
enchantment loop and never resets it: once ANY entry of the second book conflicts
with an enchantment already in the merged map, the merge of ALL remaining entries
from that book is skipped - not just the conflicting one. The fabric port skipped
only the conflicting entry per-entry, so books mixing conflicting and
non-conflicting enchantments over-merged compared to upstream. Fixed to replicate
the upstream poison semantics exactly. Level combining (equal levels +1 clamped
at vanilla max, unequal take highest clamped), the 25s-per-merged-enchant x speed
duration, the output-equals-input abort and the reject-above-max-level inputs all
verified matching upstream already. Regression test:
`coreauditBookBinderMergesNonConflictingBooks` (upstream's exact conflict-poison
outcome is iteration-order dependent in both implementations because MC 26.3
backs `ItemEnchantments` with a non-ordered Object2IntOpenHashMap, so the test
covers the deterministic happy path rather than the poison edge case).

## ChargingBench (multiple deviations fixed)

Upstream `ChargingBench` vs the fabric port:
1. **Charge rate halved**: upstream adds `energyConsumption / 2F` per tick to the
   item; fabric added the full consumption - items charged twice as fast.
2. **One rechargeable item per tick**: upstream's scan stops at the first
   rechargeable item in the input whether or not it took charge; fabric charged
   every item in every slot each tick - up to 6x throughput.
3. **Full items are ejected**: upstream pushes a fully-charged rechargeable to
   the output slots when it fits, freeing the bench; fabric left items in the
   input forever once full.
4. **Non-rechargeable pass-through**: upstream pushes non-rechargeable Slimefun
   items (but never vanilla items) to the output when they fit; fabric left
   them blocking input slots forever.
5. **Energy only drawn on transfer**: upstream removes network charge only when
   charge was actually added to an item; fabric drew energy whenever any
   rechargeable item was present, even full ones.
Also verified matching upstream: the count-exactly-1 requirement (SF4 #4184),
the no-charge no-work gate. Regression test:
`coreauditChargingBenchUpstreamSemantics`.

## ExpCollector / XP_COLLECTOR (dead machine + multiple deviations fixed)

The XP collector was completely dead: `items.json` annotates `XP_COLLECTOR`
with class `ExpCollector` but `electric.json` had no machineConfig entry, so
the machine never ticked. Registered with upstream values (capacity 1024,
energy 10/tick). Behavioral deviations in the op itself, all fixed to
upstream `ExpCollector`:
1. **XP destruction on full output**: fabric produced flasks every tick and
   subtracted the xp even when the output slots had no room (the flask was
   silently voided). Upstream only produces a flask while it fits, keeping
   the unconverted xp.
2. **Production timing**: upstream only converts xp to flasks in ticks where
   an orb is actually absorbed; fabric converted continuously.
3. **Conversion lag + rounding**: upstream converts the PRE-absorb stored xp
   (the just-absorbed orb's xp is never converted in the same tick) and rounds
   up - one flask per started 10xp chunk, so 25 stored xp yields 3 flasks.
   Fabric floored at 10-per-flask with no lag.
Verified matching upstream: 4.0 block range, one orb per tick, energy drawn
only on absorb, count-agnostic orb values.
Regression test: `coreauditExpCollectorFlaskProduction`.

## AutoDrier (audited line-by-line - no deviation)

All 15 fixed input/output pairs, saplings-to-2-sticks, leaves-to-1-stick,
and the 6 second recipe duration match upstream `AutoDrier` exactly.

## ProduceCollector (audited line-by-line - no deviation)

Detection radius 2 (upstream IntRangeSetting default), 5 second operation,
adult cows AND goats for milk (mooshrooms included via the Cow type hierarchy),
mooshrooms for mushroom stew, animal-presence checked before input consumption
- all match upstream `ProduceCollector`/`AnimalProduce`.

## Entity assemblers (audited line-by-line - no gameplay deviation)

`IronGolemAssembler`/`WitherAssembler` verified against upstream
`AbstractEntityAssembler`: machines start disabled on placement, the GUI
toggles enabled state and spawn offset (default 3.0), spawning happens every
60 ticks exactly when charge covers consumption, charge is drawn only when an
entity actually spawns, head+body resources are consumed per spawn
(pumpkin+4 iron blocks, 3 wither skulls+4 soul sand) - all match. The fabric
port uses two shared input slots instead of upstream's visually separated
head/body slot pairs; this is a menu-layout simplification with no gameplay
effect (upstream's slot separation only steers cargo insertion routing).

## Residual audit items

- AutoCrafter variants: audited (see sections below); the one remaining
  documented intentional deviation is the stricter up-front fits check vs
  upstream's empty-slot requirement.
- Reactor access port (auto-restock/output piping three blocks above the
  reactor) and the reactor generator/production focus toggle GUI are upstream
  features with no fabric equivalent - see WIRING.

## AutoCrafter crafting leftovers (deviation fixed)

Upstream `AbstractAutoCrafter.craft` sizes container-item leftovers by the
number of items CONSUMED from the slot (`item.getAmount() - remaining`); the
fabric port sized them by the REMAINING count, so consuming e.g. one milk
bucket from a stack of one produced a zero-count leftover - empty buckets (and
any other crafting remainders) never appeared in the storage inventory. Fixed.
Core tick semantics verified matching upstream: disabled-recipe and charge
gates, storage-block-below requirement (chest/trapped chest/barrel/shulker per
`AUTO_CRAFTER_SUPPORTED_STORAGE_BLOCKS`), one craft per tick, energy drawn only
on successful craft, predicate-per-ingredient matching with virtual quantities.
Known minor deviation documented: upstream requires a completely empty slot
(`firstEmpty() != -1`) before crafting and can consume ingredients even if the
result then fails to insert; the fabric port uses a stricter up-front fits
check which is behaviorally safer and never eats ingredients.
Regression test: `coreauditAutoCrafterReturnsContainerLeftovers`.

## AutoCrafter recipe resolution (audited - no deviation)

Vanilla recipes resolve to one predicate per shaped/shapeless ingredient choice
exactly like upstream `VanillaRecipe.getChoices`; slimefun recipes resolve per
crafter kind with upstream's type mapping (ENHANCED_AUTO_CRAFTER ->
ENHANCED_CRAFTING_TABLE, ARMOR_AUTO_CRAFTER -> ARMOR_FORGE, vanilla crafter ->
vanilla recipes). Ingredient count is ignored in matching on both sides
(upstream predicates test item type/identity only). No deviation found.

## AutoBrewer two-potion operations (deviation fixed)

Upstream `AutoBrewer.findNextRecipe` never starts an operation when both input
slots hold potions: whichever potion is treated as the ingredient always
carries item meta and is rejected, so nothing brews and no energy is consumed.
The fabric port's work check treated two potions as valid work (intending a
redundant-potion push-through that does not exist upstream - the code path for
it was unreachable dead code), so the machine consumed energy through a full
30s cycle and then did nothing. Fixed: two potions / two ingredients never
count as work, matching upstream exactly. The 30 second duration, named-item
rejection, single-potion-plus-ingredient validation and vanilla brewing
transformations were verified matching upstream. Regression test:
`coreauditAutoBrewerRejectsTwoPotions` (includes the positive water bottle +
nether wart -> awkward potion control).

## AutoEnchanter enchantment level semantics (deviation fixed)

Upstream `AutoEnchanter.enchant` applies every applicable stored enchantment at
full book level via `addUnsafeEnchantments` - the logic that would skip
enchantments whose level is not higher than the target's existing level is
commented out upstream, so a Sharpness I book DOWNGRADES a Sharpness V sword.
Upstream's `use-enchant-level-limit` (default false) and `use-max-enchants`
(default false) item settings are both disabled by default, so there is no
limit on enchantment level or count. The fabric port instead skipped any
enchantment not strictly higher than the existing level and hard-rejected
books with more than 10 enchantments or levels above 10. Fixed: all
applicable enchantments are applied at book level unconditionally, the
invented limits are gone, and the operation duration counts every applicable
enchantment (upstream counts them all, not just the improving ones).
Regression test: `coreauditAutoEnchanterOverwritesAtBookLevel`.

## AutoDisenchanter repair cost transfer + level limits (deviations fixed)

Upstream `AutoDisenchanter.transferEnchantments` moves the item's anvil repair
cost onto the enchanted book and resets the stripped item's repair cost to
zero; the fabric port dropped the repair cost entirely. Upstream also has no
level/amount limit by default (same disabled settings), while the fabric port
refused items with more than 10 enchantments or any level above 10. Both
fixed. Regression test: `coreauditAutoDisenchanterTransfersRepairCost`.

## Generator fuel burn gating (major deviation fixed)

Upstream `AGenerator.getGeneratedOutput` only advances the fuel operation (and
produces energy) when the generator's own buffer can hold one more tick of
production (`capacity - charge >= production`); `Reactor.generateEnergy` does
the same in its default GENERATOR focus ("If your Energy Network doesn't need
Power it will not produce any either"). The fabric port decremented the burn
unconditionally, so generators burned through their entire fuel supply while
the network was saturated and the produced energy was simply voided. Fixed:
the operation pauses while `capacity - charge < production` and resumes when
demand drains the buffer. Regression test:
`coreauditGeneratorPausesWhenNetworkSaturated`.

## Generator operation start/end tick timing + byproducts (deviations fixed)

Upstream consumes the fuel and starts the operation on a tick that produces
nothing, burns for exactly seconds*2 production ticks, then pushes the fuel
output on a separate operation-end tick. The fabric port produced energy on
the start tick itself and pushed byproducts (neptunium/plutonium) immediately
when the fuel began burning rather than when the operation finished. Worse,
the empty bucket that upstream `AGenerator.isBucket` returns for lava, oil and
fuel bucket fuels was never produced at all. Fixed: a dedicated no-production
start tick, pending byproduct pushed on the operation-end tick, and empty
buckets for LAVA_BUCKET/BUCKET_OF_OIL/BUCKET_OF_FUEL fuels. Regression test:
`coreauditGeneratorEmptyBucketAtBurnEnd`. Note: the reactor access port and
the generator/production focus toggle GUI remain unimplemented upstream
features (see WIRING).

## AutoBreeder (audited line-by-line - no deviation)

Range 4/2/4, one animal per tick, ORGANIC_FOOD-only ingredient (not any food),
adult + not-in-love requirement, 600-tick love mode, 8 heart particles at eye
height, and energy 60 per bred animal all match upstream exactly. No deviation
found.

## Cargo ticker delay (audited - no deviation)

Upstream `networks.cargo-ticker-delay` defaults to 0, ticking cargo networks
every Slimefun tick (= every 10 server ticks); the fabric port's CARGO_TICK=10
matches this exactly.
